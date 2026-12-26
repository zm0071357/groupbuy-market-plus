package groupbuy.ops.domain.mall.integration.model.valobj;

/** 同步出站调用的临时上下文，仅传递响应状态。退出作用域时清除线程状态。 */
public final class CallObservation implements AutoCloseable {
    private static final ThreadLocal<CallObservation> LOCAL = new ThreadLocal<>();
    private final CallObservation parent;
    private Integer httpStatus;
    private String error;

    public CallObservation() {
        parent = LOCAL.get();
        LOCAL.set(this);
    }
    public static boolean active() { return LOCAL.get() != null; }
    public static void http(int status) {
        var current = LOCAL.get();
        if (current != null) current.httpStatus = status;
    }
    public static void networkError(boolean timeout) {
        var current = LOCAL.get();
        if (current != null && current.httpStatus == null) current.error = timeout ? "TIMEOUT" : "NETWORK_ERROR";
    }
    public Integer status() { return httpStatus; }
    public String reason() {
        if (error != null) return error;
        return httpStatus == null ? "NOT_AVAILABLE" : httpStatus == 200 ? "INVALID_RESPONSE" : "HTTP_" + httpStatus;
    }
    @Override public void close() {
        if (parent == null) LOCAL.remove();
        else LOCAL.set(parent);
    }
}
