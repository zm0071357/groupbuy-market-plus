package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.account.ops.model.valobj.InternalDeveloperVO;
import groupbuy.ops.domain.account.ops.model.entity.OpsUserEntity;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import groupbuy.ops.infrastructure.dao.po.OpsPermissionPO;
import groupbuy.ops.infrastructure.dao.po.OpsNewUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserRolePO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** 使用运营数据库实现系统管理的持久化。 */
@Repository
public class SystemRepository implements ISystemRepository {

    @Resource
    private IOpsSystemDao dao;

    @Resource
    private IPlatformLoginDao platformLoginDao;

    /** 在读取账号权限和执行写入前锁定固定的角色行，事务结束时一并释放。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withAdministrationLock(Supplier<T> operation) {
        if (dao.lockAdministration(RoleCodeEnum.SUPER_ADMIN.name()) == null) {
            throw new IllegalStateException("缺少超级管理员角色，请检查运营库迁移");
        }
        return operation.get();
    }

    @Override
    public long countEnabledSuperAdmins() {
        return dao.countEnabledUsersByRole(RoleCodeEnum.SUPER_ADMIN.name());
    }

    @Override
    public Optional<OpsUserEntity> findUser(long userId) {
        return toUser(dao.findUser(userId));
    }

    @Override
    public Optional<OpsUserEntity> findUserByUsername(String username) {
        return toUser(dao.findUserByUsername(username));
    }

    @Override
    public List<OpsUserEntity> listUsers(long afterId, int limit, boolean includeInternalDevelopers) {
        List<OpsUserPO> users = dao.listUsers(afterId, limit, includeInternalDevelopers);
        if (users.isEmpty()) {
            return List.of();
        }
        Map<Long, Set<RoleCodeEnum>> rolesByUser = findRoles(users.stream().map(OpsUserPO::id).toList());
        return users.stream().map(row -> toUser(row, rolesByUser.getOrDefault(row.id(), Set.of()))).toList();
    }

    @Override
    public List<InternalDeveloperVO> findInternalDevelopers(String query, int limit) {
        return dao.findInternalDevelopers(query, limit);
    }

    @Override
    public OpsUserEntity createAccount(long actorId, String action, String username, String displayName,
                                       String passwordHash, Set<RoleCodeEnum> roles) {
        requireTransaction();
        OpsNewUserPO row = new OpsNewUserPO(username, displayName, passwordHash);
        requireOne(dao.insertUser(row), "新增账号");
        if (row.getId() == null) {
            throw new IllegalStateException("未能获取新增账号主键");
        }
        long userId = row.getId();
        replaceRoles(userId, roles);
        if (!reserveLoginName(userId, username)) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "登录名已存在");
        }
        appendAudit(actorId, action, Long.toString(userId), "SUCCESS");
        return findUser(userId).orElseThrow(() -> new IllegalStateException("新增账号读取失败"));
    }

    private boolean reserveLoginName(long userId, String username) {
        try {
            return platformLoginDao.reserveUsername(AccountTypeEnum.OPERATOR.name(), userId, username) == 1;
        } catch (DuplicateKeyException collision) {
            return false;
        }
    }

    @Override
    public void changeEnabled(long actorId, OpsUserEntity updated, long expectedAuthVersion) {
        requireTransaction();
        requireOne(dao.updateEnabled(updated.id(), updated.enabled(), updated.authVersion(), expectedAuthVersion),
                "更新账号状态");
        appendAudit(actorId, updated.enabled() ? "ENABLE_USER" : "DISABLE_USER", Long.toString(updated.id()), "SUCCESS");
    }

    @Override
    public void changePassword(long actorId, OpsUserEntity updated, long expectedAuthVersion) {
        requireTransaction();
        requireOne(dao.updatePassword(updated.id(), updated.passwordHash(), updated.authVersion(), expectedAuthVersion),
                "更新密码");
        appendAudit(actorId, "RESET_PASSWORD", Long.toString(updated.id()), "SUCCESS");
    }

    @Override
    public void changeRoles(long actorId, long userId, Set<RoleCodeEnum> roles) {
        requireTransaction();
        replaceRoles(userId, roles);
        appendAudit(actorId, "ASSIGN_ROLES", Long.toString(userId), "SUCCESS");
    }

    private void replaceRoles(long userId, Set<RoleCodeEnum> roles) {
        dao.deleteRoles(userId);
        if (!roles.isEmpty()) {
            List<String> roleCodes = roles.stream().map(RoleCodeEnum::name).sorted().toList();
            if (dao.insertRoles(userId, roleCodes) != roleCodes.size()) {
                throw new IllegalStateException("保存角色关系失败");
            }
        }
        requireOne(dao.touchRoleChange(userId), "更新角色变更时间");
    }

    @Override
    public List<PermissionGrantVO> permissionCatalog() {
        return dao.permissionCatalog().stream().map(SystemRepository::toPermission).toList();
    }

    @Override
    public List<PermissionGrantVO> permissionsForRoles(Set<RoleCodeEnum> roles) {
        if (roles.isEmpty()) {
            return List.of();
        }
        List<String> roleCodes = roles.stream().map(RoleCodeEnum::name).sorted().toList();
        return dao.permissionsForRoles(roleCodes).stream().map(SystemRepository::toPermission).toList();
    }

    private static PermissionGrantVO toPermission(OpsPermissionPO row) {
        return new PermissionGrantVO(row.code(), row.parentCode(), row.label(),
                PermissionKindEnum.valueOf(row.permissionKind()), row.sortOrder());
    }

    @Override
    public void appendAudit(long actorId, String action, String target, String outcome) {
        requireOne(dao.appendAudit(actorId, action, target, outcome), "新增审计记录");
    }

    @Override
    public List<AuditEntryVO> listAudits(long afterId, int limit) {
        return dao.listAudits(afterId, limit).stream()
                .map(row -> new AuditEntryVO(row.id(), row.actorId(), row.action(), row.target(), row.outcome(), row.createdAt()))
                .toList();
    }

    private Optional<OpsUserEntity> toUser(OpsUserPO row) {
        if (row == null) {
            return Optional.empty();
        }
        Set<RoleCodeEnum> roles = findRoles(List.of(row.id())).getOrDefault(row.id(), Set.of());
        return Optional.of(toUser(row, roles));
    }

    private OpsUserEntity toUser(OpsUserPO row, Set<RoleCodeEnum> roles) {
        return OpsUserEntity.builder()
                .id(row.id())
                .username(row.username())
                .displayName(row.displayName())
                .passwordHash(row.passwordHash())
                .enabled(row.enabled())
                .authVersion(row.authVersion())
                .roles(roles)
                .build();
    }

    private Map<Long, Set<RoleCodeEnum>> findRoles(List<Long> userIds) {
        Map<Long, Set<RoleCodeEnum>> rolesByUser = new HashMap<>();
        for (OpsUserRolePO row : dao.findRoles(userIds)) {
            rolesByUser.computeIfAbsent(row.userId(), ignored -> EnumSet.noneOf(RoleCodeEnum.class))
                    .add(RoleCodeEnum.valueOf(row.roleCode()));
        }
        return rolesByUser;
    }

    private void requireOne(int modified, String operation) {
        if (modified != 1) {
            throw new IllegalStateException(operation + "失败，影响行数为 " + modified);
        }
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("运营管理写入需要数据库事务");
        }
    }
}
