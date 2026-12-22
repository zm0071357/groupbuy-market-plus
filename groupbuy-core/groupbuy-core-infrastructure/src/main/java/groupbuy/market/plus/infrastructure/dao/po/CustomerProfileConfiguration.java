package groupbuy.market.plus.infrastructure.dao.po;

/** OPS 配置的商城账号资料查询地址和加密凭证。 */
public record CustomerProfileConfiguration(String profileUrl, byte[] credentialCiphertext) {
}
