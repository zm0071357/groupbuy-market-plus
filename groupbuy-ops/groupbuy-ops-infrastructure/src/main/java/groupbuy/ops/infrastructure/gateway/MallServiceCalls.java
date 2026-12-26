package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.CallObservation;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.Result;
import java.util.UUID;
import java.util.function.Supplier;

/** 真实查询只记录固定操作名、耗时和结果。联调由外层单独记录，不产生第二条真实业务日志。 */
final class MallServiceCalls {
    private MallServiceCalls() {}

    static <T> T measure(DeveloperLogRepository logs, String mallId,String operation,Supplier<T> call) {
        if (logs == null || CallObservation.active()) return call.get();
        long start = System.nanoTime();
        try (var observation = new CallObservation()) {
            boolean completed = false;
            try {
                T value = call.get();
                completed = true;
                return value;
            } finally {
                var result = new Result(UUID.randomUUID().toString(),operation,completed,
                        completed ? "OK" : observation.reason(),observation.status(),(System.nanoTime()-start)/1_000_000,null);
                logs.record(mallId,result,null);
            }
        }
    }
}
