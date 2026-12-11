# yilinreading — Android 版开发计划（Jetpack Compose）

> **目标**：把现有网页版 `/yilin-grade7A` 的完整学习体验移植到 Android，
> 课文音频离线可用；UI 全部用 Jetpack Compose 重写。
>
> **状态**：计划阶段，尚未实现。文中版本为官方文档示例版本，实现时核对最新稳定版。
>
> **实践依据**：已通过 SOCKS 代理核对 Android Developers 官方文档（2026-11/12 最新版），
> 关键条目附在 §2.5，本计划按该版本修正了旧写法（`computedStateOf`、Strong skipping、
> `@Immutable` 不要滥用等）。

---

## 1. 项目背景与现状

### 1.1 现状盘点（已实测）

| 项 | 数据 |
|---|---|
| 内容数据 | `data.js` 270 KB（`window.STUDENT_DATA`，version 2，合法 JSON）、`phonemes.js` 98 KB |
| 结构 | `sections[4]`（welcome/reading/integration/words）→ `units[8]` → `parts[46]` → `blocks[type=lines]` → `lines[584]`；**生词在 `units[].words`（396 条）**，不在 part 层 |
| 句子字段 | `en`, `cn`, `role`, `audio`, `start`, `end`（时间轴用于逐句定位） |
| 生词字段 | `en`, `pos`, `cn`, `phonetic`, `example`, `audio`, `exampleAudio` |
| 音素表 | `phonemes.js` 以音频路径为 key，值为音素数组（仅面板展示） |
| 音频 | 1372 个文件、83.1 分钟；已转 AAC 存入本仓库 `audio/`（34 MB，`.m4a`，48 kbps / mono / 24 kHz） |
| 引用完整性 | data.js 1372 条引用 ↔ 磁盘 1372 文件，一一对应，无缺失/冗余 |
| 网页联网依赖 | 仅 `/api/login`、`/api/score`（评分需联网 + 讯飞额度） |

### 1.2 网页版功能清单（移植范围）

- **目录/课文**：8 个单元卡片；四个板块 tab + part chip；点句播放、播完自动停；
  点绿色生词弹出音标/词性/释义。
- **显示控制**：中文开关；四种遮挡（对照/遮中文/遮英文/首字母）；字号三档。
- **底部播放器**：上一句/下一句、播放/暂停、进度条点击跳转、时间显示、
  循环三态（关→整篇→单句）。
- **生词板块**：「全部播放」连续播放 + 当前词高亮自动滚动；「默写」遮住英文并
  每词间隔 4 秒。
- **跟读面板**：原音/录音/我的/对比播放；本地静音检测（峰值 ≥0.02 且有效语音 ≥0.35 s）；
  「AI智能分析」调用讯飞 SUNTONE，展示总分、发音/流利度/完整度/节奏、逐词得分、
  重读高亮、连读/爆破提示、学习建议。
- **账号/安全（App 侧）**：账号由老师批量导入、不开放自助注册；App 用
  用户名+密码换长期 token；登录不查 DO，靠边缘 WAF 限流（见 §5）。
  **网页端保持现状，不在本计划范围内、不做任何改造。**

### 1.3 扩展需求：顶层选书页（首期必须设计进去）

后期会加入初中其他年级资源，因此 App 最上层是**选书页**，7A 只是其中一本书。

- 当前 `STUDENT_DATA` **没有书籍维度**，必须新增 `books[]` 层，并生成书单 manifest。
- 导航层级：**选书页 → 单元目录(bookId) → 课文/生词(bookId, unitNo, sectionId)**。
- 音频体积随书籍线性增长（7A 已 34 MB），**不能全塞 APK**，必须按书分包/按需下载。
- 每本书独立数据与音素表；App 启动只读 manifest，进入书时才加载内容。
- **不保存学习进度**（首期明确不做，游客与登录用户都不做）：不记录 lastBookId、
  不记录学习位置/分数历史；只保留显示偏好（中文开关、遮挡模式、字号、循环）等
  UI 设置，存 DataStore。
- **支持游客模式（免登录）**：游客可使用语音评测以外的全部离线服务，
  包括选书、下载录音包、点读/跟读播放、显示控制、生词板块；只有点
  「AI智能分析」时才要求登录。详见 §4.7。
- **音频由 R2 免费额度承载**（见 §3.3），游客可直接从公共域名下载录音包。

---

## 2. 架构设计（遵循 Compose 官方最佳实践）

### 2.1 分层与单向数据流（UDF）

```
UI (Compose) → ViewModel (UiState/UiEvent) → Repository → 数据源
     ↑                  ↑                        ↑
 状态向下           事件向上(Handler)      Assets/JSON · DataStore · Room · Remote API
```

- UI 不可变：状态变化触发重组；composable **接收状态、暴露事件**。
- UDF 规则：状态向下、事件向上；UI 只能在事件处理中改变状态，不能在 composable 主体里直接改。
- ViewModel 用 `StateFlow<UiState>`（`asStateFlow()` 暴露只读），UI 用
  `collectAsStateWithLifecycle()` 收集（Android 推荐，lifecycle-runtime-compose 2.11.1）。
- 屏幕状态用 sealed class 建模（如 Login：SignedOut / InProgress / Error / SignedIn）；
  ViewModel 暴露 `onXxx()` 处理事件。
