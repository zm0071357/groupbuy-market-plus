package groupbuy.ops.trigger.http.exception;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 映射进入控制器之前发生的路由异常。 */
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@RestControllerAdvice
public class UnmappedRouteExceptionAdvice {

    /** 根据 API 前缀为无控制器的路径保留业务错误码。 */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<Response<Void>> notFound(HttpServletRequest request) {
        return failure(request, HttpStatus.NOT_FOUND, OpsErrorCodeEnum.NOT_FOUND, MerchantErrorCodeEnum.NOT_FOUND, "记录不存在");
    }

    /** 请求方法与路由不匹配。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Response<Void>> methodNotAllowed(HttpServletRequest request) {
        return failure(request, HttpStatus.METHOD_NOT_ALLOWED, OpsErrorCodeEnum.INVALID_PARAMETER,
                MerchantErrorCodeEnum.INVALID_PARAMETER, "请求方法不受支持");
    }

    /** 请求的媒体类型与路由不匹配。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Response<Void>> unsupportedMediaType(HttpServletRequest request) {
        return failure(request, HttpStatus.UNSUPPORTED_MEDIA_TYPE, OpsErrorCodeEnum.INVALID_PARAMETER,
                MerchantErrorCodeEnum.INVALID_PARAMETER, "请求媒体类型不受支持");
    }

    private ResponseEntity<Response<Void>> failure(HttpServletRequest request, HttpStatus status, OpsErrorCodeEnum ops,
                                                   MerchantErrorCodeEnum merchant, String message) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/merchant/api/v1/") && status != HttpStatus.NOT_FOUND) {
            return ResponseEntity.internalServerError().cacheControl(CacheControl.noStore())
                    .body(new Response<>(MerchantErrorCodeEnum.INTERNAL_ERROR.getCode(), MerchantErrorCodeEnum.INTERNAL_ERROR.getMessage(), null));
        }
        String code = path.startsWith("/merchant/api/v1/") || path.startsWith("/platform/api/v1/")
                ? merchant.getCode() : ops.getCode();
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new Response<>(code, message, null));
    }
}
