package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.workbench.OperationsWorkbenchRepository;
import groupbuy.ops.domain.workbench.WorkbenchViews.*;
import groupbuy.ops.infrastructure.dao.OperationsWorkbenchDao;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** 读取 OPS 业务表及店铺名称快照。 */
@Repository
public class OperationsWorkbenchRepositoryAdapter implements OperationsWorkbenchRepository {
    private final OperationsWorkbenchDao dao;
    private final ObjectMapper mapper;

    public OperationsWorkbenchRepositoryAdapter(OperationsWorkbenchDao dao, ObjectMapper mapper) {
        this.dao = dao;
        this.mapper = mapper;
    }

    @Override
    public Inbox inbox() {
        return dao.inbox();
    }

    @Override
    public List<QueueItem> queue(String status, Instant afterTime, Long afterId, int take) {
        return dao.queue(status, afterTime, afterId, take);
    }

    @Override
    public List<Daily> daily(String mallId, String merchantId, String group, Instant now, Instant from, Instant to, int offset, int take) {
        return dao.daily(mallId, merchantId, group, now, from, to, offset, take).stream().map(this::daily).toList();
    }

    @Override
    public Optional<Daily> publishedDaily(String mallId, String id) {
        return Optional.ofNullable(dao.publishedDaily(mallId, id)).map(this::daily);
    }

    @Override
    public List<Campaign> campaigns(String mallId, String status, Instant now, int offset, int take) {
        return dao.campaigns(mallId, status, now, offset, take);
    }

    @Override
    public boolean campaignExists(String mallId, long campaignId) {
        return dao.campaignExists(mallId, campaignId) != 0;
    }

    @Override
    public List<Submission> submissions(String mallId, long campaignId, String merchantId, String status, int offset, int take) {
        return dao.submissions(mallId, campaignId, merchantId, status, offset, take);
    }

    @Override
    public List<Shop> shops(String mallId, int offset, int take) {
        return dao.shops(mallId, offset, take);
    }

    @Override
    public List<Shop> shopsByIds(String mallId, List<String> merchantIds) {
        return merchantIds.isEmpty() ? List.of() : dao.shopsByIds(mallId, merchantIds);
    }

    @Override
    public Map<String, String> shopNames(String mallId, List<String> merchantIds) {
        return merchantIds.isEmpty() ? Map.of() : dao.shopNames(mallId, merchantIds).stream()
                .filter(value -> value.shopName() != null)
                .collect(Collectors.toMap(OperationsWorkbenchDao.ShopName::merchantId, OperationsWorkbenchDao.ShopName::shopName));
    }

    @Override
    public void saveShopName(String mallId, String merchantId, String shopName) {
        dao.saveShopName(mallId, merchantId, shopName);
    }

    private Daily daily(OperationsWorkbenchDao.DailyRow row) {
        try {
            return new Daily(row.id(), row.merchantId(), row.shopName(), row.version(), row.status(),
                    row.goodsName(), row.originalPrice(), mapper.readValue(row.specJson(), ShopDailyActivity.Spec.class),
                    row.activityId(), row.reason());
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("读取日常活动配置失败", failure);
        }
    }
}