- composable 参数**只传需要显示的最小信息**（传 `title/subtitle` 而非整个 `News`）；
  参数过多时再分组为类。
- 优先传不可变值 + 事件 lambda，好处：可复用、防止直接改状态、避免并发问题。

### 2.2 状态提升三规则（官方文档）

1. 状态至少提升到**所有读取该状态的 composable 的最低公共父节点**；
2. 状态至少提升到**可能被修改的最高层级**；
3. 若两个状态响应同一事件变化，**一起提升**。

提升模式：`value: T` + `onValueChange: (T) -> Unit`（或其他语义事件 lambda）。
可提升得更高，但不能低于这三条，否则无法保持 UDF。

- 复杂逻辑委托给**状态持有者**（state holder）；跨组件共享/在 composable 外转换流为
  State，可用官方 **AppState 库（Transform / StateStore）**。
- 简单 UI 状态用 `remember` / `rememberSaveable`；业务状态在 ViewModel。

### 2.3 模块划分

```
:yilinreading
├── app                      # Application、MainActivity、导航宿主
├── core:model               # 纯 Kotlin 数据类（无 Android 依赖，可 JVM 单测）
├── core:common              # Result、错误类型、Dispatcher 注解、工具
├── core:designsystem        # Material 3 主题、颜色/排版/形状、通用组件
├── core:data                # Repository 接口与实现、ContentDataSource、BookAudioManager 接口
├── core:datastore           # Preferences + Token（Token 走 Keystore 加密）
├── core:network             # Ktor/OkHttp 客户端、Bearer 认证、评分 API
├── feature:bookshelf        # 顶层选书页
├── feature:home             # 单元目录（按 bookId）
├── feature:study            # 课文/生词 + 显示控制 + 底部播放器
├── feature:shadowing        # 录音面板 + 静音检测 + 评分结果
├── feature:login            # 密码登录（换 token）
└── media                    # ExoPlayer、MediaSessionService、录音器封装
```

### 2.4 技术栈（文档示例版本，实现时核对）

| 领域 | 选型 | 依据/说明 |
|---|---|---|
| UI | Jetpack Compose + Material 3 | 主题集中在 `core:designsystem`，支持动态取色 |
| Kotlin/构建 | **AGP 9.5.3（内置 Kotlin，勿再 apply `org.jetbrains.kotlin.android`）+ Gradle 9.6.0 + Kotlin 2.5.0 + `org.jetbrains.kotlin.plugin.compose`** | AGP 9 起内置 Kotlin；Compose/序列化插件 ≥2.2.10 会自动对齐 KGP（见 §2.5）；版本目录 `gradle/libs.versions.toml` |
| DI | Hilt | `@HiltViewModel`、`@Inject constructor`，测试可替换 fake |
| 导航 | Navigation Compose 2.10.2 + Kotlin serialization plugin | typed routes；**实现 predictive back（Android 13+）**；VM 可 scoped 到 nav graph |
| 异步 | Coroutines + Flow | `viewModelScope`、`StateFlow`、`collectAsStateWithLifecycle()`（lifecycle-runtime-compose 2.11.1） |
| 状态派生 | `computedStateOf`（Compose Runtime 1.13+）/ `derivedStateOf` | 见 §2.5 选择规则 |
| 本地存储 | DataStore Preferences + Room（可选：掌握度/评分历史） | @Parcelize / mapSaver / listSaver 保存复杂 UI 状态 |
| 音频播放 | Media3 ExoPlayer + MediaSessionService | 后台播放、系统媒体控件、前台服务通知 |
| 序列化 | kotlinx.serialization-json 1.7.3 | 解析 `content.json`/`manifest.json`，typed 导航参数 |
| 网络 | Ktor 或 Retrofit+OkHttp | Bearer 拦截器、超时、重试 |
| 测试 | Compose Testing + Turbine + JUnit5 + fake repository | 关键交互与 ViewModel 状态机 |
| 性能 | R8 + Baseline Profile + Compiler reports | 官方 Hero benchmarks 依据 |

### 2.5 Compose 最佳实践核对清单（官方文档，2026-11/12）

**状态 API**
- `remember { mutableStateOf() }` 跨重组保留、离开 Composition 即忘；
  `rememberSaveable` 跨配置变更与系统进程重建（Bundle），但用户从最近任务划掉不保留。
- **不要用 `ArrayList`/`mutableListOf()` 当状态**（不可观测，会显示过期数据）；
  用 `State<List<T>>` + 不可变 `listOf()`。
- `collectAsStateWithLifecycle()` 是 Android 上收集 Flow 的推荐方式；
  跨平台代码用 `collectAsState()`。
- 非 Bundle 类型用 `@Parcelize`、`mapSaver`、`listSaver` 保存。
- `remember(keys)` / `rememberSaveable(inputs)`：key 变化才重算；Compose 用 `equals()` 比较 key，
  **不要用大集合或 `equals()` 昂贵的对象做廉价计算的 key**；计算最好移出 composable（放 ViewModel）。

