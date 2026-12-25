package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.infrastructure.dao.MallAudienceTagDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MallAudienceTagPersistenceTest {
    private MallAudienceTagRepositoryAdapter repository;

    @BeforeEach
    void setUp() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new JdbcTemplate(source).execute("""
                CREATE TABLE ops_mall_audience_tag (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    mall_id VARCHAR(32) NOT NULL,
                    tag_id VARCHAR(64) NOT NULL,
                    tag_name VARCHAR(128) NOT NULL,
                    enabled TINYINT NOT NULL,
                    available_to_shops TINYINT NOT NULL,
                    UNIQUE(mall_id, tag_id)
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_audience_tag_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallAudienceTagDao.class);
        repository = new MallAudienceTagRepositoryAdapter(dao);
    }

    @Test
    void isolatesMallRegistrationAndUpdatesStateWithoutChangingId() {
        var gold = repository.insert("mall-a", "Gold", "金卡", true, true);
        repository.insert("mall-b", "Gold", "其他商城金卡", true, false);
        repository.insert("mall-a", "gold", "小写标签", true, false);
        assertEquals(MerchantErrorCodeEnum.CONFLICT,
                assertThrows(MerchantException.class,
                        () -> repository.insert("mall-a", "Gold", "重复", true, false)).getError());
        var disabled = repository.update("mall-a", "Gold", "新金卡", false, true);
        assertEquals(gold.id(), disabled.id());
        assertFalse(disabled.enabled());
        assertEquals("其他商城金卡", repository.find("mall-b", "Gold").orElseThrow().tagName());
        assertEquals("小写标签", repository.find("mall-a", "gold").orElseThrow().tagName());
        assertTrue(repository.find("mall-c", "Gold").isEmpty());
    }

    @Test
    void readsSelectedLabelsAcrossBatchesWithoutCrossingMallBoundaries() {
        var ids = IntStream.range(0, 101).mapToObj(index -> "tag-" + index).toList();
        ids.forEach(id -> repository.insert("mall-a", id, "会员", true, true));
        repository.insert("mall-a", "unselected", "未选标签", true, true);
        repository.insert("mall-b", "foreign", "其他商城", true, true);
        var requested = new ArrayList<>(ids);
        requested.add("foreign");

        var tags = repository.findByTagIds("mall-a", requested);

        assertEquals(Set.copyOf(ids), Set.copyOf(tags.stream().map(MallAudienceTag::tagId).toList()));
        assertEquals(ids.size(), tags.size());
        assertTrue(repository.findByTagIds("mall-a", List.of()).isEmpty());
    }

    @Test
    void returnsStablePagesWithCurrentScopeAndLiteralSearch() {
        var gold = repository.insert("mall-a", "gold", "金卡_会员", true, true);
        repository.insert("mall-b", "gold", "外部_会员", true, true);
        var vip = repository.insert("mall-a", "vip", "贵宾会员", true, false);
        var silver = repository.insert("mall-a", "silver", "银卡会员", false, true);

        assertEquals(List.of(gold), repository.page("mall-a", null, 0, 20, Scope.SHOP));
        assertEquals(List.of(gold, vip), repository.page("mall-a", "会员", 0, 20, Scope.MALL));
        assertEquals(List.of(gold), repository.page("mall-a", "_", 0, 20, Scope.ALL));
        assertEquals(List.of(vip, silver), repository.page("mall-a", null, gold.id(), 20, Scope.ALL));
        assertEquals(List.of("vip"), repository.page("mall-a", "vip", 0, 20, Scope.ALL)
                .stream().map(MallAudienceTag::tagId).toList());
    }
}
