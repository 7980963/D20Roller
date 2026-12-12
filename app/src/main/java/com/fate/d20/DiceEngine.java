package com.fate.d20;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Pure Java D20 rules; animation and persistence never influence the random source. */
public final class DiceEngine {
    public enum Mode {
        NORMAL("普通"), ADVANTAGE("优势"), DISADVANTAGE("劣势");
        public final String label;
        Mode(String label) { this.label = label; }
    }

    public enum CheckType {
        ABILITY("能力检定"), SAVE("普通豁免"), ATTACK("攻击检定");
        public final String label;
        CheckType(String label) { this.label = label; }
    }

    public enum Outcome {
        UNRESOLVED("未设目标"), SUCCESS("成功"), FAILURE("未通过"),
        CRITICAL_HIT("重击"), AUTO_MISS("自动未命中");
        public final String label;
        Outcome(String label) { this.label = label; }
        public boolean isSuccess() { return this == SUCCESS || this == CRITICAL_HIT; }
    }

    public static final class Settings {
        public final int count;
        public final int modifier;
        public final Mode mode;
        public final CheckType type;
        public final Integer target;

        public Settings(int count, int modifier, Mode mode, CheckType type, Integer target) {
            if (count < 1 || count > 20) throw new IllegalArgumentException("骰子数量须在 1–20 之间");
            if (modifier < -20 || modifier > 20) throw new IllegalArgumentException("修正值须在 -20–20 之间");
            if (target != null && (target < 1 || target > 40)) throw new IllegalArgumentException("目标须在 1–40 之间");
            this.count = count;
            this.modifier = modifier;
            this.mode = Objects.requireNonNull(mode);
            this.type = Objects.requireNonNull(type);
            this.target = target;
        }

        public String formula() {
            String dice = mode == Mode.NORMAL ? "1d20" : "2d20" + (mode == Mode.ADVANTAGE ? " 取高" : " 取低");
            return dice + (modifier == 0 ? "" : (modifier > 0 ? " + " : " − ") + Math.abs(modifier));
        }

        public static Settings defaults() { return new Settings(1, 0, Mode.NORMAL, CheckType.ABILITY, null); }
    }

    public static final class DieResult {
        public final int first;
        /** Zero means that no second die was rolled. */
        public final int second;
        public final int natural;
        public final int total;
        public final Outcome outcome;

        private DieResult(int first, int second, Settings settings) {
            this.first = first;
            this.second = second;
            natural = settings.mode == Mode.NORMAL ? first :
                    settings.mode == Mode.ADVANTAGE ? Math.max(first, second) : Math.min(first, second);
            total = natural + settings.modifier;
            if (settings.type == CheckType.ATTACK && natural == 20) outcome = Outcome.CRITICAL_HIT;
            else if (settings.type == CheckType.ATTACK && natural == 1) outcome = Outcome.AUTO_MISS;
            else if (settings.target == null) outcome = Outcome.UNRESOLVED;
            else outcome = total >= settings.target ? Outcome.SUCCESS : Outcome.FAILURE;
        }

        public String breakdown(Settings settings) {
            String raw = second == 0 ? String.valueOf(first) : "[" + first + ", " + second + "] → " + natural;
            return raw + (settings.modifier >= 0 ? " + " : " − ") + Math.abs(settings.modifier) + " = " + total;
        }
    }

    public static final class Batch {
        public final long timestamp;
        public final Settings settings;
        public final List<DieResult> results;

        public Batch(long timestamp, Settings settings, List<DieResult> results) {
            if (results.size() != settings.count) throw new IllegalArgumentException("结果数量不匹配");
            this.timestamp = timestamp;
            this.settings = settings;
            this.results = Collections.unmodifiableList(new ArrayList<>(results));
        }

        public int sum() { return results.stream().mapToInt(r -> r.total).sum(); }
        public long successes() { return results.stream().filter(r -> r.outcome.isSuccess()).count(); }
        public long naturalCount(int face) { return results.stream().filter(r -> r.natural == face).count(); }
    }

    @FunctionalInterface
    public interface D20Source { int roll(); }

    private final D20Source source;

    public DiceEngine() {
        SecureRandom random = new SecureRandom();
        source = () -> random.nextInt(20) + 1;
    }

    public DiceEngine(D20Source source) { this.source = Objects.requireNonNull(source); }

    public Batch roll(Settings settings) {
        List<DieResult> dice = new ArrayList<>();
        for (int i = 0; i < settings.count; i++) {
            int first = checkedRoll();
            int second = settings.mode == Mode.NORMAL ? 0 : checkedRoll();
            dice.add(restoreResult(first, second, settings));
        }
        return new Batch(System.currentTimeMillis(), settings, dice);
    }

    public static DieResult restoreResult(int first, int second, Settings settings) {
        if (first < 1 || first > 20 || (settings.mode == Mode.NORMAL ? second != 0 : second < 1 || second > 20)) {
            throw new IllegalArgumentException("无效的 D20 点数");
        }
        return new DieResult(first, second, settings);
    }

    private int checkedRoll() {
        int value = source.roll();
        if (value < 1 || value > 20) throw new IllegalArgumentException("随机源必须返回 1–20");
        return value;
    }
}
