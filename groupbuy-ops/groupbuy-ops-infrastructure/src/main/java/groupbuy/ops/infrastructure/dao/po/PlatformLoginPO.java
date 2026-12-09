package groupbuy.ops.infrastructure.dao.po;

/** 平台登录标识行，账号类型保存为数据库中的枚举名称。 */
public record PlatformLoginPO(String accountType, long accountId, String username, String verifiedEmail) {
}
