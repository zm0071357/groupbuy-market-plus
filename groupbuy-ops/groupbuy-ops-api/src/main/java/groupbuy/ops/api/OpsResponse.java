package groupbuy.ops.api;

/** 运营服务的统一响应结构。 */
public record OpsResponse<T>(String code, String info, T data) {

    /** 返回成功结果。 */
    public static <T> OpsResponse<T> success(T data) {
        return new OpsResponse<>("0000", "成功", data);
    }
}
