package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 一次性工作台跳转地址和有效秒数，不得记录到日志。 */
@Getter
public final class Launch {
    private final String launchUrl;
    private final Integer expiresInSeconds;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public Launch(
            @JsonProperty("launchUrl") String launchUrl,
            @JsonProperty("expiresInSeconds") Integer expiresInSeconds) {
        this.launchUrl = launchUrl;
        this.expiresInSeconds = expiresInSeconds;
    }

}
