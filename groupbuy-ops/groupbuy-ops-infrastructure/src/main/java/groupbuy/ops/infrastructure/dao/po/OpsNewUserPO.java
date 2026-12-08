package groupbuy.ops.infrastructure.dao.po;

/** 新增运营账号的数据库入参，接收数据库生成的主键。 */
public final class OpsNewUserPO {

    private Long id;
    private final String username;
    private final String displayName;
    private final String passwordHash;

    public OpsNewUserPO(String username, String displayName, String passwordHash) {
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}
