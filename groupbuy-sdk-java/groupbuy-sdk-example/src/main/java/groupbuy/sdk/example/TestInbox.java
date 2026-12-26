package groupbuy.sdk.example;

import groupbuy.sdk.server.notify.SimulationHandler;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** 仅用于观察模拟投递的独立进程，内存窗口不提供真实交易的持久性保证。 */
@Component
@Profile("test-notify")
public class TestInbox implements SimulationHandler {
    private final Map<String,Step> received = new LinkedHashMap<>();
    private record Step(String scenario,String action,List<String> orders) {}

    @Override public synchronized boolean receive(Event event) {
        Step step = new Step(event.getScenario(),event.getAction(),event.getOrders());
        Step old = received.putIfAbsent(event.getEventId(),step);
        if (received.size()>1000) received.remove(received.keySet().iterator().next());
        boolean same = old == null || old.equals(step);
        System.out.println("联调事件 "+event.getEventId()+" · "+event.getAction()+" · "
                + (old == null ? "首次接收" : same ? "重复接收" : "同编号内容冲突"));
        return same;
    }

    synchronized int size() { return received.size(); }
}
