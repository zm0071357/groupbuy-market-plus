package groupbuy.market.plus.api.dto;

/** 管理面动态参数协议。 */
public final class DccParameterDTO {

    private DccParameterDTO() {
    }

    /** 写入参数时传入字符串值，黑名单可用空字符串清除。 */
    public record UpdateRequestDTO(String value) {
    }

    /** 参数名及当前已保存的字符串值。 */
    public record ParameterResponseDTO(String key, String value) {
    }
}
