package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.system.model.valobj.AuditEntry;
import groupbuy.ops.domain.system.model.entity.OpsUserEntity;
import groupbuy.ops.domain.system.model.valobj.PermissionGrant;
import groupbuy.ops.domain.system.model.valobj.RoleCode;
import groupbuy.ops.domain.system.model.valobj.PermissionKind;
import groupbuy.ops.domain.system.adapter.repository.ISystemRepository;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.po.OpsPermissionPO;
import groupbuy.ops.infrastructure.dao.po.OpsNewUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserRolePO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 使用运营数据库实现系统管理的持久化。 */
@Repository
public class SystemRepository implements ISystemRepository {

    @Resource
    private IOpsSystemDao dao;

    @Override
    public void lockAdministration() {
        requireTransaction();
        if (dao.lockAdministration(RoleCode.SUPER_ADMIN.name()) == null) {
            throw new IllegalStateException("缺少超级管理员角色，请检查运营库迁移");
        }
    }

    @Override
    public long countEnabledSuperAdmins() {
        return dao.countEnabledUsersByRole(RoleCode.SUPER_ADMIN.name());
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
    public List<OpsUserEntity> listUsers(long afterId, int limit) {
        List<OpsUserPO> users = dao.listUsers(afterId, limit);
        if (users.isEmpty()) {
            return List.of();
        }
        Map<Long, Set<RoleCode>> rolesByUser = findRoles(users.stream().map(OpsUserPO::id).toList());
        return users.stream().map(row -> toUser(row, rolesByUser.getOrDefault(row.id(), Set.of()))).toList();
    }

    @Override
    public long insertUser(String username, String displayName, String passwordHash) {
        requireTransaction();
        OpsNewUserPO row = new OpsNewUserPO(username, displayName, passwordHash);
        requireOne(dao.insertUser(row), "新增账号");
        if (row.getId() == null) {
            throw new IllegalStateException("未能获取新增账号主键");
        }
        return row.getId();
    }

    @Override
    public void updateEnabled(OpsUserEntity updated, long expectedAuthVersion) {
        requireOne(dao.updateEnabled(updated.id(), updated.enabled(), updated.authVersion(), expectedAuthVersion),
                "更新账号状态");
    }

    @Override
    public void updatePassword(OpsUserEntity updated, long expectedAuthVersion) {
        requireOne(dao.updatePassword(updated.id(), updated.passwordHash(), updated.authVersion(), expectedAuthVersion),
                "更新密码");
    }

    @Override
    public void replaceRoles(long userId, Set<RoleCode> roles) {
        requireTransaction();
        dao.deleteRoles(userId);
        if (!roles.isEmpty()) {
            List<String> roleCodes = roles.stream().map(RoleCode::name).sorted().toList();
            if (dao.insertRoles(userId, roleCodes) != roleCodes.size()) {
                throw new IllegalStateException("保存角色关系失败");
            }
        }
        requireOne(dao.touchRoleChange(userId), "更新角色变更时间");
    }

    @Override
    public List<PermissionGrant> permissionCatalog() {
        return dao.permissionCatalog().stream().map(SystemRepository::toPermission).toList();
    }

    @Override
    public List<PermissionGrant> permissionsForRoles(Set<RoleCode> roles) {
        if (roles.isEmpty()) {
            return List.of();
        }
        List<String> roleCodes = roles.stream().map(RoleCode::name).sorted().toList();
        return dao.permissionsForRoles(roleCodes).stream().map(SystemRepository::toPermission).toList();
    }

    private static PermissionGrant toPermission(OpsPermissionPO row) {
        return new PermissionGrant(row.code(), row.parentCode(), row.label(),
                PermissionKind.valueOf(row.permissionKind()), row.sortOrder());
    }

    @Override
    public void appendAudit(long actorId, String action, String target, String outcome) {
        requireOne(dao.appendAudit(actorId, action, target, outcome), "新增审计记录");
    }

    @Override
    public List<AuditEntry> listAudits(long afterId, int limit) {
        return dao.listAudits(afterId, limit).stream()
                .map(row -> new AuditEntry(row.id(), row.actorId(), row.action(), row.target(), row.outcome(), row.createdAt()))
                .toList();
    }

    private Optional<OpsUserEntity> toUser(OpsUserPO row) {
        if (row == null) {
            return Optional.empty();
        }
        Set<RoleCode> roles = findRoles(List.of(row.id())).getOrDefault(row.id(), Set.of());
        return Optional.of(toUser(row, roles));
    }

    private OpsUserEntity toUser(OpsUserPO row, Set<RoleCode> roles) {
        return new OpsUserEntity(row.id(), row.username(), row.displayName(), row.passwordHash(), row.enabled(),
                row.authVersion(), Set.copyOf(roles));
    }

    private Map<Long, Set<RoleCode>> findRoles(List<Long> userIds) {
        Map<Long, Set<RoleCode>> rolesByUser = new HashMap<>();
        for (OpsUserRolePO row : dao.findRoles(userIds)) {
            rolesByUser.computeIfAbsent(row.userId(), ignored -> EnumSet.noneOf(RoleCode.class))
                    .add(RoleCode.valueOf(row.roleCode()));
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
