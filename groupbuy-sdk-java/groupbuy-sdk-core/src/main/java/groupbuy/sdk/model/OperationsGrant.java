package groupbuy.sdk.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/** 商城运营单独授权。 */
@Getter
public final class OperationsGrant {
    private final String decision;
    private final String permissionVersion;

    /** 保留原始标识及可空字段。 */
    @Builder
    @JsonCreator
    public OperationsGrant(
            @JsonProperty("decision") String decision,
            @JsonProperty("permissionVersion") String permissionVersion) {
        this.decision = decision;
        this.permissionVersion = permissionVersion;
    }

}
