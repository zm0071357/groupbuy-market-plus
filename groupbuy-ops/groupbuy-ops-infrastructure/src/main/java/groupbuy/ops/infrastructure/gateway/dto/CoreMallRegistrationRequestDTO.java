package groupbuy.ops.infrastructure.gateway.dto;

/** 核心服务登记并启用商城所需的冻结资料。 */
public record CoreMallRegistrationRequestDTO(String mallId, String name, String callbackUrl) {
}
