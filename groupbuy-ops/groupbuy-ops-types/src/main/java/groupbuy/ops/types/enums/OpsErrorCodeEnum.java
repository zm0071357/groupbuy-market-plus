package groupbuy.ops.types.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 运营服务对调用方公开的业务错误。 */
@Getter
@AllArgsConstructor
public enum OpsErrorCodeEnum {
    INVALID_PARAMETER("E1001", "请求参数不合法"),
    UNAUTHENTICATED("E1002", "登录凭证无效或会话已失效"),
    FORBIDDEN("E1003", "没有操作权限"),
    NOT_FOUND("E1004", "记录不存在"),
    CONFLICT("E1005", "记录状态冲突"),
    CORE_UNAVAILABLE("E1006", "暂时无法读取拼团核心服务"),
    CORE_WRITE_UNCERTAIN("E1007", "写入结果待确认，请先刷新并核对状态"),
    MALL_IDENTIFIER_TAKEN("E1008", "商城编号已被占用，请联系运营核对登记结果"),
    INTERNAL_ERROR("E1000", "系统处理失败");

    private final String code;
    private final String message;
}
