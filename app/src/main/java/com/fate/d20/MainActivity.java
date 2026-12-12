package com.fate.d20;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import static com.fate.d20.DiceEngine.*;

/** Native Android Views. All game rules live in DiceEngine, independently of this UI. */
public final class MainActivity extends Activity {
    private static final int BG = 0xff101317, PANEL = 0xff1b1f24, LINE = 0xff30353b;
    private static final int TEXT = 0xfff1ede7, MUTED = 0xffa0a6ad, COPPER = 0xffeead75;
    private static final int GREEN = 0xffa9c5aa, RED = 0xffe89588;
    private final DiceEngine engine = new DiceEngine();
    private final List<Batch> history = new ArrayList<>();
    private RollStore store;
    private Settings settings;
    private Batch latest;
    private LinearLayout root, content, nav, actionArea, controls;
    private ScrollView scroll;
    private DiceView diceView;
    private TextView rollButton, heroTitle, heroSubtitle;
    private int page;
    private boolean rolling, destroyed;
    private ValueAnimator animator;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("MM/dd  HH:mm:ss", Locale.CHINA);

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new RollStore(this);
        settings = store.loadSettings();
        history.addAll(store.loadHistory());
        latest = history.isEmpty() ? null : history.get(0);
        if (savedInstanceState != null) page = savedInstanceState.getInt("page", 0);
        buildShell();
        renderPage();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (animator != null) animator.cancel();
        super.onDestroy();
    }

    private void buildShell() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(BG);
        root = column();
        FrameLayout.LayoutParams rootParams = new FrameLayout.LayoutParams(
                getResources().getConfiguration().screenWidthDp > 640 ? dp(640) : -1, -1, Gravity.CENTER_HORIZONTAL);
        outer.addView(root, rootParams);
        outer.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(outer);
        // PhoneWindow can dereference a null DecorView before setContentView installs it.
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getDecorView().getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        }

        LinearLayout header = row();
        header.setPadding(dp(22), dp(8), dp(16), dp(8));
        LinearLayout wordmark = column();
        wordmark.addView(text("命运骰盘", 23, TEXT, true));
        TextView subtitle = text("D20  /  YOUR NEXT ADVENTURE", 9, COPPER, true);
        subtitle.setLetterSpacing(.15f);
        wordmark.addView(subtitle, lp(-1, -2, 0, 4));
        header.addView(wordmark, new LinearLayout.LayoutParams(0, -2, 1));
        TextView help = button("?", PANEL, MUTED, () -> openPage(2));
        help.setTextSize(19);
        help.setContentDescription("查看 D20 规则");
        header.addView(help, lp(48, 48, 0, 0));
        root.addView(header, lp(-1, -2, 0, 0));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content = column();
        content.setPadding(dp(22), dp(8), dp(22), dp(20));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        actionArea = column();
        actionArea.setPadding(dp(22), dp(10), dp(22), dp(10));
        root.addView(actionArea, lp(-1, -2, 0, 0));
        root.addView(divider(), lp(-1, 1, 0, 0));
        nav = row();
        nav.setPadding(dp(18), dp(4), dp(18), dp(4));
        root.addView(nav, lp(-1, -2, 0, 0));
    }

    private void openPage(int next) {
        if (rolling) return;
        page = next;
        renderPage();
    }

    private void renderPage() {
        content.removeAllViews();
        actionArea.removeAllViews();
        nav.removeAllViews();
        String[] tabs = {"◇  骰盘", "≡  记录", "◎  规则"};
        for (int i = 0; i < tabs.length; i++) {
            final int target = i;
            TextView tab = button(tabs[i], page == i ? 0xff2c2824 : BG, page == i ? COPPER : MUTED, () -> openPage(target));
            tab.setTextSize(13);
            tab.setSelected(page == i);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1);
            params.setMargins(dp(3), 0, dp(3), 0);
            nav.addView(tab, params);
        }
        actionArea.setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        if (page == 0) renderRoller();
        else if (page == 1) renderHistory();
        else renderRules();
        scroll.scrollTo(0, 0);
    }

    private void renderRoller() {
        LinearLayout intro = row();
        TextView eyebrow = text("每一次冒险，都从掷骰开始", 12, MUTED, false);
        intro.addView(eyebrow, new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = text("●  D&D 5E", 10, COPPER, true);
        badge.setPadding(dp(10), dp(6), dp(10), dp(6));
        badge.setBackground(shape(0xff2b2723, 30, 0));
        intro.addView(badge);
        content.addView(intro, lp(-1, -2, 0, 4));

        LinearLayout hero = column();
        hero.setGravity(Gravity.CENTER);
        diceView = new DiceView(this);
        diceView.show(latest == null ? "20" : String.valueOf(latest.results.get(0).natural), 0, false);
        hero.addView(diceView, lp(-1, 202, 0, 0));
        heroTitle = text(latest == null ? "让命运落定" : String.valueOf(latest.sum()), latest == null ? 27 : 38, TEXT, true);
        heroTitle.setGravity(Gravity.CENTER);
        hero.addView(heroTitle, lp(-1, -2, 0, -2));
        String heroText = latest == null ? "选好骰子，开启你的下一回合。" :
                (latest.settings.count == 1 ? "本次检定结果" : latest.settings.count + " 次检定合计 · 仅供统计") + "  /  " + latest.settings.mode.label;
        heroSubtitle = text(heroText, 12, MUTED, false);
        heroSubtitle.setGravity(Gravity.CENTER);
        hero.addView(heroSubtitle, lp(-1, -2, 0, 5));
        content.addView(hero, lp(-1, -2, 0, 0));

        if (latest != null) addLatestResults();
        controls = column();
        content.addView(controls, lp(-1, -2, 0, 22));
        addCountControl();
        addModeControl();
        addCheckControls();
        TextView independent = text("每颗骰子是一次独立检定；修正值逐次相加，目标逐次判定。", 11, MUTED, false);
        independent.setLineSpacing(dp(3), 1);
        controls.addView(independent, lp(-1, -2, 0, 12));

        rollButton = button("掷骰    " + settings.count + " × D20    ↗", COPPER, 0xff251d17, this::roll);
        rollButton.setTextSize(17);
        rollButton.setContentDescription("掷骰，" + settings.count + " 次" + settings.mode.label + settings.type.label);
        actionArea.addView(rollButton, lp(-1, 56, 0, 0));
        TextView formula = text(settings.count + " 次独立检定  ·  每次 " + settings.formula(), 11, MUTED, false);
        formula.setGravity(Gravity.CENTER);
        actionArea.addView(formula, lp(-1, -2, 0, 7));
    }

    private void addCountControl() {
        LinearLayout card = card();
        LinearLayout top = row();
        LinearLayout labels = column();
        labels.addView(text("骰子数量", 15, TEXT, true));
        labels.addView(text("D20 · 可选 1–20 颗", 11, MUTED, false), lp(-1, -2, 0, 5));
        top.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(stepper(settings.count, 1, 20, "骰子数量", value -> update(value, settings.modifier, settings.mode, settings.type, settings.target)), lp(-2, 48, 8, 0));
        card.addView(top);
        LinearLayout presets = row();
        int[] values = {1, 2, 4, 6, 10, 20};
        for (int value : values) {
            TextView chip = button(String.valueOf(value), settings.count == value ? 0xff3c3027 : PANEL,
                    settings.count == value ? COPPER : MUTED, () -> update(value, settings.modifier, settings.mode, settings.type, settings.target));
            chip.setContentDescription(value + " 颗骰子");
            chip.setSelected(settings.count == value);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            p.setMargins(dp(2), 0, dp(2), 0);
            presets.addView(chip, p);
        }
        card.addView(presets, lp(-1, -2, 0, 10));
        controls.addView(card, lp(-1, -2, 0, 0));
    }

    private void addModeControl() {
        LinearLayout title = row();
        title.addView(text("掷骰方式", 14, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        title.addView(text(settings.mode == Mode.NORMAL ? "掷 1 颗，保留点数" : "掷 2 颗，" + (settings.mode == Mode.ADVANTAGE ? "保留较高值" : "保留较低值"), 11, MUTED, false));
        controls.addView(title, lp(-1, -2, 0, 18));
        LinearLayout modes = row();
        modes.setPadding(dp(4), dp(4), dp(4), dp(4));
        modes.setBackground(shape(PANEL, 14, LINE));
        for (Mode mode : Mode.values()) {
            String icon = mode == Mode.NORMAL ? "—" : mode == Mode.ADVANTAGE ? "↑" : "↓";
            TextView chip = button(icon + "  " + mode.label, settings.mode == mode ? 0xff3c3027 : PANEL,
                    settings.mode == mode ? COPPER : MUTED, () -> update(settings.count, settings.modifier, mode, settings.type, settings.target));
            chip.setSelected(settings.mode == mode);
            modes.addView(chip, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        controls.addView(modes, lp(-1, -2, 0, 9));
    }

    private void addCheckControls() {
        controls.addView(text("检定设置", 14, TEXT, true), lp(-1, -2, 0, 18));
        LinearLayout types = row();
        for (CheckType type : CheckType.values()) {
            TextView chip = button(type == CheckType.SAVE ? "豁免" : type == CheckType.ATTACK ? "攻击" : "能力",
                    settings.type == type ? 0xff303b36 : PANEL, settings.type == type ? GREEN : MUTED,
                    () -> update(settings.count, settings.modifier, settings.mode, type, settings.target));
            chip.setSelected(settings.type == type);
            chip.setContentDescription(type.label);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            p.setMargins(0, 0, dp(6), 0);
            types.addView(chip, p);
        }
        controls.addView(types, lp(-1, -2, 0, 9));

        LinearLayout card = card();
        LinearLayout modifier = row();
        LinearLayout modLabels = column();
        modLabels.addView(text("修正值", 14, TEXT, true));
        modLabels.addView(text("属性、熟练等加值之和", 11, MUTED, false), lp(-1, -2, 0, 4));
        modifier.addView(modLabels, new LinearLayout.LayoutParams(0, -2, 1));
        modifier.addView(stepper(settings.modifier, -20, 20, "修正值", value -> update(settings.count, value, settings.mode, settings.type, settings.target)));
        card.addView(modifier);
        card.addView(divider(), lp(-1, 1, 0, 14));
        Switch enable = new Switch(this);
        enable.setText(settings.type == CheckType.ATTACK ? "对照护甲等级 AC" : "对照难度等级 DC");
        enable.setTextColor(TEXT);
        enable.setTextSize(14);
        enable.setMinHeight(dp(48));
        enable.setChecked(settings.target != null);
        enable.setOnCheckedChangeListener((view, checked) -> update(settings.count, settings.modifier, settings.mode, settings.type, checked ? 15 : null));
        card.addView(enable, lp(-1, -2, 0, 7));
        if (settings.target != null) {
            LinearLayout dc = row();
            dc.addView(text("等于目标也算成功", 11, MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
            dc.addView(stepper(settings.target, 1, 40, settings.type == CheckType.ATTACK ? "护甲等级 AC" : "难度等级 DC",
                    value -> update(settings.count, settings.modifier, settings.mode, settings.type, value)));
            card.addView(dc, lp(-1, -2, 0, 4));
        }
        controls.addView(card, lp(-1, -2, 0, 10));
    }

    private void addLatestResults() {
        LinearLayout summary = row();
        TextView label = text("本次结果", 12, TEXT, true);
        summary.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView detail = button("展开明细  ↗", BG, COPPER, () -> showBatch(latest));
        detail.setTextSize(11);
        summary.addView(detail, lp(100, 48, 0, 0));
        content.addView(summary, lp(-1, -2, 0, 6));
        LinearLayout card = card();
        int visible = Math.min(latest.results.size(), 4);
        for (int i = 0; i < visible; i++) {
            addResultRow(card, latest, i);
            if (i < visible - 1) card.addView(divider(), lp(-1, 1, 0, 7));
        }
        if (latest.results.size() > visible) card.addView(text("另有 " + (latest.results.size() - visible) + " 次检定 · 点击展开明细", 11, MUTED, false), lp(-1, -2, 0, 12));
        if (latest.settings.target != null) card.addView(text("达标 " + latest.successes() + " / " + latest.settings.count +
                "  ·  " + targetLabel(latest.settings) + " " + latest.settings.target, 12, GREEN, true), lp(-1, -2, 0, 12));
        content.addView(card);
    }

    private void addResultRow(LinearLayout parent, Batch batch, int index) {
        DieResult result = batch.results.get(index);
        LinearLayout line = row();
        TextView id = text(String.format(Locale.ROOT, "%02d", index + 1), 11, MUTED, false);
        line.addView(id, lp(28, -2, 0, 0));
        LinearLayout numbers = column();
        TextView value = text(result.breakdown(batch.settings), 15, TEXT, true);
        value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        numbers.addView(value);
        String note = result.natural == 20 ? "天生 20" : result.natural == 1 ? "天生 1" : batch.settings.mode.label;
        if (result.second != 0) note += batch.settings.mode == Mode.ADVANTAGE ? " · 保留较高骰" : " · 保留较低骰";
        numbers.addView(text(note, 10, result.natural == 20 ? COPPER : MUTED, false), lp(-1, -2, 0, 4));
        line.addView(numbers, new LinearLayout.LayoutParams(0, -2, 1));
        TextView outcome = text(outcomeLabel(result, batch.settings), 11, outcomeColor(result.outcome), true);
        outcome.setGravity(Gravity.END);
        outcome.setPadding(dp(8), 0, 0, 0);
        line.addView(outcome, lp(-2, -2, 0, 0));
        parent.addView(line, lp(-1, -2, 0, index == 0 ? 0 : 8));
    }

    private void roll() {
        if (rolling) return;
        rolling = true;
        latest = engine.roll(settings);
        history.add(0, latest);
        if (history.size() > RollStore.HISTORY_LIMIT) history.remove(history.size() - 1);
        store.saveHistory(history);
        haptic(rollButton, HapticFeedbackConstants.KEYBOARD_TAP);
        setEnabledRecursively(controls, false);
        setEnabledRecursively(nav, false);
        rollButton.setEnabled(false);
        rollButton.setText("命运转动中…");
        heroTitle.setText("骰子已离手");
        heroTitle.setTextSize(27);
        heroSubtitle.setText("你的下一回合，即将揭晓。");
        scroll.smoothScrollTo(0, 0);
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(ValueAnimator.areAnimatorsEnabled() ? 720 : 0);
        animator.addUpdateListener(a -> {
            float progress = (float) a.getAnimatedValue();
            diceView.show(String.valueOf(1 + ((int) (progress * 83) % 20)), progress, true);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (destroyed) return;
                rolling = false;
                renderPage();
                haptic(rollButton, Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
                heroTitle.announceForAccessibility(latest.settings.count == 1 ? "检定结果 " + latest.sum() + "，" + outcomeLabel(latest.results.get(0), latest.settings)
                        : latest.settings.count + " 次检定完成，合计 " + latest.sum());
            }
        });
        animator.start();
    }

    private void update(int count, int modifier, Mode mode, CheckType type, Integer target) {
        if (rolling) return;
        int position = scroll.getScrollY();
        settings = new Settings(count, modifier, mode, type, target);
        store.saveSettings(settings);
        renderPage();
        scroll.post(() -> scroll.scrollTo(0, position));
    }

    private void renderHistory() {
        content.addView(text("冒险的足迹", 28, TEXT, true), lp(-1, -2, 0, 12));
        content.addView(text("最近 50 次掷骰，仅保存在这台设备。", 12, MUTED, false), lp(-1, -2, 0, 7));
        if (history.isEmpty()) {
            DiceView empty = new DiceView(this);
            content.addView(empty, lp(-1, 240, 0, 30));
            TextView hint = text("故事，还没有开始", 21, TEXT, true);
            hint.setGravity(Gravity.CENTER);
            content.addView(hint);
            TextView body = text("回到骰盘，掷出你的第一颗 D20。", 13, MUTED, false);
            body.setGravity(Gravity.CENTER);
            content.addView(body, lp(-1, -2, 0, 10));
            content.addView(button("开始掷骰  ↗", COPPER, BG, () -> openPage(0)), lp(-1, 52, 0, 28));
            return;
        }
        LinearLayout stats = row();
        long twenties = 0;
        int tests = 0;
        for (Batch b : history) { twenties += b.naturalCount(20); tests += b.settings.count; }
        addStat(stats, String.valueOf(history.size()), "掷骰批次");
        addStat(stats, String.valueOf(tests), "独立检定");
        addStat(stats, String.valueOf(twenties), "天生 20");
        content.addView(stats, lp(-1, -2, 0, 24));
        TextView clear = button("清空记录", BG, MUTED, this::confirmClear);
        clear.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        clear.setTextSize(12);
        content.addView(clear, lp(-1, 48, 0, 8));
        for (Batch batch : history) {
            LinearLayout entry = card();
            entry.setFocusable(true);
            entry.setClickable(true);
            entry.setBackground(ripple(PANEL, 16));
            LinearLayout firstLine = row();
            firstLine.addView(text(timeFormat.format(new Date(batch.timestamp)), 11, MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
            firstLine.addView(text(batch.settings.type.label + "  ↗", 11, COPPER, false));
            entry.addView(firstLine);
            LinearLayout mainLine = row();
            LinearLayout details = column();
            details.addView(text(batch.settings.count + " × D20  ·  " + batch.settings.mode.label, 16, TEXT, true));
            details.addView(text("每次 " + batch.settings.formula() + (batch.settings.target == null ? "" : "  ·  " + targetLabel(batch.settings) + " " + batch.settings.target), 11, MUTED, false), lp(-1, -2, 0, 5));
            mainLine.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
            mainLine.addView(text(String.valueOf(batch.sum()), 28, COPPER, true));
            entry.addView(mainLine, lp(-1, -2, 0, 12));
            entry.setContentDescription(timeFormat.format(new Date(batch.timestamp)) + "，" + batch.settings.count + " 次" + batch.settings.mode.label + "检定，合计 " + batch.sum() + "，查看明细");
            entry.setOnClickListener(v -> showBatch(batch));
            content.addView(entry, lp(-1, -2, 0, 10));
        }
    }

    private void addStat(LinearLayout row, String value, String caption) {
        LinearLayout block = column();
        block.setPadding(dp(12), dp(16), dp(8), dp(16));
        block.setBackground(shape(PANEL, 12, LINE));
        block.addView(text(value, 24, COPPER, true));
        block.addView(text(caption, 11, MUTED, false), lp(-1, -2, 0, 6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(0, 0, dp(6), 0);
        row.addView(block, p);
    }

    private void renderRules() {
        content.addView(text("把规则，带上桌", 28, TEXT, true), lp(-1, -2, 0, 12));
        content.addView(text("D&D 第五版 · D20 核心检定", 12, COPPER, false), lp(-1, -2, 0, 7));
        rule("01", "D20 + 修正值 ≥ 目标", "能力检定和普通豁免对照难度等级 DC；攻击检定对照护甲等级 AC。达到目标即成功。未设置目标时，只显示点数与加值。");
        rule("02", "优势取高，劣势取低", "每次掷两颗 D20，优势保留较高点数，劣势保留较低点数。多个优势或劣势不叠加；两者同时存在时，请选择「普通」。");
        rule("03", "天生 20 / 天生 1", "天生点数指保留的骰面，尚未加入修正值。攻击的天生 20 为重击，天生 1 自动未命中；能力检定和普通豁免仍对照目标，不自动成功或失败。");
        rule("04", "多颗骰子，分别判定", "数量为 N 就执行 N 次独立检定。优势或劣势实际投掷 2N 颗骰子，每组保留一颗，再各自加上修正值。合计仅供统计，不用于集体判断成功。");
        rule("05", "留给地下城主的裁定", "本工具处理通用检定，不计算重击伤害；死亡豁免、职业特性、重掷和额外伤害骰请单独处理。角色特定规则以地下城主裁定为准。");
        LinearLayout preferences = card();
        Switch haptics = new Switch(this);
        haptics.setText("掷骰触感反馈");
        haptics.setTextSize(14);
        haptics.setTextColor(TEXT);
        haptics.setMinHeight(dp(48));
        haptics.setChecked(store.haptics());
        haptics.setOnCheckedChangeListener((button, checked) -> store.setHaptics(checked));
        preferences.addView(haptics, lp(-1, -2, 0, 0));
        content.addView(preferences, lp(-1, -2, 0, 20));
        content.addView(button("阅读 D&D 官方基础规则  ↗", PANEL, COPPER, () -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.dndbeyond.com/sources/dnd/br-2024/playing-the-game"));
            try { startActivity(intent); }
            catch (android.content.ActivityNotFoundException ex) { Toast.makeText(this, "未找到浏览器", Toast.LENGTH_SHORT).show(); }
        }), lp(-1, 52, 0, 16));
        TextView footer = text("命运骰盘 " + BuildConfig.VERSION_NAME + "  ·  离线可用，无需权限\n独立制作的跑团工具，与 Wizards of the Coast 无关联。", 10, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(6), 1);
        content.addView(footer, lp(-1, -2, 0, 20));
    }

    private void rule(String number, String title, String body) {
        LinearLayout block = card();
        TextView heading = text(number + "   " + title, 15, COPPER, true);
        block.addView(heading);
        TextView description = text(body, 13, MUTED, false);
        description.setLineSpacing(dp(5), 1);
        block.addView(description, lp(-1, -2, 0, 10));
        content.addView(block, lp(-1, -2, 0, 14));
    }

    private void showBatch(Batch batch) {
        if (batch == null || rolling) return;
        ScrollView detailScroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(8), dp(20), dp(20));
        body.addView(text(batch.settings.type.label + " · " + batch.settings.mode.label + " · 每次 " + batch.settings.formula(), 13, COPPER, false));
        body.addView(text(timeFormat.format(new Date(batch.timestamp)) + (batch.settings.target == null ? " · 未设目标" : " · " + targetLabel(batch.settings) + " " + batch.settings.target), 11, MUTED, false), lp(-1, -2, 0, 8));
        for (int i = 0; i < batch.results.size(); i++) {
            body.addView(divider(), lp(-1, 1, 0, 12));
            addResultRow(body, batch, i);
        }
        body.addView(text("合计 " + batch.sum() + "（仅统计） · 天生 20：" + batch.naturalCount(20), 12, COPPER, true), lp(-1, -2, 0, 18));
        detailScroll.addView(body);
        new AlertDialog.Builder(this).setTitle(batch.settings.count + " 次检定明细").setView(detailScroll)
                .setPositiveButton("再次掷骰", (dialog, which) -> {
                    settings = batch.settings;
                    store.saveSettings(settings);
                    page = 0;
                    renderPage();
                    roll();
                }).setNeutralButton("复制", (dialog, which) -> {
                    ClipboardManager clipboard = getSystemService(ClipboardManager.class);
                    if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("D20 检定", batchText(batch)));
                    Toast.makeText(this, "已复制检定明细", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("关闭", null).show();
    }

    private String batchText(Batch batch) {
        StringBuilder text = new StringBuilder("命运骰盘 · ").append(batch.settings.type.label).append(" · ").append(batch.settings.mode.label)
                .append("\n").append(batch.settings.count).append(" 次独立检定，每次 ").append(batch.settings.formula());
        if (batch.settings.target != null) text.append(" · ").append(targetLabel(batch.settings)).append(' ').append(batch.settings.target);
        for (int i = 0; i < batch.results.size(); i++) text.append("\n#").append(i + 1).append("  ").append(batch.results.get(i).breakdown(batch.settings))
                .append("  ").append(outcomeLabel(batch.results.get(i), batch.settings));
        return text.append("\n合计 ").append(batch.sum()).append("（仅统计）").toString();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this).setTitle("清空掷骰记录？").setMessage("将删除本机保存的 " + history.size() + " 次记录，检定设置会保留。")
                .setNegativeButton("保留", null).setPositiveButton("清空", (dialog, which) -> {
                    history.clear();
                    latest = null;
                    store.saveHistory(history);
                    renderPage();
                }).show();
    }

    private LinearLayout stepper(int value, int min, int max, String label, IntConsumer change) {
        LinearLayout group = row();
        group.setBackground(shape(BG, 12, LINE));
        TextView minus = button("−", BG, MUTED, () -> change.accept(value - 1));
        minus.setTextSize(20);
        minus.setContentDescription("减少" + label);
        minus.setEnabled(value > min);
        minus.setAlpha(value > min ? 1 : .3f);
        group.addView(minus, lp(48, 48, 0, 0));
        String valueText = label.equals("修正值") && value > 0 ? "+" + value : String.valueOf(value);
        TextView number = button(valueText, BG, TEXT, () -> editNumber(label, value, min, max, change));
        number.setTextSize(19);
        number.setContentDescription(label + "，当前 " + value + "，点击输入");
        group.addView(number, lp(48, 48, 0, 0));
        TextView plus = button("+", BG, COPPER, () -> change.accept(value + 1));
        plus.setTextSize(20);
        plus.setContentDescription("增加" + label);
        plus.setEnabled(value < max);
        plus.setAlpha(value < max ? 1 : .3f);
        group.addView(plus, lp(48, 48, 0, 0));
        return group;
    }

    private void editNumber(String label, int value, int min, int max, IntConsumer apply) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | (min < 0 ? InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
        input.setText(String.valueOf(value));
        input.setSelectAllOnFocus(true);
        input.setSingleLine(true);
        input.setTextSize(22);
        input.setHint(min + "–" + max);
        LinearLayout wrapper = column();
        wrapper.setPadding(dp(24), dp(8), dp(24), dp(8));
        wrapper.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(label + "（" + min + "–" + max + "）")
                .setView(wrapper).setNegativeButton("取消", null).setPositiveButton("确定", null).create();
        dialog.setOnShowListener(d -> {
            Runnable confirm = () -> {
                try {
                    int next = Integer.parseInt(input.getText().toString().trim());
                    if (next < min || next > max) throw new NumberFormatException();
                    InputMethodManager ime = getSystemService(InputMethodManager.class);
                    if (ime != null) ime.hideSoftInputFromWindow(input.getWindowToken(), 0);
                    dialog.dismiss();
                    apply.accept(next);
                } catch (NumberFormatException ex) { input.setError("请输入 " + min + " 到 " + max + " 之间的整数"); }
            };
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> confirm.run());
            input.setOnEditorActionListener((v, action, event) -> { confirm.run(); return true; });
        });
        dialog.show();
        input.requestFocus();
    }

    private String targetLabel(Settings s) { return s.type == CheckType.ATTACK ? "AC" : "DC"; }

    private String outcomeLabel(DieResult result, Settings s) {
        if (s.type == CheckType.ATTACK && result.outcome == Outcome.SUCCESS) return "命中";
        if (s.type == CheckType.ATTACK && result.outcome == Outcome.FAILURE) return "未命中";
        return result.outcome.label;
    }

    private int outcomeColor(Outcome outcome) {
        if (outcome == Outcome.CRITICAL_HIT) return COPPER;
        if (outcome == Outcome.SUCCESS) return GREEN;
        if (outcome == Outcome.FAILURE || outcome == Outcome.AUTO_MISS) return RED;
        return MUTED;
    }

    private void haptic(View view, int effect) {
        if (store.haptics()) view.performHapticFeedback(effect);
    }

    private void setEnabledRecursively(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) setEnabledRecursively(group.getChildAt(i), enabled);
        }
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private LinearLayout.LayoutParams lp(int width, int height, int left, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height));
        p.setMargins(dp(left), dp(top), 0, 0);
        return p;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setFontFeatureSettings("tnum");
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    private TextView button(String value, int bg, int color, Runnable action) {
        TextView v = new TextView(this) {
            @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
        };
        v.setText(value);
        v.setTextSize(14);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setGravity(Gravity.CENTER);
        v.setBackground(ripple(bg, 12));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private GradientDrawable shape(int color, int radius, int border) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        if (border != 0) background.setStroke(dp(1), border);
        return background;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33ffffff), shape(color, radius, 0), shape(Color.WHITE, radius, 0));
    }

    private LinearLayout card() {
        LinearLayout l = column();
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        l.setBackground(shape(PANEL, 16, LINE));
        return l;
    }

    private View divider() { View v = new View(this); v.setBackgroundColor(LINE); return v; }
}
