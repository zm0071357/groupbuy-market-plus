package groupbuy.ops.domain.mall.onboarding.model.valobj;

/** 由认证入口构建的申请人，区分开发者中心会话和旧内网商家服务。 */
public record MallApplicationActorVO(String id, Source source) {
    /** 当前可提交商城申请的可信身份来源。 */
    public enum Source {
        DEVELOPER, MERCHANT
    }

    /** 使用已验证的开发者账号。 */
    public static MallApplicationActorVO developer(long accountId) {
        return new MallApplicationActorVO(Long.toString(accountId), Source.DEVELOPER);
    }

    /** 使用已认证的旧商家服务提供的标识。 */
    public static MallApplicationActorVO legacyMerchant(String actorId) {
        return new MallApplicationActorVO(actorId, Source.MERCHANT);
    }

    /** 对开发者来源校验新申请归属及可核验的历史页面申请。 */
    public boolean isDeveloper() {
        return source == Source.DEVELOPER;
    }
}
