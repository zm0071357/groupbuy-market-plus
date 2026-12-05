package groupbuy.ops.infrastructure.system.repository;

import groupbuy.ops.domain.system.AuditEntry;
import groupbuy.ops.domain.system.OpsUser;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.infrastructure.system.dao.OpsSystemDao;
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
public class MyBatisSystemRepository implements SystemRepository {

    private final OpsSystemDao dao;

    public MyBatisSystemRepository(OpsSystemDao dao) {
        this.dao = dao;
    }

    @Override
    @Transactional
    public <T> T writeInTransaction(Supplier<T> operation) {
        return operation.get();
    }

    @Override
    @Transactional(readOnly = true)
    public <T> T readInTransaction(Supplier<T> operation) {
        return operation.get();
    }

    @Override
    public void lockAdministration() {
        requireTransaction();
        if (dao.lockAdministration() == null) {
            throw new IllegalStateException("缺少超级管理员角色，请检查运营库迁移");
        }
    }

    @Override
    public long countEnabledSuperAdmins() {
        return dao.countEnabledSuperAdmins();
    }

    @Override
    public Optional<OpsUser> findUser(long userId) {
        return toUser(dao.findUser(userId));
    }

    @Override
    public Optional<OpsUser> findUserByUsername(String username) {
        return toUser(dao.findUserByUsername(username));
    }

    @Override
    public List<OpsUser> listUsers(long afterId, int limit) {
        List<OpsSystemDao.UserRow> users = dao.listUsers(afterId, limit);
        if (users.isEmpty()) {
            return List.of();
        }
        Map<Long, Set<RoleCode>> rolesByUser = findRoles(users.stream().map(OpsSystemDao.UserRow::id).toList());
        return users.stream().map(row -> toUser(row, rolesByUser.getOrDefault(row.id(), Set.of()))).toList();
    }

    @Override
    public long insertUser(String username, String displayName, String passwordHash) {
        OpsSystemDao.NewUserRow row = new OpsSystemDao.NewUserRow(username, displayName, passwordHash);
        requireOne(dao.insertUser(row), "新增账号");
        if (row.getId() == null) {
            throw new IllegalStateException("未能获取新增账号主键");
        }
        return row.getId();
    }

    @Override
    public void updateEnabled(long userId, boolean enabled) {
        requireOne(dao.updateEnabled(userId, enabled), "更新账号状态");
    }

    @Override
    public void updatePassword(long userId, String passwordHash) {
        requireOne(dao.updatePassword(userId, passwordHash), "更新密码");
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
        requireOne(dao.bumpAuthVersion(userId), "更新授权版本");
    }

    @Override
    public List<PermissionGrant> permissions(long userId) {
        return dao.permissions(userId);
    }

    @Override
    public void appendAudit(long actorId, String action, String target, String outcome) {
        requireOne(dao.appendAudit(actorId, action, target, outcome), "新增审计记录");
    }

    @Override
    public List<AuditEntry> listAudits(long afterId, int limit) {
        return dao.listAudits(afterId, limit);
    }

    private Optional<OpsUser> toUser(OpsSystemDao.UserRow row) {
        if (row == null) {
            return Optional.empty();
        }
        Set<RoleCode> roles = findRoles(List.of(row.id())).getOrDefault(row.id(), Set.of());
        return Optional.of(toUser(row, roles));
    }

    private OpsUser toUser(OpsSystemDao.UserRow row, Set<RoleCode> roles) {
        return new OpsUser(row.id(), row.username(), row.displayName(), row.passwordHash(), row.enabled(),
                row.authVersion(), Set.copyOf(roles));
    }

    private Map<Long, Set<RoleCode>> findRoles(List<Long> userIds) {
        Map<Long, Set<RoleCode>> rolesByUser = new HashMap<>();
        for (OpsSystemDao.UserRoleRow row : dao.findRoles(userIds)) {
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
