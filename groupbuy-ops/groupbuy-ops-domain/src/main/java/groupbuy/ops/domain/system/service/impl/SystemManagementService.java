package groupbuy.ops.domain.system.service.impl;

import groupbuy.ops.domain.system.service.ISystemManagementService;

import groupbuy.ops.domain.system.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.system.model.entity.OpsUserEntity;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.system.model.valobj.UserSummaryVO;
import groupbuy.ops.domain.system.adapter.port.IOpsPasswordHashPort;
import groupbuy.ops.domain.system.adapter.repository.ISystemRepository;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** 运营账号领域规则，使用统一的管理锁保护最后一个超级管理员。 */
@Service
public class SystemManagementService implements ISystemManagementService {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,63}");
    private static final int MAX_LIMIT = 100;
    private static final String SUCCESS = "SUCCESS";
    private static final String CREATE_USER = "system:user:create";
    private static final String ASSIGN_ROLE = "system:user:assign-role";
    private static final String RESET_PASSWORD = "system:user:reset-password";

    @Resource
    private ISystemRepository repository;

    @Resource
    private IOpsPasswordHashPort passwordHasher;

    private String unknownUserHash;

    /** 注入完成后准备未知账号的认证摘要。 */
    @PostConstruct
    void initializeUnknownUserHash() {
        unknownUserHash = passwordHasher.encode(UUID.randomUUID().toString());
    }

    /** 校验本地账号，记录失败的认证并返回权限和会话版本。 */
    @Override
    public SessionIdentityVO login(String username, String password) {
        String normalized = normalizedUsername(username);
        if (!USERNAME.matcher(normalized).matches() || !isStorablePassword(password)) {
            repository.appendAudit(0L, "LOGIN", "unknown", "FAILED");
            throw authenticationFailed();
        }
        OpsUserEntity user = repository.findUserByUsername(normalized).orElse(null);
        // 未知账号仍执行一次摘要比较，缩小可观测的认证时差。
        boolean matches = passwordHasher.matches(password, user == null ? unknownUserHash : user.passwordHash());
        if (user == null || !user.enabled() || !matches) {
            repository.appendAudit(user == null ? 0L : user.id(), "LOGIN", normalized, "FAILED");
            throw authenticationFailed();
        }
        return identity(user);
    }

    /** 邮箱验证成功后读取启用账号及当前权限。 */
    @Override
    public SessionIdentityVO loginWithVerifiedEmail(long userId) {
        return repository.findUser(userId).filter(OpsUserEntity::enabled).map(this::identity)
                .orElseThrow(this::authenticationFailed);
    }

    /** 会话签发成功后记录登录审计。 */
    @Override
    public void recordLoginSuccess(SessionIdentityVO identity) {
        repository.appendAudit(identity.id(), "LOGIN", identity.username(), SUCCESS);
    }

    /** 验证账号和会话版本后，查询该用户当前的角色和权限。 */
    @Override
    public SessionIdentityVO session(long userId, long authVersion) {
        OpsUserEntity user = requireSessionUser(userId, authVersion);
        return identity(user);
    }

    /** 记录操作员主动退出。 */
    @Override
    public void logout(long actorId) {
        repository.appendAudit(actorId, "LOGOUT", Long.toString(actorId), SUCCESS);
    }

    /** 以操作员 ID 为游标查询账号，每次最多返回 100 条。 */
    @Override
    public List<UserSummaryVO> listUsers(SessionIdentityVO actor, long afterId, int limit) {
        requirePermission(actor, "system:user:list");
        validatePage(afterId, limit);
        return repository.listUsers(afterId, limit).stream().map(this::summary).toList();
    }

    /** 创建本地账号并分配预置角色，存储单向密码摘要。 */
    @Override
    public UserSummaryVO createUser(SessionIdentityVO actor, String username, String displayName, String password, Set<RoleCodeEnum> roles) {
        requirePermissions(actor, CREATE_USER, ASSIGN_ROLE);
        String name = requireUsername(username);
        String label = requireDisplayName(displayName);
        validatePassword(password);
        Set<RoleCodeEnum> assignedRoles = validRoles(roles);
        String hash = passwordHasher.encode(password);

        return repository.withAdministrationLock(() -> {
            requirePermission(actor, CREATE_USER, ASSIGN_ROLE);
            if (repository.findUserByUsername(name).isPresent()) {
                throw new OpsException(OpsErrorCodeEnum.CONFLICT, "登录名已存在");
            }
            long id = repository.insertUser(name, label, hash);
            repository.replaceRoles(id, assignedRoles);
            reserveLoginName(id, name);
            repository.appendAudit(actor.id(), "CREATE_USER", Long.toString(id), SUCCESS);
            return summary(requireUser(id));
        });
    }

    /** 启用或停用账号，始终保留至少一个可登录的超级管理员。 */
    @Override
    public void setEnabled(SessionIdentityVO actor, long userId, boolean enabled) {
        repository.withAdministrationLock(() -> {
            requirePermission(actor, "system:user:enable");
            OpsUserEntity target = requireUser(userId);
            OpsUserEntity updated = target.withEnabled(enabled);
            if (updated == target) {
                return null;
            }
            if (!enabled) {
                preserveLastAdministrator(target);
            }
            repository.updateEnabled(updated, target.authVersion());
            repository.appendAudit(actor.id(), enabled ? "ENABLE_USER" : "DISABLE_USER", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 替换已有角色，后续请求按新授权判断。 */
    @Override
    public void assignRoles(SessionIdentityVO actor, long userId, Set<RoleCodeEnum> roles) {
        actor.requirePermission(ASSIGN_ROLE);
        Set<RoleCodeEnum> assignedRoles = validRoles(roles);
        repository.withAdministrationLock(() -> {
            requirePermission(actor, ASSIGN_ROLE);
            OpsUserEntity target = requireUser(userId);
            if (target.roles().equals(assignedRoles)) {
                return null;
            }
            if (!assignedRoles.contains(RoleCodeEnum.SUPER_ADMIN)) {
                preserveLastAdministrator(target);
            }
            repository.replaceRoles(userId, assignedRoles);
            repository.appendAudit(actor.id(), "ASSIGN_ROLES", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 管理员重置账号密码并使既有会话失效。 */
    @Override
    public void resetPassword(SessionIdentityVO actor, long userId, String password) {
        actor.requirePermission(RESET_PASSWORD);
        validatePassword(password);
        String hash = passwordHasher.encode(password);
        repository.withAdministrationLock(() -> {
            requirePermission(actor, RESET_PASSWORD);
            OpsUserEntity target = requireUser(userId);
            repository.updatePassword(target.withPasswordHash(hash), target.authVersion());
            repository.appendAudit(actor.id(), "RESET_PASSWORD", Long.toString(userId), SUCCESS);
            return null;
        });
    }

    /** 首次初始化时使用部署侧显式提供的账号创建超级管理员。 */
    @Override
    public Optional<UserSummaryVO> bootstrap(String username, String password) {
        if ((username == null || username.isBlank()) && (password == null || password.isBlank())) {
            return Optional.empty();
        }
        return repository.withAdministrationLock(() -> {
            if (repository.countEnabledSuperAdmins() > 0) {
                return Optional.empty();
            }
            String name = requireUsername(username);
            validatePassword(password);
            if (repository.findUserByUsername(name).isPresent()) {
                throw new OpsException(OpsErrorCodeEnum.CONFLICT, "初始化账号已存在，请核对账号状态");
            }
            String displayName = "超级管理员";
            Set<RoleCodeEnum> roles = Set.of(RoleCodeEnum.SUPER_ADMIN);
            long id = repository.insertUser(name, displayName, passwordHasher.encode(password));
            repository.replaceRoles(id, roles);
            reserveLoginName(id, name);
            repository.appendAudit(0L, "BOOTSTRAP_ADMIN", Long.toString(id), SUCCESS);
            return Optional.of(new UserSummaryVO(id, name, displayName, true, roles));
        });
    }

    /** 查询系统预置角色。 */
    @Override
    public List<RoleCodeEnum> listRoles(SessionIdentityVO actor) {
        requirePermission(actor, "system:role:list");
        return List.of(RoleCodeEnum.values());
    }

    /** 查询角色管理入口可展示的权限目录。 */
    @Override
    public List<PermissionGrantVO> listPermissions(SessionIdentityVO actor) {
        return requirePermission(actor, "system:role:list").permissions();
    }

    /** 以审计 ID 为游标查询登录及管理记录。 */
    @Override
    public List<AuditEntryVO> listAudits(SessionIdentityVO actor, long afterId, int limit) {
        requirePermission(actor, "system:audit:list");
        validatePage(afterId, limit);
        return repository.listAudits(afterId, limit);
    }

    private void preserveLastAdministrator(OpsUserEntity target) {
        if (target.enabled() && target.roles().contains(RoleCodeEnum.SUPER_ADMIN)
                && repository.countEnabledSuperAdmins() <= 1) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "至少保留一个启用的超级管理员");
        }
    }

    private SessionIdentityVO requirePermission(SessionIdentityVO actor, String... codes) {
        SessionIdentityVO current = identity(requireSessionUser(actor.id(), actor.authVersion()));
        requirePermissions(current, codes);
        return current;
    }

    private void requirePermissions(SessionIdentityVO actor, String... codes) {
        for (String code : codes) {
            actor.requirePermission(code);
        }
    }

    private void reserveLoginName(long userId, String username) {
        // 统一登录名冲突时，运营账号和角色随本次管理事务回滚。
        if (!repository.reserveLoginName(userId, username)) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "登录名已存在");
        }
    }

    private OpsUserEntity requireSessionUser(long userId, long authVersion) {
        return repository.findUser(userId).filter(user -> user.acceptsSession(authVersion))
                .orElseThrow(this::authenticationFailed);
    }

    private OpsUserEntity requireUser(long userId) {
        return repository.findUser(userId).orElseThrow(() -> new OpsException(OpsErrorCodeEnum.NOT_FOUND));
    }

    private SessionIdentityVO identity(OpsUserEntity user) {
        // 超管拥有全量权限。仓储只负责返回权限目录和普通角色的显式绑定。
        List<PermissionGrantVO> permissions = user.roles().contains(RoleCodeEnum.SUPER_ADMIN)
                ? repository.permissionCatalog() : repository.permissionsForRoles(user.roles());
        return new SessionIdentityVO(user.id(), user.username(), user.displayName(), user.authVersion(),
                user.roles(), permissions);
    }

    private UserSummaryVO summary(OpsUserEntity user) {
        return new UserSummaryVO(user.id(), user.username(), user.displayName(), user.enabled(), user.roles());
    }

    private String normalizedUsername(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    private String requireUsername(String username) {
        String name = normalizedUsername(username);
        if (!USERNAME.matcher(name).matches()) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "登录名须为 3 至 64 位小写字母、数字、点、短横线或下划线");
        }
        return name;
    }

    private String requireDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.strip().length() > 64
                || displayName.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "显示名称须为 1 至 64 个字符");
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
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "密码至少 6 个字符，UTF-8 编码不超过 72 字节");
        }
    }

    private Set<RoleCodeEnum> validRoles(Set<RoleCodeEnum> roles) {
        if (roles == null || roles.isEmpty() || roles.stream().anyMatch(java.util.Objects::isNull)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请至少选择一个角色");
        }
        return Set.copyOf(roles);
    }

    private void validatePage(long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > MAX_LIMIT) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }

    private OpsException authenticationFailed() {
        return new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED);
    }
}
