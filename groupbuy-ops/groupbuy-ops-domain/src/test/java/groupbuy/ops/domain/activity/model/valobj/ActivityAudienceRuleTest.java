package groupbuy.ops.domain.activity.model.valobj;

import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 校验日常和大促共用的人群配置语义。 */
class ActivityAudienceRuleTest {
    @Test
    void normalizesOrderAndDuplicatesAndDefaultsToAny() {
        var rule = ActivityAudienceRule.of(null, List.of("silver", "gold", "silver"), null);
        assertEquals(List.of("gold", "silver"), rule.tagIds());
        assertEquals("ANY", rule.matchMode());
        assertEquals("ALL", ActivityAudienceRule.of(null, List.of("silver", "gold"), "ALL").matchMode());
    }

    @Test
    void readsLegacySingleTagButExplicitEmptyListClearsIt() {
        var legacy = ActivityAudienceRule.of("old", null, null);
        assertEquals("old", legacy.singleTagId());
        assertEquals(List.of("old"), legacy.tagIds());
        assertEquals("ANY", legacy.matchMode());

        var empty = ActivityAudienceRule.of("old", List.of(), "ALL");
        assertEquals(List.of(), empty.tagIds());
        assertEquals("ANY", empty.matchMode());
        assertNull(empty.singleTagId());
    }

    @Test
    void rejectsInvalidValuesBeforeSaving() {
        assertThrows(MerchantException.class, () -> ActivityAudienceRule.of(null, List.of(), "NONE"));
        assertThrows(MerchantException.class, () -> ActivityAudienceRule.of(null, List.of("不合法"), "ANY"));
        assertThrows(MerchantException.class, () -> ActivityAudienceRule.of(null, Arrays.asList("tag", null), "ANY"));
    }

    @Test
    void retainsEveryTagInALargeRule() {
        var ids = IntStream.rangeClosed(1, 60).mapToObj(index -> "tag-" + index).sorted().toList();

        var rule = ActivityAudienceRule.of("legacy", ids, "ALL");

        assertEquals(ids, rule.tagIds());
        assertEquals("ALL", rule.matchMode());
    }
}
