package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 商城已登记的人群标签。 */
@Getter
public final class AudienceTag {
    private final String tagId;
    private final String tagName;
    private final Boolean enabled;
    private final Boolean availableToShops;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public AudienceTag(
            @JsonProperty("tagId") String tagId,
            @JsonProperty("tagName") String tagName,
            @JsonProperty("enabled") Boolean enabled,
            @JsonProperty("availableToShops") Boolean availableToShops) {
        this.tagId = tagId;
        this.tagName = tagName;
        this.enabled = enabled;
        this.availableToShops = availableToShops;
    }

}