**稳定性 / Strong skipping（Kotlin 2.0.20+ 默认开启）**
- 稳定参数按 `equals()` 比较，不稳定参数按 `===` 比较并跳过；2.0.20 前不稳定参数每次父重组必重组。
- `val` 基本类型的数据类是不可变的 → 可跳过；`var` 属性 → 不稳定。
- **标准集合（List/Set/Map）被视为不稳定**。注意：不要盲目用 kotlinx immutable collections
  替换，也不要给持有集合的类乱加 `@Immutable`/`@Stable`——每轮 `equals()` 逐元素比较可能比
  重组本身更贵。用 compiler reports 定位真实问题；非 Compose 模块的模型可用 stability
  configuration file。
- 模型保持小、扁平、字段为 `val`；只在 `.equals()` 廉价时用 `@Immutable`/`@Stable`。

**LazyLayout**
- `key` 必须**唯一、确定、可存入 Bundle**（优先 Int/Long/String），**绝不用列表下标或 `hashCode()`**。
- 异构列表必须给 `contentType`，否则滚动时复用错误的 slot。
- 用 `itemsIndexed` 而不是在 `items` 块里 `indexOf(item)`（O(N²)）。
- 把共享 Flow 收集与 `CompositionLocal` 读取（如 `LocalContext`、`LocalDensity`）提到 LazyLayout 父级，
  再传给 item。
- 1–10 个固定小列表用 `Row`/`Column` + `forEach`，避免 LazyLayout 预取开销。
- item 高度超过视口 50% 时调大 `cacheWindow` 的 `aheadFraction`。

**状态派生与重组优化**
- `remember { computedStateOf { ... } }`（Runtime 1.13+）：每次读取重算、不缓存，
  输出不变才失效——适合滚动偏移、播放进度等高频轻量派生，**优先使用**。
- `remember { derivedStateOf { ... } }`：缓存结果，适合昂贵且多次读取的派生；低于 1.13 用它。
  不要把 `listState.firstVisibleItemIndex` 这类快照值作为 `remember` 的 key，否则每次变化都重建。
- 普通 getter / 直接读属性：简单布尔表达式不需要失效抑制时直接用。
- 不要用 `produceState` + `snapshotFlow` 做同步派生（多余协程开销）。
- **延迟读取**：把高频状态作为 lambda 参数传下去，只在真正用到的 composable 内读取，
  缩小重组范围；对频繁变化的 Modifier 用 lambda 版（`offset { }`、`drawBehind { }`），
  可跳过 composition/layout 阶段，只走 layout/draw。
- **禁止 backwards write**（读取后再写状态），会导致无限重组；只在事件 lambda 中写状态。

**副作用**
- `LaunchedEffect(key)`：suspend 任务进入 Composition 启动、离开取消、key 变化重启。
- 不希望值变化重启长任务时用 `rememberUpdatedState` 捕获最新值。
  `LaunchedEffect(true/Unit)` 用于与调用点生命周期一致的一次性 effect，但官方文档警告
  "和 `while(true)` 一样可疑"，使用前确认确实需要。
- `DisposableEffect` 必须把 `onDispose { }` 作为最后语句；空的 `onDispose` 是不好的实践。
- `SideEffect` 在成功重组后把 Compose 状态发布给非 Compose 代码（如 analytics）。
- `produceState` 把外部订阅型状态（Flow/LiveData/Rx）转成 Compose State。

**导航 / 系统**
- typed route（`@Serializable` 数据类）+ Kotlin serialization plugin；只传 ID 不传对象。
- 实现 **predictive back navigation**（Android 13+），否则未来版本行为异常。
- ViewModel 可 scoped 到导航图，在目标间共享 UI 数据。
- 支持深链与转场动画。

**性能**
- 用 `remember` 缓存昂贵计算/对象分配（排序、formatter、shader），但只缓存真正昂贵的。
- R8 + Baseline Profile 可显著改善启动与滚动（官方 Hero benchmarks）。
- 用 Compose Compiler reports / Layout Inspector 检查 skippability 与重组次数。
- 遵守无障碍：contentDescription、≥48dp 触摸目标、sp 字体单位。

### 2.6 官方文档依据

| 文档 | URL | 最后更新 |
|---|---|---|
| Compose UI Architecture | https://developer.android.com/jetpack/compose/architecture | 2026-12-09 |
| State and Jetpack Compose | https://developer.android.com/jetpack/compose/state | 2026-12-09 |
| Follow best practices（性能） | https://developer.android.com/develop/ui/compose/performance/bestpractices | 2026-12-09 |
| Stability in Compose | https://developer.android.com/jetpack/compose/performance/stability | 2026-12-01 |
| Side-effects in Compose | https://developer.android.com/jetpack/compose/side-effects | 2026-12-09 |
| Navigation（App architecture） | https://developer.android.com/jetpack/compose/navigation | 2026-11-23 |

---

## 3. 数据移植方案

### 3.1 构建期转换脚本（不改 270 KB 源数据）

新增 `tools/export-content.mjs`（Node，不用 Python：`phonemes.js` 不是合法 JSON，需用 `node:vm` 求值）：
- 读 `../yilin-grade7A/data.js` 取 `window.STUDENT_DATA`，输出 `content/7a/content.json`；
  `phonemes.js` → `content/7a/phonemes.json`（key 去 `audio/` 前缀、`.mp3` → `.m4a`）。
- `line.audio` / `word.audio` / `word.exampleAudio`：`.mp3` → `.m4a`，**只保留相对路径**
  （`audio/...` → `u1-welcome-a/01.m4a`），绝对地址由 manifest 的 `audioBase` 拼出。
