package groupbuy.sdk.server.notify;

/** ACCEPTED 表示持久化已提交。DUPLICATE 必须确认相同内容已提交，不能只检查内存标记。 */
public enum Receipt {
    ACCEPTED, DUPLICATE, RETRY, CONFLICT
}
