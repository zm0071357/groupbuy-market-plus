package groupbuy.sdk.error;

import lombok.Getter;

/** 业务拒绝、接入错误和结果未知分开处理。禁止包含原始请求及响应。 */
@Getter
public final class GroupBuyException extends RuntimeException {
    public enum Kind { CONFIGURATION, BUSINESS, TRANSPORT, PROTOCOL }
    public enum Outcome { NOT_SENT, REJECTED, UNKNOWN, READ_FAILED }
    public enum NextAction { FIX_CONFIGURATION, QUERY_ORDER, RECONCILE, RETRY_LATER, NONE }
    private final Kind kind;
    private final String operation;
    private final int httpStatus;
    private final String code;
    private final String requestId;
    private final int attempts;
    private final Outcome outcome;
    private final NextAction nextAction;

    public GroupBuyException(Kind kind, String operation, int httpStatus, String code, String requestId,
                             int attempts, Outcome outcome, NextAction nextAction) {
        super("团一团请求 " + operation + " 结果 " + outcome + "，结果码 " + code + "，建议 " + nextAction);
        this.kind = kind;
        this.operation = operation;
        this.httpStatus = httpStatus;
        this.code = code;
        this.requestId = requestId;
        this.attempts = attempts;
        this.outcome = outcome;
        this.nextAction = nextAction;
    }

    /** 只提供脱敏提示。 */
    public String getSafeMessage() { return getMessage(); }
}