- 生成书单 `content/manifest.json`：`id`、`grade`、`volume`、`title`、`edition`、
  `contentPath`、`phonemesPath`、`audioManifest`、`audioBase`、`contentVersion`、`audioBytes`。
- 输出到 `content/`；文本纳入 Git，音频 bundle 不纳入（APK 与 Git 都不放）。
- 新增年级：源文件放约定目录 → manifest 登记一行 → 重跑脚本，**App 代码零改动**。

### 3.2 模型映射（core:model）

```kotlin
@Immutable data class Book(
    val id: String, val grade: String, val volume: String, val title: String,
    val edition: String, val cover: String?, val contentPath: String,
    val audioBundle: String, val version: Int, val sizeBytes: Long
)
@Immutable data class Section(val id: String, val name: String, val en: String)
@Immutable data class Unit(val no: Int, val title: String, val titleCn: String,
                           val words: List<Word>, val parts: List<Part>)
@Immutable data class Part(val id: String, val section: String, val key: String,
                           val title: String, val note: Note, val duration: Double,
                           val lines: List<Line>)
@Immutable data class Line(val en: String, val cn: String, val role: String,
                           val audio: String, val start: Double, val end: Double)
@Immutable data class Word(val en: String, val pos: String, val cn: String,
                           val phonetic: String, val example: String,
                           val audio: String, val exampleAudio: String)
@Immutable data class ScoreResult(...)
```

> 这些是小、扁平、`val` 字段的模型，`.equals()` 廉价，符合 §2.5 的稳定性建议。
> 不要在持有大集合的类上乱加 `@Immutable`。

Repository 启动只读轻量 manifest（`StateFlow<List<Book>>`）；进入某本书时才加载该书
`content.json` + `phonemes.json` 并缓存；解析失败给出明确错误 UI。

### 3.3 音频资源：R2 承载 + 按书离线包（免费额度）

**已核实的 R2 免费额度**（官方文档 https://developers.cloudflare.com/r2/pricing/）：

| 项 | 免费额度 | 本项目用量 |
|---|---|---|
| Standard 存储 | 10 GB-month/月 | 7A 仅 34 MB；每本书约 30 MB，10 GB 可放约 300 本 |
| Class A（写：`PutObject`/`List*` 等） | 100 万次/月 | 批量上传 + 建目录，远用不完 |
| Class B（读：`GetObject`/`HeadObject`） | 1000 万次/月 | App 按需下载，远用不完 |
| 出口流量 | **免费** | 音频包下载不花钱 |

> 免费额度只覆盖 **Standard** 存储类；不要用 Infrequent Access（有取回费）。
> 现有 R2 桶 `yilin-grade7a-audio` 与自定义域名 `reading-audio.jorinedu.top`
> 已在用，AAC 文件放同一桶的新前缀即可，无需新建桶。
>
> **现状（2026-12-11 实测）**：`books/` 下目前只有 PoC 对象
> `books/7a/audio/u1-welcome-a/01.m4a`，`books/manifest.json` 与其余音频均 404，
> 批量上传与 manifest 生成属于 S1 待办。

**域名选择（已核实官方文档 + 国内实测）**：
- **不使用 `r2.dev` 公共开发域名**：官方明确它是"非生产用途、有限速、不建议
  CNAME 指向它、不保证可靠性/性能"，且无法用 WAF/缓存/访问控制。
  Cloudflare 文档：https://developers.cloudflare.com/r2/buckets/public-buckets/
- **使用自定义域名 `reading-audio.jorinedu.top`**（已绑定到该桶）。国内网络实测
  直连返回 `HTTP/2 200`、`content-type: audio/mpeg`、支持 `Range`（断点续传可用），
  可达性没问题。下载 URL 形如
  `https://reading-audio.jorinedu.top/books/7a/audio/u1-welcome-a/01.m4a`。
- ✅ **边缘缓存已配置并验证**（2026-12-11）：在 `jorinedu.top` 后台新建 Cache Rule
  `R2 books audio cache`（状态：活动）：
  - 匹配：`http.host eq "reading-audio.jorinedu.top" and starts_with(http.request.uri.path, "/books/")`
  - 动作：符合缓存条件（Eligible for cache）+ 边缘 TTL 采用源 `Cache-Control`
    （音频对象上传时设 `public, max-age=31536000, immutable`）
  - **Smart Tiered Cache 已处于 Active**，无需改动
  - 验证：国内网络对 `/books/7a/audio/u1-welcome-a/01.m4a` 连续 GET，
    第一次 `MISS`、之后 `HIT`（`age` 递增），命中生效。
  - ⚠️ 验证时**必须用 GET**（`curl -o /dev/null -D -`）；
    `curl -I`（HEAD）会显示 `DYNAMIC`，不能用来判断缓存是否生效。

**对象键规划**：`books/<bookId>/audio/<原相对路径>.m4a`，
例如 `books/7a/audio/u1-welcome-a/01.m4a`；书单与元数据也放 R2：
`books/manifest.json`、`books/<bookId>/{content.json,phonemes.json}`、
`books/<bookId>/audio-manifest.json`（逐文件校验和与大小，用于断点续传与完整性校验）。

