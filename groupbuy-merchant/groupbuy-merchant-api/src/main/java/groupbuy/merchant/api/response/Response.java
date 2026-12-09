package groupbuy.merchant.api.response;

/** 商家 API 约定的响应结构。 */
public record Response<T>(String code, String info, T data) {

    /** 返回约定的成功码与数据。 */
    public static <T> Response<T> success(T data) {
        return new Response<>("0000", "成功", data);
    }
}
