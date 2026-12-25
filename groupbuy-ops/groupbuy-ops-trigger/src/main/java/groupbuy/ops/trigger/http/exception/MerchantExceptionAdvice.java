package groupbuy.ops.trigger.http.exception;

import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.CreatedAccountResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.context.MessageSourceResolvable;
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
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

/** 将商家端业务拒绝和 HTTP 参数异常映射为统一响应。 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(annotations = MerchantApiEndpoint.class)
public class MerchantExceptionAdvice {

    /** 使用业务错误码和可公开的描述返回失败。 */
    @ExceptionHandler(MerchantException.class)
    public ResponseEntity<Response<?>> business(MerchantException failure) {
        Object data = failure.getError() == MerchantErrorCodeEnum.ACCOUNT_CREATED && failure.getCreatedUsername() != null
                ? new CreatedAccountResponseDTO(failure.getCreatedUsername()) : null;
        return response(failure.getError(), failure.getMessage(), data);
    }

    /** 当前运营会话失效时阻断邮箱绑定。 */
    @ExceptionHandler(OpsException.class)
    public ResponseEntity<Response<?>> operatorError(OpsException failure) {
        MerchantErrorCodeEnum error = switch (failure.getError()) {
            case UNAUTHENTICATED -> MerchantErrorCodeEnum.UNAUTHENTICATED;
            case FORBIDDEN -> MerchantErrorCodeEnum.FORBIDDEN;
            default -> MerchantErrorCodeEnum.INTERNAL_ERROR;
        };
        return response(error, error.getMessage());
    }

    /** 格式错误时统一返回参数错误。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Response<?>> invalidParameter() {
        return response(MerchantErrorCodeEnum.INVALID_PARAMETER, MerchantErrorCodeEnum.INVALID_PARAMETER.getMessage());
    }

    /** 保留申请编号和分页参数已有的公开提示。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Response<?>> invalidMethodParameter(HandlerMethodValidationException failure) {
        String message = failure.getValueResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream())
                .map(MessageSourceResolvable::getDefaultMessage)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(MerchantErrorCodeEnum.INVALID_PARAMETER.getMessage());
        return response(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }

    /** 不存在的资源统一返回 404。 */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<Response<?>> notFound() {
        return response(MerchantErrorCodeEnum.NOT_FOUND, MerchantErrorCodeEnum.NOT_FOUND.getMessage());
    }

    /** 记录已校验的操作身份、申请编号和脱敏异常链。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<?>> unknown(Exception failure, HttpServletRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        String operation = handler instanceof HandlerMethod method ? method.getMethod().getName() : "unknown";
        log.error("商家接口执行失败 operation={} merchantAccountId={} operatorId={} applicationId={}",
                operation, MerchantSessionInterceptor.authenticatedActorId(request),
                OpsSessionInterceptor.authenticatedActorId(request), applicationId(request),
                SanitizedException.forLogging(failure));
        return response(MerchantErrorCodeEnum.INTERNAL_ERROR, MerchantErrorCodeEnum.INTERNAL_ERROR.getMessage());
    }

    private static Long applicationId(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attribute instanceof Map<?, ?> variables && variables.get("id") instanceof String id) {
            try {
                long parsed = Long.parseLong(id);
                return parsed > 0 ? parsed : null;
            } catch (NumberFormatException ignored) {
                // 路由值可能包含任意文本，日志只记录有效的申请编号。
            }
        }
        return null;
    }

    private static ResponseEntity<Response<?>> response(MerchantErrorCodeEnum error, String message) {
        return response(error, message, null);
    }

    private static ResponseEntity<Response<?>> response(MerchantErrorCodeEnum error, String message, Object data) {
        HttpStatus status = switch (error) {
            case INVALID_PARAMETER, INVALID_VERIFICATION_CODE -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED, INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, EMAIL_PROOF_REQUIRED -> HttpStatus.FORBIDDEN;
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
        return result.body(new Response<>(error.getCode(), message, data));
    }
}