**上传工具**：`tools/upload-audio.mjs`（本仓库）批量上传 AAC 到 R2，
并生成 `audio-manifest.json`；沿用现有 `R2_BUCKET` / `wrangler login` 凭据方式。
上传走 `PutObject`（Class A）；下载走自定义域名的 `GetObject`（Class B + 免费出口）。

**App 端（BookAudioManager）**：
- 所有书的内容/音频**默认从 R2 公共域名按需下载**，不预装进 APK
  （APK 体积与书籍数解耦）；可选把 7A 的少量元数据放 assets 作离线兜底。
- 下载流程：读 `audio-manifest.json` → 逐文件从 R2 下载到
  `filesDir/books/<bookId>/audio/` → 校验和比对 → 标记就绪；支持断点续传、
  取消、删除释放空间、版本升级增量下载。
- 下载完即**完全离线可用**：ExoPlayer 用 `FileDataSource` 播本地文件。
- 上传工具设置对象元数据：`Content-Type: audio/mp4`（`.m4a`）、音频
  `Cache-Control: public, max-age=31536000, immutable`，manifest 短缓存；
  并配置 CORS 允许 App 直连下载。
- 游客也能下载（R2 公共读，不经过 Worker 鉴权），这是游客模式的基础（§4.7）。

---

## 4. 功能实现要点

### 4.1 Bookshelf（顶层选书页，启动首页）
- **无登录门槛**：App 启动直接进入选书页（游客身份），登录不是前置条件。
- `LazyVerticalGrid`（手机 2 列 / 平板 3–4 列，由 `WindowSizeClass` 决定），`key = book.id`；
  按年级分组，组内按上册/下册排序；异构列表（分组头 + 书卡）给 `contentType`。
- 书卡：年级+册次、书名、版本、封面、下载状态/体积（**不显示上次进度**）。
- 点击：音频就绪 → `Home(bookId)`；未下载 → 下载按钮/进度（走 R2 公共域名，
  游客可用）→ 完成后进入。
- 新增书籍只需 manifest 登记，UI 自动出现。
- 顶栏提供「登录」入口（游客随时可登录以解锁评分）。

### 4.2 Home（单元目录，按 bookId）
- `LazyVerticalGrid`，`key = unit.no`；顶部显示当前书名，可返回选书页。
- 点击进入 `Study(bookId, unitNo, sectionId)`。

### 4.3 Study（课文/生词）
- Scaffold + TopAppBar（返回、中文开关、遮挡、字号）+ TabRow（四板块）+ part chip 横滑 +
  内容区 + bottomBar 播放器。
- 遮挡模式用 `CompositionLocal` 下发当前 mode，行 composable 按 mode 渲染
  （对照/遮中文/遮英文/首字母）。
- 字号三档 `TextStyle` 通过 `CompositionLocal` 下发。
- 点绿色生词 → `ModalBottomSheet` 显示音标/词性/中文；音素表按当前 line.audio 从
  `phonemes.json` 取。
- 自动滚动到当前句：`LaunchedEffect(currentLineIndex)` 中 `animateScrollToItem`；
  用 `computedStateOf`（1.13+）派生「当前可见句」等轻量条件，避免整页重组。

### 4.4 PlayerBar（全局播放器）
- ViewModel 持有 `currentLine/isPlaying/loopMode/progress`；ExoPlayer 实例在
  `MediaSessionService`，UI 通过 StateFlow 观察。
- 进度条组件**内部**收集 progress，用 `computedStateOf` 节流，避免整页每 200 ms 重组。
- 循环三态映射到 ExoPlayer repeat mode + 单句结束回调；跳转通过 `onEvent(PlayerEvent.SeekTo)`。

### 4.5 生词板块
- 「全部播放」顺序播放、当前词高亮自动滚动；「默写」遮住英文/音标/例句，
  每词间隔 4 秒（`LaunchedEffect` + `delay`），退出板块 `DisposableEffect` 停止。

### 4.6 Shadowing（跟读面板）
- `ModalBottomSheet` 或全屏；进入自动播放原音一遍。
- **录音格式已定：16 bit / 16 kHz / 单声道 Opus，Ogg 容器**
  （min SDK 29 / Android 10+，Use `MediaRecorder.AudioEncoder.OPUS` +
  `MediaRecorder.OutputFormat.OGG`，`setAudioSamplingRate(16000)`、
  `setAudioChannels(1)`；Opus 内部按 16 bit PCM 处理）。
  - 依据：Android 官方 `MediaRecorder` 自 API 29 原生支持 OPUS 编码与 OGG 封装；
    本项目此前已用 WebM/Opus 直连讯飞实测评分成功（98/97 分、时长正确），
    Worker 亦会按 `OggS` 魔数识别为 `opus` 转发——**无需改 Worker 编码分支**。
  - 不使用 m4a/AAC（讯飞不支持）；不做 Speex（Android 无原生编码器）；
    不改资源音频的 AAC 转码（资源只播放，不送评分）。
  - 动态音量表与静音检测：录音时每 50 ms 读 `MediaRecorder.getMaxAmplitude()` 计算峰值、
    累计有效语音时长（**不要**另开 `AudioRecord` 旁路，会和 MediaRecorder 抢麦克风），
    再用 `Modifier.drawBehind { }` 在 draw 阶段绘制，避免重组。
