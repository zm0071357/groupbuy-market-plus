package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.dao.ShopDailyActivityDao;
import groupbuy.ops.infrastructure.dao.po.ShopDailyActivityPO;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 将日常拼团配置和排期状态持久化至共享数据库。 */
@Repository
public class ShopDailyRepositoryAdapter implements ShopDailyRepository {
    private final ShopDailyActivityDao dao;
    private final ObjectMapper mapper;

    public ShopDailyRepositoryAdapter(ShopDailyActivityDao dao, ObjectMapper mapper) {
        this.dao = dao;
        this.mapper = mapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withShopLock(String mallId, String merchantId, Supplier<T> work) {
        if (dao.lockShop(mallId, merchantId) == null) {
            throw ShopSsoException.accessDenied();
        }
        return work.get();
    }

    @Override
    public Optional<ShopDailyActivity> find(String mallId, String merchantId, String id) {
        return Optional.ofNullable(dao.find(mallId, merchantId, id)).map(this::read);
    }

    @Override
    public Optional<ShopDailyActivity> findForUpdate(String mallId, String merchantId, String id) {
        return Optional.ofNullable(dao.findForUpdate(mallId, merchantId, id)).map(this::read);
    }

    @Override
    public List<ShopDailyActivity> list(String mallId, String merchantId, int offset, int limit) {
        return dao.list(mallId, merchantId, offset, limit).stream().map(this::read).toList();
    }

    @Override
    public boolean overlaps(ShopDailyActivity candidate) {
        return dao.overlaps(write(candidate)) > 0;
    }

    @Override
    public void insert(ShopDailyActivity activity) {
        if (dao.insert(write(activity)) != 1) {
            throw ShopSsoException.workspaceUnavailable();
        }
    }

    @Override
    public boolean replace(ShopDailyActivity previous, ShopDailyActivity revised) {
        return dao.replace(previous.version(), write(revised)) == 1;
    }

    @Override
    public List<ShopDailyActivity> due(Instant now, int limit) {
        return dao.due(now, limit).stream().map(this::read).toList();
    }

    private ShopDailyActivity read(ShopDailyActivityPO row) {
        try {
            return new ShopDailyActivity(row.getId(), row.getMallId(), row.getMerchantId(), row.getExternalShopId(),
                    row.getVersion(), ShopDailyActivity.Status.valueOf(row.getStatus()),
                    mapper.readValue(row.getSpecJson(), ShopDailyActivity.Spec.class), row.getGoodsName(),
                    row.getOriginalPrice(), row.getPublicationId(), row.getActivityId(), row.getReason(), row.getNextAttemptAt());
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("日常拼团配置读取失败", failure);
        }
    }

    private ShopDailyActivityPO write(ShopDailyActivity activity) {
        var row = new ShopDailyActivityPO();
        row.setId(activity.id());
        row.setMallId(activity.mallId());
        row.setMerchantId(activity.merchantId());
        row.setExternalShopId(activity.externalShopId());
        row.setVersion(activity.version());
        row.setStatus(activity.status().name());
        row.setSkuId(activity.spec().skuId());
        row.setGoodsName(activity.goodsName());
        row.setOriginalPrice(activity.originalPrice());
        row.setStartAt(activity.spec().startTime());
        row.setEndAt(activity.spec().endTime());
        row.setPublicationId(activity.publicationId());
        row.setActivityId(activity.activityId());
        row.setReason(activity.reason());
        row.setNextAttemptAt(activity.nextAttemptAt());
        try {
            row.setSpecJson(mapper.writeValueAsString(activity.spec()));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("日常拼团配置序列化失败", failure);
        }
        return row;
    }
}
