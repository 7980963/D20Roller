# 命运骰盘 · D20 Roller

原生 Android D20 掷骰 App。Java 17 + Android Views，自绘矢量骰盘，离线运行，无广告，无运行时权限，也没有第三方运行时依赖。

这是 **1.0.0** 的历史版本。[原始调试安装包](dist/D20Roller-1.0.0-debug.apk) 在 Android 15 上存在启动闪退问题。请优先安装 [1.0.1 修复版](https://github.com/7980963/D20Roller/tree/v1.0.1)。

## 功能

- **骰子数量 1–20**：加减按钮、常用数量快捷键，也可点击数字直接输入。
- **普通 / 优势 / 劣势**：普通掷一颗；优势每次掷两颗取高；劣势每次掷两颗取低。
- **修正值 −20 至 +20**：对每次检定单独生效。
- **能力检定 / 普通豁免 / 攻击检定**：可选目标 DC / AC（1–40），等于目标也成功。
- **天生 20 / 天生 1**：使用保留的原始骰面。攻击检定自动重击 / 未命中；能力与普通豁免不自动成功或失败。
- **明细与历史**：显示两颗原始骰、保留值、加值与判定；保存最近 50 批记录，可复制、按原参数重掷、确认后清空。
- **掷骰动画与触感反馈**：触感可关闭，动画遵循系统动画开关。设置和历史在重启后保留。

数量 N 表示 **N 次独立 D20 检定**。每次分别加修正值并对照目标；合计只作统计。优势 / 劣势时实际消耗 2N 颗骰子。优势与劣势同时存在时选择普通，两者抵消。

此工具只覆盖 D&D 第五版通用 D20 检定，不处理死亡豁免的特殊计数、职业特性、幸运重掷、重击伤害或其他类型的伤害骰。

规则依据：[D&D 官方基础规则 — Playing the Game](https://www.dndbeyond.com/sources/dnd/br-2024/playing-the-game)。App 内为简要说明，具体情境由地下城主裁定。本项目与 Wizards of the Coast 无关联。

## 构建与安装

- Android 8.0 / API 26 及以上设备。
- Android Studio，JDK 17 及以上（可使用 Android Studio 自带 JBR）。
- Android SDK Platform 36、Build Tools 35.0.0。
- Gradle Wrapper 8.14.3，Android Gradle Plugin 8.11.1。

用 Android Studio 打开本目录，等待 Gradle 同步，选择模拟器或 Android 手机运行。首次同步需要网络以取得构建依赖。`local.properties` 中的 `sdk.dir` 由 Android Studio 配置，不应提交到版本库。

Windows 命令行：

```powershell
# 仅在未配置 JAVA_HOME 时指定本机 JDK 的实际目录
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

macOS / Linux：

```sh
sh gradlew assembleDebug testDebugUnitTest lintDebug
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`。这是供本地安装体验的调试签名版本；商店发布需要另行配置发布签名。

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 结构

| 文件 | 职责 |
| --- | --- |
| `DiceEngine.java` | 独立于 Android 的检定规则、输入边界与公平随机源 |
| `MainActivity.java` | 原生界面、交互、动画生命周期与无障碍标签 |
| `DiceView.java` | Canvas 自绘二十面骰图形 |
| `RollStore.java` | 本机设置与有界历史记录 |
| `DiceEngineTest.java` | 确定性规则边界测试 |

随机源使用 `SecureRandom.nextInt(20) + 1`。动画中的数字仅用于视觉效果；真正的检定结果只抽取一次，并在动画前记入历史，旋转屏幕或重建 Activity 不会额外抽取。

单元测试覆盖逐次修正值、成对取高取低、相等点数、目标相等、负数结果、攻击的天生 1/20、丢弃骰的 1/20、普通豁免与能力检定、无目标、数量边界、非法输入与随机源、不可变结果集。
