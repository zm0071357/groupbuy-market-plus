package groupbuy.merchant.trigger.http.exception;

import groupbuy.merchant.api.response.Response;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 将商家端业务拒绝和 HTTP 参数异常映射为统一响应。 */
@RestControllerAdvice
public class MerchantExceptionAdvice {

    private static final Logger LOGGER = LoggerFactory.getLogger(MerchantExceptionAdvice.class);

    /** 使用业务错误码和可公开的描述返回失败。 */
    @ExceptionHandler(MerchantException.class)
    public ResponseEntity<Response<Void>> business(MerchantException failure) {
        return response(failure.getError(), failure.getMessage());
    }

    /** 格式错误时统一返回参数错误。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Response<Void>> invalidParameter() {
        return response(MerchantError.INVALID_PARAMETER, MerchantError.INVALID_PARAMETER.getMessage());
    }

    /** 不存在的资源统一返回 404。 */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<Response<Void>> notFound() {
        return response(MerchantError.NOT_FOUND, MerchantError.NOT_FOUND.getMessage());
    }

    /** 异常日志只记录类型与位置，避免记录账号、验证码或令牌。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unknown(Exception failure) {
        StackTraceElement[] trace = failure.getStackTrace();
        LOGGER.error("商家接口执行失败，异常类型={}，位置={}", failure.getClass().getName(),
                trace.length == 0 ? null : trace[0]);
        return response(MerchantError.INTERNAL_ERROR, MerchantError.INTERNAL_ERROR.getMessage());
    }

    private static ResponseEntity<Response<Void>> response(MerchantError error, String message) {
        HttpStatus status = switch (error) {
            case INVALID_PARAMETER, INVALID_VERIFICATION_CODE -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED, INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT, ACCOUNT_EXISTS, ACCOUNT_CREATED -> HttpStatus.CONFLICT;
            case OPS_UNAVAILABLE -> HttpStatus.BAD_GATEWAY;
            case OPS_WRITE_UNCERTAIN -> HttpStatus.GATEWAY_TIMEOUT;
            case AUTH_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        var result = ResponseEntity.status(status).cacheControl(CacheControl.noStore());
        if (status == HttpStatus.UNAUTHORIZED) {
            result.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return result.body(new Response<>(error.getCode(), message, null));
    }
}
