package groupbuy.merchant.infrastructure.dao.po;

/** 商家平台账号表行，写入时由 MyBatis 回填主键。 */
public class MerchantAccountPO {

    private Long id;
    private final String email;
    private final String passwordHash;
    private final String role;
    private final boolean enabled;

    public MerchantAccountPO(Long id, String email, String passwordHash, String role, boolean enabled) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