- 「我的」录音内存缓存；「对比播放」用 ExoPlayer 顺序播放两个 source。
- 评分：调 `/api/score`（Bearer token），加载态 + 明确错误文案（复用网页错误分类）。
- 结果 UI：总分环、维度条、逐词 chip（颜色分档+重读高亮）、连读/爆破/建议；
  `LazyColumn` + 稳定 key，展开态 `rememberSaveable`。

### 4.7 游客模式与登录（D1 多用户 + Token）

**游客（免登录）**：
- App 启动即游客态，无需登录即可：选书、从 R2 按需下载录音包、点读、
  跟读录音与回放/对比、全部显示控制、生词板块。
- 即"语音评测以外的全部离线服务"；所有录音包下载走 R2 公共域名，
  不经 Worker 鉴权（§3.3），游客与登录用户下载能力相同。
- **不保存学习进度**（游客与登录用户都不做）：只把显示偏好（中文开关、遮挡模式、
  字号、循环）存 DataStore；不记录上次书/句子/评分历史，换设备或重装即丢失。
- 点「AI智能分析」时若未登录 → 弹出登录页（`ModalBottomSheet`/导航到 Login），
  登录成功后自动回到原句继续评分；不登录则评分按钮不可用并说明原因。

**登录**：
- 输入**用户名 + 密码**（账号由老师批量导入，App 不提供自助注册）。
- 登录请求 → Worker 查 D1 users 表（username 大小写不敏感，见 §5.2）→
  重算校验值并常量时间比较 → 成功签发长期 token。
- **登录路径不查 DO、不做应用层限流**（避免 DO 往返延迟）；暴力破解防护
  改由 Cloudflare **边缘 WAF 速率规则**承担（见 §5.4），不占 Worker CPU。
- App 不做 Turnstile；token 存 DataStore、用 Android Keystore 加密，
  退出清除回到游客态；token 可设有效期并支持服务端吊销（disabled 标志）。
- 已登录时评分走 `Authorization: Bearer <token>`；token 失效自动降级为游客并提示重登。

---

## 5. App 后端（共享 Worker）新增的能力

> **边界**：只新增 App 专用接口与数据能力，**网页端现有接口、登录流程与页面
> 完全不变**。旧仓库 `suntone` 的 Worker 继续按原样服务网页。

### 5.1 存储选型与约束（已核实官方文档）

- **D1 免费版**：行读取 500 万/天、行写入 10 万/天、存储 5 GB、最多 10 个库——
  对课堂规模绰绰有余。
- **Workers 免费版 CPU 仅 10 ms/请求**（官方称认证类负载通常 10–20 ms），且
  WebCrypto **只支持 PBKDF2**，无 Argon2id/scrypt/bcrypt。
- 因此**不在请求路径里跑高迭代 KDF 或 WASM Argon2**：用「每用户随机 salt +
  服务器密钥 pepper 的 HMAC-SHA256 校验值」。HMAC 是原生指令、远低于 10 ms；
  pepper（`AUTH_SECRET`）只存 Worker 环境变量、不入库，攻击者拿到数据库也无法离线爆破。
  （若以后要 Argon2id，需升级 Paid 拿 30 s CPU，对本项目无必要。）

### 5.2 D1 表结构

```sql
CREATE TABLE IF NOT EXISTS users (
  id           TEXT PRIMARY KEY,          -- 随机 UUID
  username     TEXT NOT NULL UNIQUE COLLATE NOCASE,  -- 登录名；大小写不敏感且唯一（见下）
  display_name TEXT,                       -- 姓名（可选）
  role         TEXT NOT NULL DEFAULT 'student', -- student / teacher
  salt         TEXT NOT NULL,              -- 每用户随机 16 字节，base64
  verifier     TEXT NOT NULL,              -- 见下方公式
  disabled     INTEGER NOT NULL DEFAULT 0,
  created_at   TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_users_username ON users(username COLLATE NOCASE);
```

- 明文密码**永不入库**；校验值公式（固定，导入与登录两端必须一致）：
  `verifier = base64url(HMAC-SHA256(AUTH_SECRET, salt + '|' + username + '|' + password))`
  —— 即 salt、用户名、密码用字面 `|` 拼接后做 HMAC，避免字段边界歧义。
- **username 大小写不敏感**：列上 `COLLATE NOCASE`，唯一约束与索引都走 NOCASE，
  登录查询 `WHERE username = ?` 也自动按 NOCASE 匹配，因此老师导入 `ZhangSan`、
  学生输入 `zhangsan` 都能登录；同时 `ZhangSan`/`zhangsan` 也无法重复导入。
  - 注意：SQLite 的 NOCASE 只处理 ASCII A–Z，本项目用户名是学号/拉丁字母，足够；
    导入脚本再做一次 `trim()` + 统一小写规范化可进一步减少脏数据。
- 校验用**常量时间比较**（沿用 worker.js 现有 `safeEqual`）。
- 账号**由老师批量导入，不提供自助注册/公开注册端点**——这是安全边界，
  管理接口必须加管理员鉴权或限定为线下 CLI 操作。

### 5.3 账号批量导入（线下工具，首选）

- 提供 `tools/import-users.mjs`（在旧仓库）：读取老师给的 CSV/TSV
  （`username, display_name, role, initial_password?`），为每行生成随机 salt 与校验值，
  通过 `wrangler d1 execute` 批量写入。
