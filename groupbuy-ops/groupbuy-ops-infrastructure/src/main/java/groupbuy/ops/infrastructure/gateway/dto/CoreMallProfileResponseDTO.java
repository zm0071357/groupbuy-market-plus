package groupbuy.ops.infrastructure.gateway.dto;

/** 供审核和通知使用的核心商城最新配置。 */
public record CoreMallProfileResponseDTO(String mallId, boolean enabled, String callbackUrl, String name) {
}
