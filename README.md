# 反重力汉化 Plus (AgyZh Plus)

适用于 **Google Antigravity 安卓端**（`com.google.android.apps.antigravity`）的整合增强版 Xposed 模块（现代 **libxposed API 101 / 102**）。

本项目基于 [liuzhaoyu0409-cell/AgyZh](https://github.com/liuzhaoyu0409-cell/AgyZh) `v1.3.0`（MIT 协议）进行 Fork 改造，把**全界面中文汉化**、**安卓通知气泡防白屏与防强停消失**、以及**气泡内原地查看文件/文件夹/代码变更与直接转发**三项刚需合为单一模块。

---

## 原版有什么痛点？这个 Plus 版改了什么？

在手机上把 Antigravity 挂成系统通知气泡处理任务时，日常最烦人的是三件事：

1. **英文界面与思考过程阅读吃力**（上游 `AgyZh` 已解决）：完整保留上游 `v1.3.0` 全部能力——1,423 条精校界面词典、9 大国产/国际大模型与 4 个免 Key 免费机翻源、输入框防错位保护、自定义词典与远程配置热同步。
2. **后台强停或长时间挂着后，点开通知气泡变纯白屏或直接消失**：整合了独立的 SystemUI 气泡保活能力，后台进程被杀或强行停止后不再把气泡一并销毁，重新点开气泡时自动恢复界面，彻底告别白屏。**默认对手机里所有应用的通知气泡都生效**，也可以在设置页随时切回「仅对 Antigravity 生效」。
3. **在气泡里点文件、文件夹或修改摘要，被迫把整个 Antigravity 拉成全屏才能看或转发**：原版气泡没有内置文件页与预览页，只要一点就会跳回全屏主应用，打断手头正在聊的窗口。现在点击气泡里的文件、文件夹或代码变更，**直接在气泡原地弹出官方原本的文件夹列表、文件预览页（含右上角系统转发与保存按钮）以及代码 Diff 页**，侧滑返回逐级退回原聊天，不再把气泡踢走。

---

## 与上游原版的关系及安装隔离说明

- **上游来源**：基于 `liuzhaoyu0409-cell/AgyZh v1.3.0`（MIT License）独立维护，保留对上游作者及 `@NoxiousKoala1` 的完整署名致谢。
- **独立包名与独立签名（无更新冲突）**：
  - 本分支使用独立包名 `io.github.pixelbrooklab.agyzhplus` 与独立正式签名，应用名显示为「反重力汉化 Plus」（桌面短名「反重力汉化+」）。
  - **不能**直接覆盖安装原版 `io.github.liuzhaoyu0409_cell.agyzh`；升级到本分支时，建议先卸载原版 `AgyZh` 以及曾单独安装的气泡防白屏模块，再安装本 APK，避免重复挂钩。
  - 模块内置的所有设置页开关均走本地与框架远程同步，**不包含任何检查更新或远端公告联网代码**，也不会收到上游原版的更新推送提醒。
  - Antigravity 外部目录中已累积的机翻缓存（`/sdcard/Android/data/com.google.android.apps.antigravity/files/auto_cache.json`）会被自动继续沿用，不会丢失。

---

## 安装与使用步骤

**框架要求**：LSPosed 2.x / Vector 等支持 Modern libxposed API 101 / 102 的框架（Android 8.0+ 可安装，通知气泡防白屏需 Android 13+）。

1. 前往 [Releases](https://github.com/pixelbrook-lab/AgyZh-Plus/releases) 下载最新版 `AgyZh-Plus-v1.4.0.apk` 并安装。
2. 若之前装过原版 `AgyZh` 或单独的 `Rebubble`，请先在框架中取消勾选或直接卸载。
3. 打开 **LSPosed / Vector 管理器 → 模块 → 反重力汉化 Plus**，开启模块，并在作用域中**同时勾选两项**：
   - **Google Antigravity**（`com.google.android.apps.antigravity`）——负责全界面汉化与气泡内原地文件/文件夹/Diff 预览转发；
   - **系统界面**（`com.android.systemui`）——负责通知气泡防白屏与防强停销毁（该进程仅加载气泡保活，不加载任何词典或翻译逻辑）。
4. 强行停止一次 Antigravity，并重启系统界面（或重启手机）使两项作用域同时生效。
5. 打开桌面「**反重力汉化+**」图标（或从框架模块页进入设置），确认顶部显示绿色「已激活（远程配置实时同步）」。此后在设置页调整任意汉化开关、气泡防白屏范围（全部应用 / 仅 Antigravity）或气泡原地文件开关，点「保存全部设置」即**实时热生效，无需重启**。

---

## 气泡增强开关一览

在设置页「气泡增强（Plus）」卡片中可随时开关：

- **通知气泡防白屏与防强停销毁**（默认开启）：阻止后台强停时系统清理气泡，点开失效气泡时原地复活。
- **防白屏对全部应用气泡生效**（默认开启）：保护系统内所有第三方应用的通知气泡；关闭后仅作用于 Antigravity。
- **气泡内原地打开文件夹与文件转发**（默认开启）：在 Antigravity 气泡中点击文件、HTML 源码或文件夹图标，原地弹出官方列表与预览页，直接点右上角分享转发或保存到本地；关闭后立即恢复原版跳全屏行为。
- **气泡内原地打开代码变更（Diff）**（默认开启）：在 Antigravity 气泡中点击修改摘要，原地打开官方 Diff 视图，返回手势逐级退回原对话。

---

<details>
<summary>开发者与实现细节（点击展开）</summary>

### 1. 双进程严格隔离
- `com.android.systemui`：仅挂载 `BubbleKeepAliveHook`（4 个稳定 WM Shell / BubblesManager 锚点），不加载 `assets/zh_CN.json`，不触碰任何翻译或排版 Hook，并支持通过 `RemotePreferences` 实时热切换总开关与包名白名单。
- `com.google.android.apps.antigravity`：保留上游 `Resources` / `TextView` / `StaticLayout` / `BoringLayout` 汉化与多引擎实时机翻，独立挂载 `BubbleInlinePagesHook`；远程配置写入通过签名指纹去重，避免单次保存触发多次重复刷新。

### 2. 零硬编码混淆类名的气泡原生叠层方案
- `DexSignatureResolver` 通过纯 Java 轻量 DEX 读取器，锚定公开类 `ConversationBubbleActivity`、`ComposeView` 以及 Kotlin `data class` 不可混淆的 `toString()` 常量（`ConversationFiles(conversationId=`、`WorkspaceFile(conversationId=`、`TurnDiff(conversationId=`），动态解析官方 3 大原生页面与主题/上下文提供器，并按目标应用 `versionCode` 缓存到应用缓存目录（冷扫描约 160 ms，后续启动命中缓存约 3 ms）。
- 打开次级页面时，在气泡 `android.R.id.content` 顶层按需叠放独立 `ComposeView` 页面栈，不改动聊天气泡的 Compose Slot Table；通过 `OnBackInvokedDispatcher (PRIORITY_OVERLAY)` 与 `dispatchKeyEvent` 双重接管返回操作实现逐级弹栈；实时同步应用内 `AppTheme` 主题设置与 `WindowInsets` 派发；任意反射或渲染异常自动清理叠层并回退调用原版全屏跳转回调，避免崩溃。

### 3. 本地零 Gradle 编译
环境要求：JDK 11+（`JAVA_HOME`）、Android SDK（`ANDROID_HOME`）、Python 3，以及 `io.github.libxposed:{api,interface,service}:102.0.0` 本地 AAR（可通过 `GRADLE_USER_HOME` 自动探测，或分别指定 `LIBXPOSED_API_AAR` / `LIBXPOSED_INTERFACE_AAR` / `LIBXPOSED_SERVICE_AAR`）。

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME = "C:\Android\Sdk"
# 可选正式签名环境变量（未设置时自动使用临时调试签名）：
# $env:KEYSTORE_PATH = "..."
# $env:KEY_ALIAS = "..."
# $env:KEYSTORE_PASS = "..."
# $env:KEY_PASS = "..."
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

产物输出至 `dist\AgyZh-Plus-v1.4.0.apk`。

### 4. 真机实测记录
- 测试机型：Xiaomi 17 Pro（HyperOS / Android 16，Vector libxposed API 102，Antigravity `2026.12.18.1048586977`）。
- 实测项：双进程隔离加载、设置页双进程热同步与去重、冷扫描与磁盘缓存秒开、气泡内原地打开空/非空官方文件夹、图片与 DOCX 文件预览、气泡任务栈内直接弹出系统原生分享面板（微信/小米互传等）、多级返回手势逐级弹栈回原聊天、350 ms 连点防重入、热关闭开关毫秒级回退原版全屏跳转。

</details>

---

## 开源协议

沿用上游 **MIT License**，详见 [LICENSE](LICENSE)。
