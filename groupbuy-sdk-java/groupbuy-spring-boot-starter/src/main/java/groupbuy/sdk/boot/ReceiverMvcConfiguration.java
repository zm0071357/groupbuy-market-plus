package groupbuy.sdk.boot;

import groupbuy.sdk.protocol.Checks;
import groupbuy.sdk.server.GroupBuyReceiver;
import groupbuy.sdk.server.protocol.*;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.io.*;
import java.lang.reflect.Method;
import java.util.List;

/** 只注册选中的专用路由，不修改宿主转换器或全局安全配置。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "groupbuy.receiver", name = "enabled", havingValue = "true")
class ReceiverMvcConfiguration {
    @Bean
    SmartInitializingSingleton groupBuyRoutes(GroupBuyReceiver receiver, GroupBuyProperties properties,
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping) throws NoSuchMethodException {
        String prefix = properties.getReceiver().getPathPrefix();
        Checks.require(prefix != null && prefix.matches("(?:/[A-Za-z0-9._-]+)*")
                && java.net.URI.create(prefix).normalize().toString().equals(prefix), "receiver.path-prefix");
        Method handle = Handler.class.getMethod("handle", HttpHeaders.class, MultiValueMap.class, InputStream.class);
        return () -> receiver.routes().forEach((path, endpoint) -> {
            String url = prefix + path;
            for (RequestMappingInfo existing : mapping.getHandlerMethods().keySet()) {
                if (existing.getPatternValues().contains(url) && (existing.getMethodsCondition().getMethods().isEmpty()
                        || existing.getMethodsCondition().getMethods().contains(RequestMethod.valueOf(endpoint.method())))) {
                    throw new IllegalStateException("商城服务路由已被占用 " + url);
                }
            }
            RequestMappingInfo info = RequestMappingInfo.paths(url).methods(RequestMethod.valueOf(endpoint.method()))
                    .options(mapping.getBuilderConfiguration()).build();
            mapping.registerMapping(info, new Handler(receiver, endpoint, path), handle);
        });
    }

    /** 使用公共 MVC 方法参数，避免绑定某一代 Servlet API。 */
    public static final class Handler {
        private final GroupBuyReceiver receiver;
        private final Endpoint endpoint;
        private final String path;
        Handler(GroupBuyReceiver receiver, Endpoint endpoint, String path) {
            this.receiver = receiver;
            this.endpoint = endpoint;
            this.path = path;
        }

        /** 在入口对原始正文限长，交由 SDK 验签或转换。 */
        @ResponseBody
        public ResponseEntity<byte[]> handle(@RequestHeader HttpHeaders headers,
                @RequestParam MultiValueMap<String,String> query, InputStream input) throws IOException {
            if (headers.getContentLength() > endpoint.requestLimit()) return ResponseEntity.status(413).build();
            if (endpoint != Endpoint.CUSTOMER && (headers.getContentType() == null
                    || !MediaType.APPLICATION_JSON.isCompatibleWith(headers.getContentType()))) {
                return ResponseEntity.status(415).build();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = input.read(buffer)) != -1;) {
                if (out.size() + n > endpoint.requestLimit()) return ResponseEntity.status(413).build();
                out.write(buffer,0,n);
            }
            List<String> users = query.get("userId");
            String user = users == null || users.size() != 1 ? null : users.get(0);
            OutboundResponse response = receiver.handle(new InboundRequest(endpoint.method(),path,headers,user,out.toByteArray()));
            return ResponseEntity.status(response.getStatus()).cacheControl(CacheControl.noStore())
                    .contentType(MediaType.parseMediaType(response.getContentType())).body(response.getBody());
        }
    }
}
