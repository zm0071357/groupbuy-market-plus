package groupbuy.ops.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** 运营接口的统一响应结构。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Response<T> implements Serializable {

    private static final long serialVersionUID = 7000723935764546321L;

    private String code;
    private String info;
    private T data;

    /** 返回运营 API 约定的成功响应。 */
    public static <T> Response<T> success(T data) {
        return new Response<>("0000", "成功", data);
    }

}
