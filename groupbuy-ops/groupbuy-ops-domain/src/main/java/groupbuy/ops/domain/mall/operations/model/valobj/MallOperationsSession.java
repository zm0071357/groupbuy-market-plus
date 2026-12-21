package groupbuy.ops.domain.mall.operations.model.valobj;

/** 商城级只读会话及商城展示信息。 */
public record MallOperationsSession(Grant grant, String mallName) {
    /** 返回请求应使用的可信商城编号。 */
    public String mallId() {
        return grant.mallId();
    }

    /** 一次商城登录的运营授权及签发时版本。 */
    public record Grant(String mallId, String operatorId, String mallSessionId, String permissionVersion) {
        @Override
        public String toString() {
            return "Grant[mallId=" + mallId + "]";
        }
    }
}
