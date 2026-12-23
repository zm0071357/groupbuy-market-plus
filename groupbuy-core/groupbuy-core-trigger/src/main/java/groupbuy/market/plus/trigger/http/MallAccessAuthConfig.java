package groupbuy.market.plus.trigger.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

/** 开放接口统一根据商城服务端凭证确定请求归属。 */
@Configuration
public class MallAccessAuthConfig implements WebMvcConfigurer {

    /** 鉴权后写入的商城标识。 */
    public static final String MALL_ID_ATTRIBUTE = "groupbuy.authenticatedMallId";
    private static final String BEARER = "Bearer ";
    private static final String[] EXISTING_TRADE_PATHS = {
            "/trade/lock_order", "/trade/settle_order", "/trade/refund_order",
            "/trade/team_progress/{teamId}", "/trade/orders/{outTradeNo}", "/trade/refund_result"
    };

    private final MallAccessService service;
    private final ObjectMapper objectMapper;

    /** 装配商城接入鉴权及业务响应序列化。 */
    public MallAccessAuthConfig(MallAccessService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(mallAuthentication(false))
                .addPathPatterns("/open/v1/group-buy", "/open/v1/group-buy/**", "/index/calc", "/trade/**")
                .excludePathPatterns(EXISTING_TRADE_PATHS);
        registry.addInterceptor(mallAuthentication(true)).addPathPatterns(EXISTING_TRADE_PATHS);
    }

    private HandlerInterceptor mallAuthentication(boolean allowDisabled) {
        return new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
                String token = authorization != null && authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())
                        ? authorization.substring(BEARER.length()) : null;
                try {
                    String mallId = allowDisabled ? service.authenticateExistingTrade(token) : service.authenticate(token);
                    request.setAttribute(MALL_ID_ATTRIBUTE, mallId);
                    return true;
                } catch (AppException exception) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                    response.setContentType("application/json");
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    objectMapper.writeValue(response.getWriter(), Response.builder()
                            .code(ResponseCodeEnum.E0043.getCode()).info("商城接口鉴权失败").build());
                    return false;
                }
            }
        };
    }
}
