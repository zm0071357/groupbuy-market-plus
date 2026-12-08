package groupbuy.ops.infrastructure.dao.po;

/** 运营账号数据行，角色关系单独读取。 */
public record OpsUserPO(long id, String username, String displayName, String passwordHash,
                        boolean enabled, long authVersion) {
    @Override
    public String toString() {
        return "OpsUserPO[id=" + id + ", enabled=" + enabled + ", authVersion=" + authVersion + "]";
    }
}
