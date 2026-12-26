package groupbuy.sdk.boot;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.*;

/** 接入参数不包含平台主密钥，禁止序列化到日志。 */
@Getter @Setter
@ConfigurationProperties("groupbuy")
public class GroupBuyProperties {
    private boolean enabled;
    private String mallId;
    private final Client client = new Client();
    private final Receiver receiver = new Receiver();

    @Getter @Setter
    public static class Client {
        private boolean enabled = true;
        private String platformBaseUrl, apiKey, callbackUrl;
        private int readAttempts = 2, writeAttempts = 1, budgetMillis = 8000;
    }

    @Getter @Setter
    public static class Receiver {
        private boolean enabled, globalBearer;
        private String pathPrefix = "/groupbuy", publicBaseUrl;
        private List<String> enabledEndpoints = new ArrayList<>();
        private Map<String,String> paths = new HashMap<>(), credentials = new HashMap<>();
        private Map<String,Boolean> bearerEnabled = new HashMap<>();
        private final Webhook webhook = new Webhook();
    }

    @Getter @Setter
    public static class Webhook {
        private List<String> verificationKeys = new ArrayList<>();
        private int maxClockSkewSeconds = 300;
    }
}
