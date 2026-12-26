package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.infrastructure.dao.DeveloperLogDao;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** 诊断写入与真实查询线程隔离，查询保留窗口由部署侧统一控制。 */
@Slf4j
@Repository
public class MyBatisDeveloperLogRepository implements DeveloperLogRepository, DisposableBean {
    private final DeveloperLogDao dao;
    private final int days;
    private final AtomicLong dropped = new AtomicLong();
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2048),r -> {
                Thread worker = new Thread(r,"mall-service-log-writer");
                worker.setDaemon(true);
                return worker;
            });

    public MyBatisDeveloperLogRepository(DeveloperLogDao dao,@Value("${GROUPBUY_DEVELOPER_LOG_DAYS:30}") int days) {
        if (days < 1 || days > 365) throw new IllegalArgumentException("日志保留天数应在 1 到 365 之间");
        this.dao = dao;
        this.days = days;
    }

    @Override public void record(String id,Result result,Long revision) {
        // 显式测试先记结果再返回，页面随后便能重读。真实服务异步记录，拒绝时不影响业务。
        if (revision != null) write(id,result,revision);
        else try { executor.execute(() -> write(id,result,null)); }
        catch (RuntimeException ex) { dropped(ex); }
    }
    private void write(String id,Result result,Long revision) {
        try { dao.insert(id,result,revision); }
        catch (RuntimeException ex) { dropped(ex); }
    }
    private void dropped(RuntimeException ex) {
        long count = dropped.incrementAndGet();
        if (count % 100 == 1) log.warn("开发者服务日志写入失败 count={} reason={}",count,ex.getClass().getSimpleName());
    }
    @Override public Instant lastAuthenticatedCall(String id) {
        return dao.lastAuthenticatedCall(id,Instant.now().minus(days,ChronoUnit.DAYS));
    }
    @Override public List<Check> checks(String id,long revision) {
        return dao.checks(id,revision,Instant.now().minus(days,ChronoUnit.DAYS));
    }
    @Override public List<Call> list(String id,Filter filter,String team,List<String> numbers) {
        return dao.list(id,filter,team,numbers);
    }
    @Override public void destroy() {
        executor.shutdown();
        try { if (!executor.awaitTermination(5,TimeUnit.SECONDS)) executor.shutdownNow(); }
        catch (InterruptedException e) { executor.shutdownNow(); Thread.currentThread().interrupt(); }
    }
}
