package groupbuy.ops.trigger.http.exception;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.HandlerMapping;

/** 将单店工作区错误映射为接口协议响应。 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(annotations = ShopSsoEndpoint.class)
public class ShopSsoExceptionAdvice {
    @ExceptionHandler(ShopSsoException.class)
    public ResponseEntity<Response<Void>> business(ShopSsoException failure) {
        var builder = ResponseEntity.status(failure.status()).cacheControl(CacheControl.noStore());
        if (failure.status() == 401) {
            builder.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return builder.body(new Response<>(failure.code(), failure.getMessage(), null));
    }

    /** 核心中转请求未通过内部服务鉴权时沿用运营接口的鉴权失败结果。 */
    @ExceptionHandler(OpsException.class)
    public ResponseEntity<Response<Void>> intake(OpsException failure) {
        return switch (failure.getError()) {
            case UNAUTHENTICATED -> business(new ShopSsoException(401, OpsErrorCodeEnum.UNAUTHENTICATED.getCode(),
                    "商城接入服务未通过鉴权"));
            case INVALID_PARAMETER -> invalidRequest();
            default -> business(ShopSsoException.workspaceUnavailable());
        };
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            TypeMismatchException.class, MissingServletRequestParameterException.class, HandlerMethodValidationException.class})
    public ResponseEntity<Response<Void>> invalidRequest() {
        return business(ShopSsoException.invalidRequest());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Response<Void>> unknown(Exception failure, HttpServletRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        String operation = handler instanceof HandlerMethod method ? method.getMethod().getName() : "unknown";
        log.error("商铺工作区接口失败 operation={}", operation, SanitizedException.forLogging(failure));
        return business(ShopSsoException.workspaceUnavailable());
    }
}
