package groupbuy.ops.trigger.http;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将鉴权、参数错误和业务异常映射为不含敏感值的统一响应。 */
@RestControllerAdvice
public class OpsExceptionAdvice {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpsExceptionAdvice.class);

    /** 业务规则判断失败。 */
    @ExceptionHandler(OpsException.class)
    public ResponseEntity<OpsResponse<Void>> business(OpsException failure) {
        return failure(failure.getError(), failure.getMessage());
    }

    /** 缺失、过期或已撤销的会话。 */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<OpsResponse<Void>> unauthenticated() {
        return failure(OpsError.UNAUTHENTICATED);
    }

    /** 角色或操作权限未授予当前操作员。 */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public ResponseEntity<OpsResponse<Void>> forbidden() {
        return failure(OpsError.FORBIDDEN);
    }

    /** 请求体、路径参数或查询参数不符合接口契约。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<OpsResponse<Void>> invalidParameter() {
        return failure(OpsError.INVALID_PARAMETER);
    }

    /** 请求方法与声明的路由操作不匹配。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<OpsResponse<Void>> methodNotAllowed() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).cacheControl(CacheControl.noStore())
                .body(new OpsResponse<>(OpsError.INVALID_PARAMETER.getCode(), "请求方法不受支持", null));
    }

    /** 请求的媒体类型与接口契约不匹配。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<OpsResponse<Void>> unsupportedMediaType() {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).cacheControl(CacheControl.noStore())
                .body(new OpsResponse<>(OpsError.INVALID_PARAMETER.getCode(), "请求媒体类型不受支持", null));
    }

    /** 异常内容可能包含请求或持久化值，日志仅记录错误类型和位置。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<OpsResponse<Void>> unknown(Exception failure) {
        StackTraceElement[] trace = failure.getStackTrace();
        LOGGER.error("运营接口执行失败，异常类型={}，位置={}", failure.getClass().getName(),
                trace.length == 0 ? null : trace[0]);
        return failure(OpsError.INTERNAL_ERROR);
    }

    private ResponseEntity<OpsResponse<Void>> failure(OpsError error) {
        return failure(error, error.getMessage());
    }

    private ResponseEntity<OpsResponse<Void>> failure(OpsError error, String info) {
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
        return response.body(new OpsResponse<>(error.getCode(), info, null));
    }
}
