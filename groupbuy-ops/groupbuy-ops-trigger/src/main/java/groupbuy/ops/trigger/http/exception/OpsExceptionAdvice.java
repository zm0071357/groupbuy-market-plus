package groupbuy.ops.trigger.http.exception;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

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
            TypeMismatchException.class, MissingServletRequestParameterException.class,
            HandlerMethodValidationException.class})
    public ResponseEntity<Response<Void>> invalidParameter() {
        return failure(OpsErrorCodeEnum.INVALID_PARAMETER);
    }

    /** 记录操作标识和去除原始异常消息后的调用栈。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unknown(Exception failure, HttpServletRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        String operation = handler instanceof HandlerMethod method ? method.getMethod().getName() : "unknown";
        Throwable sanitized = SanitizedException.forLogging(failure);
        log.error("运营接口执行失败 operation={} actorId={} targetUserId={}", operation,
                OpsSessionInterceptor.authenticatedActorId(request), targetUserId(request), sanitized);
        return failure(OpsErrorCodeEnum.INTERNAL_ERROR);
    }

    private static Long targetUserId(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attribute instanceof Map<?, ?> variables && variables.get("userId") instanceof String userId) {
            try {
                return Long.valueOf(userId);
            } catch (NumberFormatException ignored) {
                // 路由参数未经校验时，避免将原始值写入日志。
            }
        }
        return null;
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
