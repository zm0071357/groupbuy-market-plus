package groupbuy.compat;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.model.CustomerProfile;
import groupbuy.sdk.server.provider.CustomerEligibilityProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.util.Scanner;
import static org.junit.jupiter.api.Assertions.*;

class ConsumerTest {
    @Configuration
    @EnableAutoConfiguration
    static class Mall {
        @Bean CustomerEligibilityProvider eligibility() { return q -> new CustomerProfile(null, 0L, null); }
    }

    @Test void autoConfiguresAndServesAnActualRequest() throws Exception {
        try (ConfigurableApplicationContext context = SpringApplication.run(Mall.class,
                "--server.port=0", "--server.address=127.0.0.1", "--groupbuy.enabled=true", "--groupbuy.mall-id=a",
                "--groupbuy.client.api-key=demo", "--groupbuy.client.platform-base-url=https://example.test",
                "--groupbuy.receiver.enabled=true","--groupbuy.receiver.enabled-endpoints=customer-eligibility")) {
            assertNotNull(context.getBean(GroupBuyClient.class));
            String root = "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port");
            HttpURLConnection connection = (HttpURLConnection)new URL(root + "/groupbuy/customer/eligibility?userId=x").openConnection();
            connection.setReadTimeout(5000);
            try (InputStream input = connection.getInputStream(); Scanner scanner = new Scanner(input, "UTF-8")) {
                assertEquals(200, connection.getResponseCode());
                assertEquals("{\"completedOrderCount\":0}", scanner.nextLine());
            } finally { connection.disconnect(); }
        }
    }
}
