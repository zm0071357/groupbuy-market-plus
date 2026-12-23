package groupbuy.market.plus.infrastructure.dao.po;

/** OPS 配置的查询地址、可空凭证密文和合并商城策略后的实际 Bearer 开关。 */
public record CustomerProfileConfiguration(String profileUrl, byte[] credentialCiphertext, boolean bearerEnabled) {
}