- 未给初始密码时由脚本生成随机密码并输出**一次性清单**给老师线下分发
  （不落库、不回显到公开日志）。
- 支持后续增量导入与 `disabled` 停用、重置密码（重新生成 salt+verifier）。
- 账号命名约定需定（如学号 `20260101` 或 ` grade7a-01`），避免重名。

### 5.4 登录与鉴权流程

1. **App 登录**：新增 `/api/app-login`（username + password）→ 签发长期 token
   （AUTH_SECRET 签名的自包含 token，含 `userId`、`role`、`exp`）；
  服务端可借 `users.disabled` 实现吊销（token 校验时查一次 D1 或短 TTL + 刷新）。
  **网页 `/api/login` 不改动。**
2. **`/api/score` 新增 Bearer 通道**：App 用 `Authorization: Bearer <token>`；
   网页现有 Cookie 行为保持不变。
3. **Origin 放行**：现有校验只在请求带 `Origin` 时才比对 host（worker.js:651），
   原生客户端默认不带，因此不会被拦；但 `/api/score` 的 Cookie 门禁（worker.js:637）
   仍需为 Bearer 请求显式放行。
4. **登录不做应用层限流（不查 DO）**：
   - Worker 的 App 登录路径只有一次 D1 读 + 一次 HMAC，无 DO 往返，**不引入 DO 延迟**。
   - 暴力破解防护交给 **Cloudflare 边缘 WAF 速率规则**（免费版 1 条规则名额）：
     仅对**新增的** `/api/app-login` 设 **每 IP 30 次/分钟，Block 10 分钟**。
     边缘拦截，不占 Worker CPU，也不影响正常登录延迟。
   - 阈值不能太低：学校机房可能全班共用一个出口 IP，30/分钟可容纳首次集中登录。
   - 若账号密码由导入脚本随机生成（强密码），爆破本就不可行；WAF 是兜底。
5. **评分限流仍保留 DO**：全局 500 次/天 + 按 `userId` 每日上限，保护讯飞额度。
   DO 调用的网络等待不计入 Worker CPU 时间，但会增加 wall-clock 延迟；评分本身
   耗时秒级，额外几十毫秒无感，与登录路径分开处理。

### 5.5 其他后端注意事项

- 评分音频格式：**无需改 Worker**——App 上传 Ogg/Opus，worker.js 现有
  `audioEncoding()` 已按 `OggS` 魔数识别为 `opus` 并透传讯飞（§4.6）。
  codec 与采样率由 `MediaRecorder` 配置（16 kHz / 单声道）。
- `AUTH_SECRET` 复用作 token 签名密钥（新增用途，不影响网页现有 Cookie）。
- 不要把校验值写进 KV（最终一致，改密后 60 秒内旧值仍可能生效）。

### 5.6 R2 公共数据与游客可达性

- `books/manifest.json`、各书 `content.json`/`phonemes.json`/`audio-manifest.json`
  与 AAC 音频放 R2 公共读（固定用现有自定义域名 `reading-audio.jorinedu.top`），
  **不经过 Worker 鉴权**——游客下载录音包与浏览内容的前提。
- Worker 只保护付费接口：`/api/score`（评分）与管理接口；`/api/app-login`
  仅用于换取 token，不开放用户注册。
- R2 桶/CORS/Cache-Control 配置（`audio/mp4`、音频长期缓存、manifest 短缓存）
  与上传脚本一起纳入部署文档；新增书籍只上传 R2 对象 + 改 manifest，
  Worker 与 App 代码均不改。
- 注意：R2 公共读意味着音频文件可被任意下载（版权风险，见 §8）；
  这是"游客免登录下载"的必然代价，需确认版权授权范围。

## 6. 测试策略

| 层 | 内容 |
|---|---|
| 单元测试 | ViewModel 状态机（事件→UiState），Turbine 测 Flow；Repository fake |
| Compose 测试 | testTag：选书页列表/下载态、单元点击、tab、遮挡、播放器、评分结果 |
| 数据转换测试 | manifest 书籍数、unit/part/line/word 数量与源一致，路径带正确 bookId 前缀 |
| 音频测试 | 播放/暂停/循环/跳转状态机；**录音输出必须为 Ogg/Opus、16 kHz、单声道**；静音检测阈值 |
| 登录测试 | 大小写不同的 username 可登录；重复（大小写变体）导入被唯一约束拒绝；**登录路径无 DO 调用**（用 mock 断言） |
| R2/下载测试 | 从 R2 下载 audio-manifest + 音频包、校验和、断点续传、删除释放空间；游客态可下载 |
| 游客模式测试 | 免登录进入选书/学习/生词/下载；点评分弹出登录；登录后回到原句 |
| 截图测试 | 关键 screen 的 light/dark/大字体快照（Paparazzi/Roborazzi） |
| 真机 PoC | Redmi Note 8（Android 11 / API 30）+ 可选 Android 13/14：播放、录音、评分、后台播放、predictive back |
| 性能 | Compiler reports、重组次数、Baseline Profile、启动时间 |

---

## 7. 分阶段实施（预计 8–12 周，1 人）

