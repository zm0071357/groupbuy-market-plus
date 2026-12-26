package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.mall.adapter.port.DeveloperCallPort;
import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import groupbuy.market.plus.infrastructure.dao.DeveloperCallDao;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** 独立有界队列，写日志不能占用商城通知发送位等待数据库。 */
@Component
@Slf4j
public class DeveloperCallWriter implements DeveloperCallPort, DisposableBean {
    private final DeveloperCallDao dao;
    private final int retention;
    private final AtomicLong dropped = new AtomicLong();
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2048),r -> {
                Thread worker = new Thread(r,"developer-call-writer");
                worker.setDaemon(true);
                return worker;
            });

    public DeveloperCallWriter(DeveloperCallDao dao, @Value("${GROUPBUY_DEVELOPER_LOG_DAYS:30}") int days) {
        if (days < 1 || days > 365) throw new IllegalArgumentException("日志保留天数应在 1 至 365 之间");
        this.dao = dao;
        this.retention = days;
    }

    @Override public void publish(DeveloperCall record) {
        try {
            executor.execute(() -> {
                try { dao.insert(record); }
                catch (RuntimeException ex) { dropped(ex); }
            });
        } catch (RuntimeException ex) { dropped(ex); }
    }

    private void dropped(RuntimeException error) {
        long count = dropped.incrementAndGet();
        if (count % 100 == 1) log.warn("开发者调用日志写入失败 count={} reason={}",count,error.getClass().getSimpleName());
    }

    @Override public int purgeExpired() {
        int total = 0;
        Instant cutoff = Instant.now().minus(retention, ChronoUnit.DAYS);
        for (int batch=0;batch<20;batch++) {
            int changed = dao.expire(cutoff);
            total += changed;
            if (changed < 500) break;
        }
        return total;
    }

    @Override public void destroy() {
        executor.shutdown();
        try { if (!executor.awaitTermination(5,TimeUnit.SECONDS)) executor.shutdownNow(); }
        catch (InterruptedException ex) { executor.shutdownNow(); Thread.currentThread().interrupt(); }
    }
}
