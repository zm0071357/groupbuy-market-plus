package groupbuy.sdk.observe;

/** 只接收固定操作和脱敏结果，无业务正文、凭证或完整 URL。 */
@FunctionalInterface
public interface SdkObserver {
    void completed(String operation, String requestId, int attempts, String code, long elapsedMillis);
}
