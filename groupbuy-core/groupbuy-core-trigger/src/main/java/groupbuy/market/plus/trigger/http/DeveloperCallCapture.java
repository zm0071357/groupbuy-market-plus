package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.*;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.adapter.port.DeveloperCallPort;
import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.context.request.*;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.*;
import javax.servlet.http.*;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.Map;

/** 仅在商城认证完成后采集固定接口的业务编号，绝不缓存原始请求或响应。 */
@ControllerAdvice
public class DeveloperCallCapture extends RequestBodyAdviceAdapter implements ResponseBodyAdvice<Object>,
        HandlerInterceptor, WebMvcConfigurer {
    private static final String ATTR = DeveloperCallCapture.class.getName();
    private static final Map<String,String> OPS = Map.ofEntries(
            Map.entry("/index/calc","TRIAL"),Map.entry("/trade/lock_order","LOCK"),
            Map.entry("/trade/settle_order","PAYMENT"),Map.entry("/trade/refund_order","REFUND"),
            Map.entry("/trade/refund_result","REFUND_RESULT"),Map.entry("/trade/invite","INVITE"),
            Map.entry("/trade/team_progress/{teamId}","TEAM"),Map.entry("/trade/orders/{outTradeNo}","ORDER"),
            Map.entry("/trade/skip_group","SKIP"),Map.entry("/trade/skip_group/balance","BALANCE"),
            Map.entry("/open/v1/group-buy/shop-sso/launches","SSO"),Map.entry("/open/v1/group-buy/audience-tags","TAGS"));
    private final DeveloperCallPort sink;
    public DeveloperCallCapture(DeveloperCallPort sink) { this.sink = sink; }

    private static final class Call {
        final long start = System.nanoTime();
        final Instant at = Instant.now();
        final String requestId = DeveloperCall.newId();
        String operation, mall, number, order, team, trial, code;
    }

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).order(100).addPathPatterns("/index/calc","/trade/**","/open/v1/group-buy/**");
    }

    @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String mall = (String) request.getAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE);
        String op = OPS.get(String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)));
        if (mall == null || op == null) return true;
        Call call = new Call();
        call.mall = mall;
        call.operation = op;
        if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?,?> vars) {
            call.number = (String) vars.get("outTradeNo");
            call.team = (String) vars.get("teamId");
        }
        request.setAttribute(ATTR,call);
        request.setAttribute("groupbuy.developer.requestId",call.requestId);
        response.setHeader("X-GroupBuy-Request-Id",call.requestId);
        return true;
    }
    private Call current() {
        RequestAttributes context = RequestContextHolder.getRequestAttributes();
        return context == null ? null : (Call)context.getAttribute(ATTR,RequestAttributes.SCOPE_REQUEST);
    }

    @Override public boolean supports(MethodParameter param, Type type, Class<? extends HttpMessageConverter<?>> converter) { return true; }
    @Override public boolean supports(MethodParameter param, Class<? extends HttpMessageConverter<?>> converter) { return true; }

    @Override public Object afterBodyRead(Object body, HttpInputMessage input, MethodParameter param, Type type,
                                           Class<? extends HttpMessageConverter<?>> converter) {
        Call c = current();
        if (c == null) return body;
        if (body instanceof LockOrderRequestDTO q) {
            c.number=q.getOutTradeNo(); c.team=q.getTeamId(); c.trial=q.getTrialRequestId();
        } else if (body instanceof SettleOrderRequestDTO q) c.number=q.getOutTradeNo();
        else if (body instanceof RefundOrderRequestDTO q) c.number=q.getOutTradeNo();
        else if (body instanceof MallRefundResultRequestDTO q) c.number=q.outTradeNo();
        else if (body instanceof SkipGroupDTO.Request q) c.number=q.outTradeNo();
        else if (body instanceof InviteRequestDTO q) c.team=q.getTeamId();
        return body;
    }

    @Override public Object beforeBodyWrite(Object body, MethodParameter param, MediaType media,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        Call c = current();
        if (c != null && body instanceof Response<?> result) {
            c.code=result.getCode();
            Object data = result.getData();
            if (data instanceof IndexResponseDTO trial) trial.setTrialRequestId(c.requestId);
            if (data instanceof LockOrderResponseDTO order) { c.order=order.getOrderId(); c.team=order.getTeamId(); }
            if (data instanceof SettleOrderResponseDTO paid) c.team=paid.getTeamId();
            if (data instanceof RefundOrderResponseDTO refund) { c.team=refund.getTeamId(); c.order=refund.getOrderId(); }
            if (data instanceof MallOrderStatusResponseDTO order) { c.team=order.teamId(); c.order=order.orderId(); }
            if (data instanceof SkipGroupDTO.Result skip) c.team=skip.teamId();
        }
        return body;
    }

    @Override public void afterCompletion(HttpServletRequest request,HttpServletResponse response,Object handler,Exception error) {
        if (!(request.getAttribute(ATTR) instanceof Call c)) return;
        boolean ok = error == null && response.getStatus() < 400 && "0000".equals(c.code);
        sink.publish(new DeveloperCall(c.mall,"API",c.operation,c.requestId,c.trial,false,ok,
                error != null || c.code == null ? "REQUEST_FAILED" : c.code,response.getStatus(),
                DeveloperCall.elapsed(c.start),c.number,c.order,c.team,null,c.at,null));
    }
}
