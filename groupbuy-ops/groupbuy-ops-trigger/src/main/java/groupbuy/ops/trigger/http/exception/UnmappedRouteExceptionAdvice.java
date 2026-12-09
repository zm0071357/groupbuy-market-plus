package groupbuy.ops.trigger.http.exception;

import groupbuy.merchant.types.MerchantError;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.types.OpsError;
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
        return failure(request, HttpStatus.NOT_FOUND, OpsError.NOT_FOUND, MerchantError.NOT_FOUND, "记录不存在");
    }

    /** 请求方法与路由不匹配。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Response<Void>> methodNotAllowed(HttpServletRequest request) {
        return failure(request, HttpStatus.METHOD_NOT_ALLOWED, OpsError.INVALID_PARAMETER,
                MerchantError.INVALID_PARAMETER, "请求方法不受支持");
    }

    /** 请求的媒体类型与路由不匹配。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Response<Void>> unsupportedMediaType(HttpServletRequest request) {
        return failure(request, HttpStatus.UNSUPPORTED_MEDIA_TYPE, OpsError.INVALID_PARAMETER,
                MerchantError.INVALID_PARAMETER, "请求媒体类型不受支持");
    }

    private ResponseEntity<Response<Void>> failure(HttpServletRequest request, HttpStatus status, OpsError ops,
                                                   MerchantError merchant, String message) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/merchant/api/v1/") && status != HttpStatus.NOT_FOUND) {
            return ResponseEntity.internalServerError().cacheControl(CacheControl.noStore())
                    .body(new Response<>(MerchantError.INTERNAL_ERROR.getCode(), MerchantError.INTERNAL_ERROR.getMessage(), null));
        }
        String code = path.startsWith("/merchant/api/v1/") || path.startsWith("/platform/api/v1/")
                ? merchant.getCode() : ops.getCode();
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new Response<>(code, message, null));
    }
}
