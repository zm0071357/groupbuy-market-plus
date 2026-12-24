package groupbuy.ops.domain.account.ops.model.valobj;

/** 系统预置的内部操作员角色。 */
public enum RoleCodeEnum {
    SUPER_ADMIN("超级管理员"),
    DEVELOPER("开发者"),
    OPERATOR("运营"),
    INTERNAL_DEVELOPER("内部开发者");

    private final String label;

    RoleCodeEnum(String label) {
        this.label = label;
    }

    /** 对外使用的预置角色名称。 */
    public String label() {
        return label;
    }
}
