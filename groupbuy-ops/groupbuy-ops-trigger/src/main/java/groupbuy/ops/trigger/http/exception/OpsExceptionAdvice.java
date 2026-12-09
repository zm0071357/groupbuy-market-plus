package groupbuy.ops.trigger.http.exception;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import lombok.extern.slf4j.Slf4j;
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

/** 将鉴权、参数错误和业务异常映射为不含敏感值的统一响应。 */
@Slf4j
@RestControllerAdvice(basePackages = "groupbuy.ops.trigger.http")
public class OpsExceptionAdvice {

    /** 业务规则判断失败。 */
    @ExceptionHandler(OpsException.class)
    public ResponseEntity<Response<Void>> business(OpsException failure) {
        return failure(failure.getError(), failure.getMessage());
    }

    /** 请求体、路径参数或查询参数不符合接口契约。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Response<Void>> invalidParameter() {
        return failure(OpsErrorCodeEnum.INVALID_PARAMETER);
    }

    /** 异常内容可能包含请求或持久化值，日志仅记录错误类型和位置。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unknown(Exception failure) {
        StackTraceElement[] trace = failure.getStackTrace();
        log.error("运营接口执行失败，异常类型={}，位置={}", failure.getClass().getName(),
                trace.length == 0 ? null : trace[0]);
        return failure(OpsErrorCodeEnum.INTERNAL_ERROR);
    }

    private ResponseEntity<Response<Void>> failure(OpsErrorCodeEnum error) {
        return failure(error, error.getMessage());
    }

    private ResponseEntity<Response<Void>> failure(OpsErrorCodeEnum error, String info) {
        HttpStatus status = switch (error) {
            case INVALID_PARAMETER -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT, MALL_IDENTIFIER_TAKEN -> HttpStatus.CONFLICT;
            case CORE_UNAVAILABLE -> HttpStatus.BAD_GATEWAY;
            case CORE_WRITE_UNCERTAIN -> HttpStatus.GATEWAY_TIMEOUT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status).cacheControl(CacheControl.noStore());
        if (status == HttpStatus.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return response.body(new Response<>(error.getCode(), info, null));
    }
}
