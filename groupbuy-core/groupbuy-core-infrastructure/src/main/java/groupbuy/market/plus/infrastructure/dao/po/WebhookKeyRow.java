package groupbuy.market.plus.infrastructure.dao.po;

/** 仅供签名仓储使用，密文不可进入展示或日志。 */
public record WebhookKeyRow(int revision, Integer activeVersion, String active, String pending) {
    @Override
    public String toString() { return "WebhookKeyRow[revision=" + revision + "]"; }
}
