package com.fate.d20;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
import static com.fate.d20.DiceEngine.*;

public class DiceEngineTest {
    private DiceEngine sequence(int... values) {
        AtomicInteger i = new AtomicInteger();
        return new DiceEngine(() -> values[i.getAndIncrement()]);
    }

    private Settings settings(int count, int mod, Mode mode, CheckType type, Integer target) {
        return new Settings(count, mod, mode, type, target);
    }

    @Test public void normalMultipleRollsApplyModifierPerTest() {
        Batch b = sequence(3, 12, 20).roll(settings(3, 2, Mode.NORMAL, CheckType.ABILITY, 14));
        assertEquals(3, b.results.size());
        assertEquals(5, b.results.get(0).total);
        assertEquals(14, b.results.get(1).total);
        assertEquals(41, b.sum());
        assertEquals(2, b.successes());
    }

    @Test public void advantageKeepsHigherForEachIndependentPair() {
        Batch b = sequence(2, 18, 16, 7).roll(settings(2, -1, Mode.ADVANTAGE, CheckType.SAVE, 15));
        assertEquals(18, b.results.get(0).natural);
        assertEquals(16, b.results.get(1).natural);
        assertEquals(2, b.successes());
    }

    @Test public void disadvantageKeepsLowerIncludingTies() {
        Batch b = sequence(20, 1, 12, 12).roll(settings(2, 0, Mode.DISADVANTAGE, CheckType.ABILITY, null));
        assertEquals(1, b.results.get(0).natural);
        assertEquals(12, b.results.get(1).natural);
        assertEquals(Outcome.UNRESOLVED, b.results.get(0).outcome);
    }

    @Test public void attackNaturalTwentyHitsEvenBelowAc() {
        DieResult r = sequence(20).roll(settings(1, -20, Mode.NORMAL, CheckType.ATTACK, 40)).results.get(0);
        assertEquals(0, r.total);
        assertEquals(Outcome.CRITICAL_HIT, r.outcome);
    }

    @Test public void attackNaturalOneMissesEvenAboveAc() {
        DieResult r = sequence(1).roll(settings(1, 20, Mode.NORMAL, CheckType.ATTACK, 1)).results.get(0);
        assertEquals(21, r.total);
        assertEquals(Outcome.AUTO_MISS, r.outcome);
    }

    @Test public void naturalOneAndTwentyDoNotOverrideAbilityOrOrdinarySaveDc() {
        for (CheckType type : new CheckType[]{CheckType.ABILITY, CheckType.SAVE}) {
            assertEquals(Outcome.FAILURE, sequence(20).roll(settings(1, 0, Mode.NORMAL, type, 30)).results.get(0).outcome);
            assertEquals(Outcome.SUCCESS, sequence(1).roll(settings(1, 10, Mode.NORMAL, type, 10)).results.get(0).outcome);
        }
    }

    @Test public void discardedNaturalDoesNotCauseCriticalHit() {
        assertEquals(Outcome.AUTO_MISS, sequence(20, 1).roll(settings(1, 0, Mode.DISADVANTAGE, CheckType.ATTACK, 10)).results.get(0).outcome);
        assertEquals(Outcome.SUCCESS, sequence(1, 15).roll(settings(1, 0, Mode.ADVANTAGE, CheckType.ATTACK, 10)).results.get(0).outcome);
    }

    @Test public void equalityPassesAndNegativeTotalsArePreserved() {
        assertEquals(Outcome.SUCCESS, sequence(12).roll(settings(1, 3, Mode.NORMAL, CheckType.SAVE, 15)).results.get(0).outcome);
        assertEquals(-19, sequence(1).roll(settings(1, -20, Mode.NORMAL, CheckType.ABILITY, null)).sum());
    }

    @Test public void noTargetLeavesOrdinaryResultsUnresolved() {
        assertEquals(Outcome.UNRESOLVED, sequence(20).roll(Settings.defaults()).results.get(0).outcome);
        assertEquals(Outcome.CRITICAL_HIT, sequence(20).roll(settings(1, 0, Mode.NORMAL, CheckType.ATTACK, null)).results.get(0).outcome);
    }

    @Test public void countBoundariesAndRandomConsumption() {
        AtomicInteger calls = new AtomicInteger();
        Batch b = new DiceEngine(() -> { calls.incrementAndGet(); return 10; })
                .roll(settings(20, 0, Mode.ADVANTAGE, CheckType.ABILITY, null));
        assertEquals(40, calls.get());
        assertEquals(20, b.results.size());
    }

    @Test public void invalidSettingsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> settings(0, 0, Mode.NORMAL, CheckType.ABILITY, null));
        assertThrows(IllegalArgumentException.class, () -> settings(21, 0, Mode.NORMAL, CheckType.ABILITY, null));
        assertThrows(IllegalArgumentException.class, () -> settings(1, 21, Mode.NORMAL, CheckType.ABILITY, null));
        assertThrows(IllegalArgumentException.class, () -> settings(1, 0, Mode.NORMAL, CheckType.ABILITY, 0));
        assertThrows(IllegalArgumentException.class, () -> settings(1, 0, Mode.NORMAL, CheckType.ABILITY, 41));
    }

    @Test public void invalidRandomOrPersistedResultsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> sequence(0).roll(Settings.defaults()));
        assertThrows(IllegalArgumentException.class, () -> sequence(21).roll(Settings.defaults()));
        assertThrows(IllegalArgumentException.class, () -> restoreResult(10, 5, Settings.defaults()));
        assertThrows(IllegalArgumentException.class, () -> restoreResult(10, 0, settings(1, 0, Mode.ADVANTAGE, CheckType.ABILITY, null)));
    }

    @Test public void resultListIsImmutable() {
        Batch b = sequence(10).roll(Settings.defaults());
        assertThrows(UnsupportedOperationException.class, () -> b.results.clear());
    }
}
