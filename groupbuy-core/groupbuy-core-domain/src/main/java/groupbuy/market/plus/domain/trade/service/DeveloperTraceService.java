package groupbuy.market.plus.domain.trade.service;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeTraceRepository;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;
import java.util.Set;

/** 只允许按四种业务编号精确定位。不存在与无权访问的交易一律返回空快照。 */
@Service
public class DeveloperTraceService {
    private final TradeTraceRepository traces;
    public DeveloperTraceService(TradeTraceRepository traces) { this.traces=traces; }

    public TradeTraceRepository.Snapshot trace(String mallId,String type,String key) {
        if (!ActivityOwnerVO.isValidMallId(mallId) || type == null
                || !Set.of("OUT_TRADE_NO","ORDER_ID","TEAM_ID","EVENT_ID").contains(type)
                || key == null || !key.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(),"交易查询参数无效");
        }
        return traces.find(mallId,type,key);
    }
}
