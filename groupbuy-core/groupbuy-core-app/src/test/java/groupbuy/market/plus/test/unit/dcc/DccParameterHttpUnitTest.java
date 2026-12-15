package groupbuy.market.plus.test.unit.dcc;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.configuration.adapter.repository.DccParameterRepository;
import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;
import groupbuy.market.plus.domain.configuration.service.DccParameterManagementService;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.DCCController;
import org.junit.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class DccParameterHttpUnitTest {

    private static final String ADMIN_PATH = "/admin/group-buy/dcc/config";
    private static final String LEGACY_PATH = "/dcc/config/update";
    private static final String TOKEN = "T".repeat(32);
    private static final String AUTHORIZATION = "Bearer " + TOKEN;

    @Test
    public void bothWriteRoutesEnforceManagementCredentialsIncludingTrailingSlash() throws Exception {
        try (AnnotationConfigWebApplicationContext context = createContext()) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            DccParameterRepository repository = context.getBean(DccParameterRepository.class);

            mvc.perform(get(ADMIN_PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("E0043"));
            mvc.perform(put(ADMIN_PATH + "/cutRange").contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"0\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("E0043"));
            for (String path : new String[]{LEGACY_PATH, LEGACY_PATH + "/"}) {
                mvc.perform(post(path).param("key", "cutRange").param("value", "0"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("E0043"));
            }
            verifyNoInteractions(repository);
        }
    }

    @Test
    public void listsDurableValuesAndValidatesAllWritesIncludingLegacyRoute() throws Exception {
        try (AnnotationConfigWebApplicationContext context = createContext()) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            DccParameterRepository repository = context.getBean(DccParameterRepository.class);
            when(repository.findValue(DccParameter.CUT_RANGE)).thenReturn("75");

            mvc.perform(get(ADMIN_PATH).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(4))
                    .andExpect(jsonPath("$.data[3].key").value("paymentReportWindowSeconds"))
                    .andExpect(jsonPath("$.data[3].value").value("300"))
                    .andExpect(jsonPath("$.data[0].value").value("0"))
                    .andExpect(jsonPath("$.data[1].key").value("cutRange"))
                    .andExpect(jsonPath("$.data[1].value").value("75"));
            mvc.perform(put(ADMIN_PATH + "/scBlack").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\" s01,c01,s01 \"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.value").value("s01,c01"));
            mvc.perform(post(LEGACY_PATH).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .param("key", "scBlack").param("value", ""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.key").value("scBlack"))
                    .andExpect(jsonPath("$.data.value").value(""));
            mvc.perform(put(ADMIN_PATH + "/unknown").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"1\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0002"));
            mvc.perform(post(LEGACY_PATH).header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .param("key", "cutRange").param("value", "101"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0002"));
            mvc.perform(put(ADMIN_PATH + "/paymentReportWindowSeconds").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"600\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.value").value("600"));
            mvc.perform(put(ADMIN_PATH + "/paymentReportWindowSeconds").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"3601\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0002"));
            verify(repository).saveAndRefresh(DccParameter.PAYMENT_REPORT_WINDOW, "600");
            verify(repository).saveAndRefresh(DccParameter.SC_BLACK, "s01,c01");
            verify(repository).saveAndRefresh(DccParameter.SC_BLACK, "");
        }
    }

    private AnnotationConfigWebApplicationContext createContext() {
        AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfig.class);
        context.refresh();
        return context;
    }

    @TestConfiguration
    @EnableWebMvc
    @Import({DCCController.class, DccParameterManagementService.class})
    static class TestConfig {

        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }

        @Bean
        DccParameterRepository dccParameterRepository() {
            return mock(DccParameterRepository.class);
        }
    }
}
