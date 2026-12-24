package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.IntStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证雪花编号的时间、节点和序列边界。 */
public class SnowflakeTeamIdGeneratorUnitTest {

    private static final Instant EPOCH = Instant.parse("2024-01-01T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-24T00:00:00Z");

    @Test
    public void encodesTimeWorkerAndSequenceInDecimal() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var firstWorker = new SnowflakeTeamIdGenerator(37, clock);
        var secondWorker = new SnowflakeTeamIdGenerator(38, clock);

        long id = numeric(firstWorker.nextTeamId());
        assertEquals(NOW.toEpochMilli() - EPOCH.toEpochMilli(), id >>> 22);
        assertEquals(37, (id >>> 12) & 1023);
        assertEquals(0, id & 4095);
        assertEquals(id + 1, numeric(firstWorker.nextTeamId()));
        assertNotEquals(id, numeric(secondWorker.nextTeamId()));
    }

    @Test
    public void concurrentCallsAtTheSameMillisecondGetDifferentIds() {
        var generator = new SnowflakeTeamIdGenerator(0, Clock.fixed(NOW, ZoneOffset.UTC));

        long count = IntStream.range(0, 512).parallel()
                .mapToObj(ignored -> generator.nextTeamId())
                .distinct().count();

        assertEquals(512, count);
    }

    @Test
    public void sequenceExhaustionCanBeRetriedInTheNextMillisecond() {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenReturn(NOW.toEpochMilli());
        var generator = new SnowflakeTeamIdGenerator(0, clock);

        for (int sequence = 0; sequence < 4096; sequence++) {
            assertEquals(sequence, numeric(generator.nextTeamId()) & 4095);
        }
        assertEquals("E0031", assertThrows(AppException.class, generator::nextTeamId).getCode());

        when(clock.millis()).thenReturn(NOW.toEpochMilli() + 1);
        assertEquals(0, numeric(generator.nextTeamId()) & 4095);
    }

    @Test
    public void clockRollbackDoesNotReuseAnIssuedNumber() {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenReturn(NOW.toEpochMilli(), NOW.toEpochMilli() - 1, NOW.toEpochMilli());
        var generator = new SnowflakeTeamIdGenerator(1023, clock);

        long first = numeric(generator.nextTeamId());
        assertEquals("E0031", assertThrows(AppException.class, generator::nextTeamId).getCode());
        assertEquals(first + 1, numeric(generator.nextTeamId()));
    }

    @Test
    public void rejectsAnInvalidWorkerNumber() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeTeamIdGenerator(-1, clock));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeTeamIdGenerator(1024, clock));
    }

    private static long numeric(String teamId) {
        assertTrue(teamId.matches("TEAM[0-9]{1,19}"));
        return Long.parseLong(teamId.substring(4));
    }
}
