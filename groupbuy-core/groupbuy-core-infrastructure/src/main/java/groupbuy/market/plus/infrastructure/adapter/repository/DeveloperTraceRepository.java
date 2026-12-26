package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.trade.adapter.repository.TradeTraceRepository;
import groupbuy.market.plus.infrastructure.dao.DeveloperTraceDao;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/** 统一读取一个事务快照，单组最多返回一百条订单和一百条任务，优先包含搜索目标。 */
@Repository
public class DeveloperTraceRepository implements TradeTraceRepository {
    private final DeveloperTraceDao dao;
    public DeveloperTraceRepository(DeveloperTraceDao dao) { this.dao=dao; }

    @Override @Transactional(readOnly=true)
    public Snapshot find(String mallId,String type,String key) {
        String id = dao.resolve(mallId,type,key);
        Team team = id == null ? null : dao.team(mallId,id);
        if (team == null) return new Snapshot(null,List.of(),List.of(),false);
        List<Order> orders = dao.orders(mallId,id,key);
        List<Task> tasks = dao.tasks(mallId,id,key);
        return new Snapshot(team,orders.stream().limit(100).toList(),tasks.stream().limit(100).toList(),
                orders.size()>100 || tasks.size()>100);
    }
}
