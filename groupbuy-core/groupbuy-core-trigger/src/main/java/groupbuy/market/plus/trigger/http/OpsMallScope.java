package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;

/** 从已经通过核心管理凭证鉴权的 OPS 请求解析商城管理范围。 */
final class OpsMallScope {

    static final String HEADER = "X-Ops-Mall-Scope";

    private OpsMallScope() {
    }

    static MallScope parse(String value) {
        if (value == null) {
            return MallScope.EXTERNAL;
        }
        try {
            return MallScope.valueOf(value);
        } catch (IllegalArgumentException exception) {
            ResponseCodeEnum code = ResponseCodeEnum.ILLEGAL_PARAMETER;
            throw new AppException(code.getCode(), code.getInfo());
        }
    }
}
