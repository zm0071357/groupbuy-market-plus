package groupbuy.ops.domain.system.service;

import groupbuy.ops.domain.system.AuditEntry;
import groupbuy.ops.domain.system.OpsUser;
import groupbuy.ops.domain.system.PasswordHasher;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.domain.system.SessionIdentity;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.domain.system.UserSummary;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** 编排运营账号、授权与审计，使用统一的管理锁保护最后一个超级管理员。 */
@Service
public class SystemManagementService {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,63}");
    private static final int MAX_LIMIT = 100;
    private static final String SUCCESS = "SUCCESS";

    private final SystemRepository repository;
    private final PasswordHasher passwordHasher;
    private final String unknownUserHash;

    public SystemManagementService(SystemRepository repository, PasswordHasher passwordHasher) {
        this.repository = repository;
        this.passwordHasher = passwordHasher;
        this.unknownUserHash = passwordHasher.encode(UUID.randomUUID().toString());
    }

    /** 校验本地账号，记录失败的认证并返回权限和会话版本。 */
    public SessionIdentity login(String username, String password) {
        String normalized = normalizedUsername(username);
        if (!USERNAME.matcher(normalized).matches() || !isStorablePassword(password)) {
            repository.appendAudit(0L, "LOGIN", "unknown", "FAILED");
            throw authenticationFailed();
        }
        OpsUser user = repository.findUserByUsername(normalized).orElse(null);
        // 未知账号仍执行一次摘要比较，缩小可观测的认证时差。
        boolean matches = passwordHasher.matches(password, user == null ? unknownUserHash : user.passwordHash());
        if (user == null || !user.enabled() || !matches) {
            repository.appendAudit(user == null ? 0L : user.id(), "LOGIN", normalized, "FAILED");
            throw authenticationFailed();
        }
        return identity(user);
    }

    /** 入口建立令牌及会话版本后记录登录成功。 */
    public void recordLoginSuccess(SessionIdentity identity) {
        repository.appendAudit(identity.id(), "LOGIN", identity.username(), SUCCESS);
    }

    /** 读取会话对应账号的当前授权，停用或删除时要求重新认证。 */
    public SessionIdentity session(long userId) {
        return repository.readInTransaction(() -> identity(enabledUser(userId)));
    }

    /** 记录账号主动退出，实际会话由入口层的 Sa-Token 结束。 */
    public void logout(long actorId) {
        repository.appendAudit(actorId, "LOGOUT", Long.toString(actorId), SUCCESS);
    }

    /** 以操作员 ID 为游标查询账号，每次最多返回 100 条。 */
    public List<UserSummary> listUsers(long afterId, int limit) {
        return repository.readInTransaction(() -> {
            validatePage(afterId, limit);
            return repository.listUsers(afterId, limit).stream().map(this::summary).toList();
        });
    }

    /** 创建本地账号并分配预置角色，存储单向密码摘要。 */
    public UserSummary createUser(long actorId, String username, String displayName, String password, Set<RoleCode> roles) {
        return repository.writeInTransaction(() -> {
            String name = requireUsername(username);
            String label = requireDisplayName(displayName);
            validatePassword(password);
            Set<RoleCode> assignedRoles = validRoles(roles);
            String hash = passwordHasher.encode(password);

            repository.lockAdministration();
            requirePermission(actorId, "system:user:create");
            requirePermission(actorId, "system:user:assign-role");
            if (repository.findUserByUsername(name).isPresent()) {
                throw new OpsException(OpsError.CONFLICT, "登录名已存在");
            }
            long id = repository.insertUser(name, label, hash);
            repository.replaceRoles(id, assignedRoles);
            repository.appendAudit(actorId, "CREATE_USER", Long.toString(id), SUCCESS);
            return summary(requireUser(id));
        });
    }

    /** 启用或停用账号，始终保留至少一个可登录的超级管理员。 */
    public void setEnabled(long actorId, long userId, boolean enabled) {
        repository.writeInTransaction(() -> {
            repository.lockAdministration();
            requirePermission(actorId, "system:user:enable");
            OpsUser target = requireUser(userId);
            if (target.enabled() == enabled) {
                return null;
            }
            if (!enabled) {
                preserveLastAdministrator(target);
            }
            repository.updateEnabled(userId, enabled);
            repository.appendAudit(actorId, enabled ? "ENABLE_USER" : "DISABLE_USER", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 替换账号已有角色，撤回授权后使旧会话失效。 */
    public void assignRoles(long actorId, long userId, Set<RoleCode> roles) {
        repository.writeInTransaction(() -> {
            Set<RoleCode> assignedRoles = validRoles(roles);
            repository.lockAdministration();
            requirePermission(actorId, "system:user:assign-role");
            OpsUser target = requireUser(userId);
            if (target.roles().equals(assignedRoles)) {
                return null;
            }
            if (!assignedRoles.contains(RoleCode.SUPER_ADMIN)) {
                preserveLastAdministrator(target);
            }
            repository.replaceRoles(userId, assignedRoles);
            repository.appendAudit(actorId, "ASSIGN_ROLES", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 管理员重置账号密码并使既有会话失效。 */
    public void resetPassword(long actorId, long userId, String password) {
        repository.writeInTransaction(() -> {
            validatePassword(password);
            String hash = passwordHasher.encode(password);
            repository.lockAdministration();
            requirePermission(actorId, "system:user:reset-password");
            requireUser(userId);
            repository.updatePassword(userId, hash);
            repository.appendAudit(actorId, "RESET_PASSWORD", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 首次初始化时使用部署侧显式提供的账号创建超级管理员。 */
    public void bootstrap(String username, String password) {
        repository.writeInTransaction(() -> {
            if ((username == null || username.isBlank()) && (password == null || password.isBlank())) {
                return null;
            }
            repository.lockAdministration();
            if (repository.countEnabledSuperAdmins() > 0) {
                return null;
            }
            String name = requireUsername(username);
            validatePassword(password);
            if (repository.findUserByUsername(name).isPresent()) {
                throw new OpsException(OpsError.CONFLICT, "初始化账号已存在，请核对账号状态");
            }
            long id = repository.insertUser(name, "超级管理员", passwordHasher.encode(password));
            repository.replaceRoles(id, Set.of(RoleCode.SUPER_ADMIN));
            repository.appendAudit(0L, "BOOTSTRAP_ADMIN", Long.toString(id), SUCCESS);
            return null;
        });
    }

    /** 查询系统预置角色。 */
    public List<RoleCode> listRoles() {
        return List.of(RoleCode.values());
    }

    /** 查询角色管理入口可展示的权限目录。 */
    public List<PermissionGrant> listPermissions(long actorId) {
        return repository.readInTransaction(() -> requirePermission(actorId, "system:role:list"));
    }

    /** 以审计 ID 为游标查询登录及管理记录。 */
    public List<AuditEntry> listAudits(long afterId, int limit) {
        return repository.readInTransaction(() -> {
            validatePage(afterId, limit);
            return repository.listAudits(afterId, limit);
        });
    }

    private void preserveLastAdministrator(OpsUser target) {
        if (target.enabled() && target.roles().contains(RoleCode.SUPER_ADMIN)
                && repository.countEnabledSuperAdmins() <= 1) {
            throw new OpsException(OpsError.CONFLICT, "至少保留一个启用的超级管理员");
        }
    }

    private List<PermissionGrant> requirePermission(long actorId, String code) {
        enabledUser(actorId);
        List<PermissionGrant> permissions = repository.permissions(actorId);
        if (permissions.stream().noneMatch(permission -> code.equals(permission.code()))) {
            throw new OpsException(OpsError.FORBIDDEN);
        }
        return permissions;
    }

    private OpsUser enabledUser(long userId) {
        return repository.findUser(userId).filter(OpsUser::enabled).orElseThrow(this::authenticationFailed);
    }

    private OpsUser requireUser(long userId) {
        return repository.findUser(userId).orElseThrow(() -> new OpsException(OpsError.NOT_FOUND));
    }

    private SessionIdentity identity(OpsUser user) {
        return new SessionIdentity(user.id(), user.username(), user.displayName(), user.authVersion(),
                user.roles(), repository.permissions(user.id()));
    }

    private UserSummary summary(OpsUser user) {
        return new UserSummary(user.id(), user.username(), user.displayName(), user.enabled(), user.roles());
    }

    private String normalizedUsername(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    private String requireUsername(String username) {
        String name = normalizedUsername(username);
        if (!USERNAME.matcher(name).matches()) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "登录名须为 3 至 64 位小写字母、数字、点、短横线或下划线");
        }
        return name;
    }

    private String requireDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.strip().length() > 64
                || displayName.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "显示名称须为 1 至 64 个字符");
        }
        return displayName.strip();
    }

    private boolean isStorablePassword(String password) {
        return password != null && password.length() <= 72
                && password.getBytes(StandardCharsets.UTF_8).length <= 72
                && !password.isBlank() && password.codePoints().noneMatch(Character::isISOControl);
    }

    private void validatePassword(String password) {
        if (!isStorablePassword(password) || password.codePointCount(0, password.length()) < 6) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "密码至少 6 个字符，UTF-8 编码不超过 72 字节");
        }
    }

    private Set<RoleCode> validRoles(Set<RoleCode> roles) {
        if (roles == null || roles.isEmpty() || roles.stream().anyMatch(java.util.Objects::isNull)) {
            throw new OpsException(OpsError.INVALID_PARAMETER, "请至少选择一个角色");
        }
        return Set.copyOf(roles);
    }

    private void validatePage(long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > MAX_LIMIT) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
    }

    private OpsException authenticationFailed() {
        return new OpsException(OpsError.UNAUTHENTICATED);
    }
}