| 阶段 | 周期 | 交付物 | 退出条件 |
|---|---|---|---|
| **P0 验证** | 1 周 | AAC 资源播放 PoC；**Android MediaRecorder Ogg/Opus（16 kHz/mono）真机录音 + 讯飞评分 PoC**；token 方案确认；R2 自定义域下载 PoC（含 **Cache Rule 边缘命中验证**） | 技术风险关闭 |
| **P1 骨架** | 1–2 周 | 多模块工程（**min SDK 29**）、Hilt、Navigation（选书→单元→课文三级 + predictive back）、主题、导出脚本（manifest+7A）、R2 上传脚本、Repository、DataStore（仅偏好）、BookAudioManager（R2 下载/缓存）、游客态入口 | 启动即游客进选书页，点 7A 下载后进入单元目录 |
| **P2 核心学习** | 2–3 周 | Study 四板块、显示控制、播放器、生词播放/默写、自动滚动；全程游客可用 | 网页核心功能等价且免登录 |
| **P3 跟读评分** | 2–3 周 | 录音、静音检测、评分 API、结果 UI；未登录点评分引导登录 | 真机端到端评分通过 |
| **P4 安全** | 1–2 周 | D1 users 表（`COLLATE NOCASE`）+ 批量导入工具、App 用户名密码登录换 token（**不查 DO**）、**WAF 速率规则配置（仅 `/api/app-login`）**、Origin 放行 | 老师可批量导入账号，大小写差异可登录，评分需登录，爆破被边缘拦截；网页端不变 |
| **P5 打磨发布** | 1–2 周 | 无障碍、性能（R8+Baseline Profile）、测试补全、签名 release | 通过测试清单，出内测包 |
| **后续** | 每本书 +1–2 周 | 新年级：源文件→导出→上传 R2（含 audio-manifest）→manifest 登记 | 选书页出现新书，游客可下载使用，**App 代码零改动** |

> 选书页、R2 按书下载与游客模式是首期 P1 必须做对的架构；其他年级内容本身属后续阶段。

---

## 8. 风险与待定事项

1. **录音格式（已降级）**：Opus/OGG 有 Android 10+ 原生支持，且本项目已用 WebM/Opus
   直连讯飞实测成功；P0 仍需用 **Android `MediaRecorder`** 真机确认 OGG 容器被讯飞接受。
   不使用 m4a/AAC，不做 Speex。
2. **音频版权（游客模式放大风险）**：网页 README 注明版权归出版社、仅教学使用；
   现在 R2 公共读 + 游客免登录下载意味着任何人都能取到音频，必须确认授权范围
   （至少限定域名/Referer 或接受公开可读的现实）。
3. **评分额度**：全站 500 次/天按网页课堂规模设；App 上线后需重估或按 token 分配。
4. **R2 免费额度**：10 GB-month / Class A 100 万 / Class B 1000 万（每月）——
   课堂规模远用不完；但不要误用 Infrequent Access（有取回费，且不适用免费额度）。
5. **`bookId` 是契约**：一旦发布不可改（R2 对象键、本地路径、缓存都依赖它），新增只能追加。
6. **离线评分不可行**：评分仍需联网 + 讯飞额度；"离线"仅指课文音频与本地服务。
7. **不保存任何学习进度**：游客与登录用户都不记录上次书/句子/评分历史，
   换设备或重装即丢失；UI 需明示（只保存显示偏好）。
8. **登录不做 DO 限流，依赖 WAF**：必须在 Cloudflare 后台配置速率规则，
   覆盖**新增的** `/api/app-login`（网页 `/api/login` 不在本计划内，保持原样）；
   否则该 App 登录接口对爆破敞开。阈值取 30 次/分钟以兼容机房共享出口 IP。
   评分限流仍用 DO（延迟对评分无感）。
9. **Compose 版本演进**：2026 年 Navigation 3 / Material 3 / Runtime 1.13+ 持续演进；
   本计划锁定架构原则，实现前核对稳定版。

---

## 9. 下一步（等你决定）

- [ ] 是否启动 P0（先做 **Android Ogg/Opus 真机录音** PoC）
- [ ] 音频版权与分发范围（含后续多年级批量授权）
- [x] **网页端不改造**：不复制网页源码、不改网页登录/接口/页面；仅从旧仓库导出内容数据
- [ ] App 后端 Worker 新增接口由谁实现（共享现有 Worker，网页接口保持不变）
- [ ] `bookId` 命名约定（默认 `7a`/`7b`/`8a`…）与 manifest 字段确认
- [x] **R2 域名（已定）**：用现有 `reading-audio.jorinedu.top` + `books/` 前缀，不用 `r2.dev`
- [x] **边缘缓存（已完成）**：Cache Rule `R2 books audio cache` 已部署并验证 GET 命中 HIT；
      Smart Tiered Cache 已 Active。后续上传仍需设置 `Content-Type: audio/mp4` 与长 `Cache-Control`
- [ ] **批量上传 1372 个 AAC 到 R2 + 生成 `books/manifest.json`**（S1）
- [ ] **WAF 速率规则由谁配置**（Cloudflare 后台，仅覆盖新增的 `/api/app-login`，
      30 次/分钟 / Block 10 分钟）
- [ ] **username 命名约定**（如学号 `20260101` / `g7a-01`）；已定大小写不敏感（NOCASE）
- [ ] **初始密码生成与线下分发方式**（脚本生成随机密码清单 vs 老师指定）
