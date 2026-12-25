package groupbuy.ops.domain.mall.catalog.service;

import groupbuy.ops.domain.mall.catalog.adapter.repository.MallAudienceTagRepository;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope.ALL;
import static groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope.SHOP;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MallAudienceTagServiceTest {
    private final MallAudienceTagRepository repository = mock(MallAudienceTagRepository.class);
    private final MallAudienceTagService tags = new MallAudienceTagService(repository);

    @Test
    void pagesWithinMallUsingStableCursor() {
        var gold = new MallAudienceTag(8L, "gold", "金卡会员", true, true);
        var silver = new MallAudienceTag(12L, "silver", "银卡会员", true, false);
        when(repository.page("mall-a", "会员", 3, 2, ALL)).thenReturn(List.of(gold, silver));

        var page = tags.list("mall-a", "会员", "3", 1, ALL);

        assertEquals(List.of(gold), page.items());
        assertEquals("8", page.nextCursor());
    }

    @Test
    void handlesEmptyResultsAndInvalidPageWithoutQueryingOtherMalls() {
        assertTrue(tags.list("mall-a", null, null, 20, SHOP).items().isEmpty());
        assertThrows(MerchantException.class, () -> tags.list("mall-a", null, "-1", 20, ALL));
        assertThrows(MerchantException.class, () -> tags.list("mall-a", null, null, 101, ALL));
        verify(repository).page("mall-a", null, 0, 21, SHOP);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void draftMustBelongToMallAndPublishingRequiresEnabledShopTag() {
        var tag = new MallAudienceTag(8L, "gold", "金卡会员", true, false);
        when(repository.findByTagIds("mall-a", List.of("gold"))).thenReturn(List.of(tag));

        assertDoesNotThrow(() -> tags.validate("mall-a", List.of("gold"), true, false));
        assertDoesNotThrow(() -> tags.validate("mall-a", List.of("gold"), false, true));
        assertThrows(MerchantException.class, () -> tags.validate("mall-a", List.of("gold"), true, true));
        assertThrows(MerchantException.class, () -> tags.validate("mall-b", List.of("gold"), false, false));
        assertDoesNotThrow(() -> tags.validate("mall-a", List.of(), true, true));
    }

    @Test
    void rejectsARestrictedTagEvenWhenAnotherTagIsAvailable() {
        var selectedIds = List.of("gold", "silver");
        var gold = new MallAudienceTag(8L, "gold", "金卡会员", true, true);
        var silver = new MallAudienceTag(12L, "silver", "银卡会员", true, false);
        when(repository.findByTagIds("mall-a", selectedIds)).thenReturn(List.of(silver, gold));

        assertDoesNotThrow(() -> tags.validate("mall-a", List.of("gold", "silver", "gold"), false, true));
        assertThrows(MerchantException.class, () -> tags.validate("mall-a", selectedIds, true, true));
        verify(repository, times(2)).findByTagIds("mall-a", selectedIds);
    }

    @Test
    void rejectsMalformedTagIdAndKeepsMixedCaseId() {
        var gold = new MallAudienceTag(8L, "Gold", "金卡", true, false);
        when(repository.insert("mall-a", "Gold", "金卡", true, false)).thenReturn(gold);

        assertEquals(gold, tags.create("mall-a", "Gold", " 金卡 ", true, false));
        assertThrows(MerchantException.class, () -> tags.create("mall-a", "Gold ", "金卡", true, false));
        verify(repository).insert("mall-a", "Gold", "金卡", true, false);
        verifyNoMoreInteractions(repository);
    }
}
