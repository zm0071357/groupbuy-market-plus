package groupbuy.ops.trigger.http.exception;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MerchantExceptionAdviceTest {

    @Test
    void unexpectedFailureLogsBusinessIdsAndRedactsTheEntireCauseChain() throws Exception {
        IMerchantAuthCaseService auth = mock(IMerchantAuthCaseService.class);
        when(auth.current("sample-token")).thenReturn(
                new MerchantIdentityVO(41L, "merchant@example.test", AccountRoleEnum.MALL_DEVELOPER, "00000041"));
        var interceptor = new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(interceptor, "auth", auth);
        var request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer sample-token");
        var handler = new HandlerMethod(this, getClass().getDeclaredMethod(
                "unexpectedFailureLogsBusinessIdsAndRedactsTheEntireCauseChain"));
        request.setAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE, handler);
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "23"));
        interceptor.preHandle(request, new MockHttpServletResponse(), handler);

        var failure = new IllegalStateException("private SQL detail",
                new IllegalArgumentException("private payload detail"));
        failure.addSuppressed(new IllegalStateException("private compensation detail"));
        Logger logger = (Logger) LoggerFactory.getLogger(MerchantExceptionAdvice.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var response = new MerchantExceptionAdvice().unknown(failure, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getCode()).isEqualTo("E2000");

            assertThat(appender.list).hasSize(1);
            ILoggingEvent logged = appender.list.get(0);
            assertThat(logged.getFormattedMessage()).contains("merchantAccountId=41", "applicationId=23")
                    .doesNotContain("sample-token", "merchant@example.test");
            assertThat(logged.getThrowableProxy()).isNotNull();
            assertThat(ThrowableProxyUtil.asString(logged.getThrowableProxy()))
                    .contains("IllegalStateException", "IllegalArgumentException", "Caused by", "Suppressed")
                    .doesNotContain("private SQL detail", "private payload detail", "private compensation detail");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
