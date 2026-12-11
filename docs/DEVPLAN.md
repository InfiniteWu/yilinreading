# yilinreading Android 开发计划（落地版 v2）

> 批准日期：2026-12-11。依据：`plan.md` + 本机/云端实测。
> 目标：把网页版（`suntone.jorinedu.top`，游客参考版 `reading.jorinedu.top`）的体验移植为
> Compose 原生 App，课文音频离线可用，网页端零改动。

## 0. 项目坐标

| 角色 | 位置 |
|---|---|
| App 仓库（本仓库） | `Repositories/yilinreading` |
| 课文/音频源（只读引用） | `Repositories/yilin-grade7A`（`data.js`、`phonemes.js`、`audio/`） |
| 游客版线上参考 | <https://reading.jorinedu.top> |
| 登录 + 评分部署 | <https://suntone.jorinedu.top> |
| 音频（R2 自定义域名） | <https://reading-audio.jorinedu.top> |

## 1. 结论先行

可行、无阻塞。数据/音频/云端现状与 `plan.md` 有 7 处偏差（含数据模型关键错误），已修正；
`minSdk 29` 由测试机满足（Redmi Note 8 / Android 11 / API 30）；S0–S3 不需要设备即可完成，
S4 录音/评分可直接在该机验证。

## 2. 现状核实（实测）

### 2.1 内容与音频

| 项 | 实测结果 |
|---|---|
| `data.js` 结构 | `{version:2, sections[4], units[8]}`；`units[].parts[46]`（part id 即音频目录名，如 `u1-welcome-a`）；每 part 有 `blocks[1](type=lines)` 与 `duration`；`lines[584]`（`en/cn/role/audio/start/end`） |
| **生词位置** | 在 **`units[].words`（396 条）**，不在 part 层；字段 `en/pos/cn/phonetic/example/audio/exampleAudio` |
| 音频引用 | 1372 个唯一路径 = 584 句 + 396 词 × 2；其中 4 条重复引用（u5 `sweet`、u7 `online` 在词表各重复一次） |
| 磁盘音频 | `audio/**` 1372 个 `.m4a`、34 MB（AAC-LC 48 kbps / mono / 24 kHz，见 `transcode.sh`），与引用一一对应，无缺失、无冗余 |
| `phonemes.js` | 584 个 key（仅行音频），key 形如 `audio/u1-welcome-a/01.mp3`；无孤儿 key；词音频没有音素表 |

### 2.2 云端

| 项 | 实测结果 |
|---|---|
| R2 | `books/` 下**只有 1 个 PoC 对象**：`books/7a/audio/u1-welcome-a/01.m4a`（200、`audio/mp4`、`max-age=31536000, immutable`、`cf-cache-status: HIT`）；`books/manifest.json`、`books/7a/content.json`、`audio-manifest.json` 及其余音频全部 404 → **音频尚未真正上传**；边缘缓存规则已验证生效 |
| Worker | `yilin-grade7A/src/worker.js` 690 行；路由仅 `/login`、`/api/login`、`/api/logout`、`/api/score` + 静态资源；**无 D1 绑定、无 `/api/app-login`** |
| 鉴权/限流 | Cookie `yl_auth`；DO `RateLimiter`：登录失败 10 次/小时/IP，评分 IP 200/天 + 全局 500/天（`worker.js:521-609`） |
| Origin | 仅当请求**带** `Origin` 且 host 不匹配才 403（`worker.js:651-658`）；原生 HTTP 客户端默认不带 Origin → 不会拦 App |
| 部署 | 本机 wrangler **未登录**（token 过期）且 `~/.config` 只读 → 部署/上传/D1 需在用户终端执行或提供 `CLOUDFLARE_API_TOKEN` |

### 2.3 设备与工具链

| 项 | 实测 | 影响 |
|---|---|---|
| **测试机** | **Redmi Note 8**（`94a559bf`）：Android 11 / **API 30** / arm64-v8a / 1080×2340@440dpi / 剩余 28 GB / MIUI 12.5 | 满足 `minSdk 29`；可做 S4 真机验证 |
| Opus 能力 | 系统存在 `c2.android.opus.encoder`（`audio/opus`），解码器齐全 | `MediaRecorder` + `OGG` 容器可行；S4 仍需断言输出格式 |
| 旧机 MI 6X | API 28 | `minSdk 29` 装不上，仅作低版本参考 |
| AGP 要求 | AGP 9.5.x：Gradle ≥ **9.6.0**、Build Tools 36.0.0、JDK 17 | 已装 build-tools 36/37、JDK 17 ✓ |
| AGP 9 变化 | 内置 Kotlin：**不要 apply `org.jetbrains.kotlin.android`**；用 `com.android.application` + `org.jetbrains.kotlin.plugin.compose` / `.serialization` | 直接决定 build 文件写法 |
| Gradle 缓存 | 只有 9.1.0 | 需下载 9.6.0（约 130 MB，`services.gradle.org` 可达） |
| 模拟器 | 无 AVD、无 emulator、无 `/dev/kvm` | 只用真机 |
| 沙箱 | `/`、`~`、`~/.gradle`、`~/.config` 只读；仓库目录可写；`/dev/bus/usb` 默认不可见 | 构建用 `GRADLE_USER_HOME=<repo>/.gradle-home`；`adb` 需一次性 `danger-full-access` 授权 |
| 依赖版本 | Compose BOM 2026.12.00（runtime 1.13.1 / M3 1.5.0）、Kotlin 2.5.0、AGP 9.5.3、Navigation 2.10.2、lifecycle 2.11.1、Media3 1.11.1、DataStore 1.3.0、Ktor 3.6.2、WorkManager 2.12.0 | 见 §6.2 |

### 2.4 对 `plan.md` 的 7 处修正

1. **生词在 unit 层**：§3.2 的 `Part`/`Unit` 模型缺 `words` → 改为 `Unit(no, title, titleCn, words, parts)`；`Part` 补 `duration`。
2. 词数 **396**（含 2 个重复词条）；音频唯一引用 **1372**。
3. **R2 实际上传量 = 1 个对象**，§3.3 已补现状说明，批量上传列入 S1。
4. **AGP 9 内置 Kotlin**：§2.4 改为"不 apply kotlin-android"。
5. **Origin 校验**只在带 Origin 时生效；`/api/score` 的 Cookie 门禁仍需为 Bearer 放行。
6. **导出脚本改 Node**：`phonemes.js` 不是合法 JSON，需 `node:vm` 求值。
7. **静音检测改 `getMaxAmplitude()` 轮询**：MediaRecorder 已占用麦克风，不能另开 AudioRecord。

## 3. 决策

### D1 设备与 minSdk —— 已定：`minSdk 29` + Redmi Note 8（API 30）
录音走原生 `MediaRecorder`（OPUS + OGG，16 kHz/mono，失败回退 48 kHz）。若将来必须支持
Android 9，再评估 `MediaCodec` + 手写 Ogg muxer（约 +1 周），本期不做。

### D2 依赖注入：手写 DI（已定）
Hilt 依赖 KSP，而 KSP 最新版与 Kotlin 2.5.0 尚未对齐（AGP 9.6 才解耦 KSP 版本）。
改用 `AppContainer` + `ViewModelProvider.Factory`，零注解处理、构建更快、测试用 fake。

### D3 书籍元数据来源：R2 权威 + assets 兜底（已定）
`books/manifest.json` 从 R2 拉取并缓存，APK 内置兜底 manifest（离线首启可见书单）；
`content.json`/`phonemes.json`/音频按需下载。否则"新增书籍零代码改动"不成立。

## 4. 目标与验收标准

**目标**：选书页（游客可用）→ 单元目录 → 课文/生词（点读、遮挡、字号、循环、默写）→
跟读录音与 AI 评分（需登录）；课文音频下载后完全离线；新增年级零代码改动；网页端不变。

**验收（可测）**
1. `./gradlew :app:assembleDebug` 通过；debug APK ≤ 20 MB（不含音频）；能装进 API 30 真机。
2. 7A 下载完成后飞行模式可用：46 parts / 584 句 / 396 词全部可点读、遮挡、循环、默写。
3. 评分端到端：真机录音 → `/api/score` → 结果 UI，P50 ≤ 5 s；错误文案与网页一致。
4. 游客可完成除评分外全部流程；点「AI智能分析」弹出登录，成功后回到原句。
5. `books/manifest.json` 可访问；1372 个音频对象 HEAD 全 200 且 `cf-cache-status: HIT`。
6. 模拟新增 `7b`：只改 `tools/books.json` + 重跑导出 + 上传，App 与 Worker 代码零改动。
7. 网页端回归：部署前后 `public/` 内容、Cookie 登录、`/api/score` 行为均不变。
8. 单元测试覆盖：manifest/content 解析、下载状态机、遮挡/循环状态机、静音检测、错误映射。

## 5. 数据契约

### 5.1 仓库布局

```
settings.gradle.kts / build.gradle.kts / gradle/libs.versions.toml
app/ core/{model,common,designsystem,data,network}/ media/ feature/{bookshelf,home,study,shadowing,login}/
tools/{books.json, export-content.mjs, verify-content.mjs, upload-audio.mjs, verify-r2.mjs, test/}
content/            # 导出产物，文本入 Git（约 400 KB）
audio/              # 保持 .gitignore（34 MB，版权）
docs/DEVPLAN.md
.gradle-home/       # gitignore，作为 GRADLE_USER_HOME
```

### 5.2 `content/manifest.json`

```json
{ "version": 1,
  "books": [{ "id": "7a", "grade": "7", "volume": "A",
    "title": "译林版初中英语 七年级上册", "edition": "译林版",
    "contentPath": "books/7a/content.json", "phonemesPath": "books/7a/phonemes.json",
    "audioManifest": "books/7a/audio-manifest.json",
    "audioBase": "https://reading-audio.jorinedu.top/books/7a/audio/",
    "contentVersion": 2, "audioBytes": 35651584, "cover": null }] }
```

### 5.3 `content/7a/content.json`

在 `data.js` 基础上：`units[].words` 原样保留、音频路径**去掉 `audio/` 前缀并改 `.m4a`**
（如 `u1-welcome-a/01.m4a`），`sections` 保留为元数据；`part` 保留 `duration`。
App 解析时相对 `audioBase` 拼绝对路径。

### 5.4 `content/7a/audio-manifest.json`

```json
{ "version": 1, "bookId": "7a", "files": [
  { "path": "u1-welcome-a/01.m4a", "size": 9289, "sha256": "…" } ] }
```

### 5.5 Kotlin 模型（`core:model`，全部 `@Immutable` + `val`）

```kotlin
data class Book(id, grade, volume, title, edition, contentPath, phonemesPath,
                audioManifest, audioBase, contentVersion, audioBytes, cover)
data class Section(id, name, en)
data class Unit(no, title, titleCn, words: List<Word>, parts: List<Part>)
data class Part(id, section, key, title, note, duration: Double, lines: List<Line>)
data class Line(en, cn, role, audio, start: Double, end: Double)
data class Word(en, pos, cn, phonetic, example, audio, exampleAudio)
```

### 5.6 失败模式

manifest 解析失败 → 用内置兜底并提示"书单更新失败"；单本书 content 失败 → 该卡片置灰可重试；
音频缺文件/校验失败 → 该句播放报错并自动重下；磁盘不足 → 明确文案 + 释放空间入口；
无网且无缓存 → 空态引导联网。

## 6. Android 工程

### 6.1 模块（12 个）

`:app`、`:core:model`、`:core:common`、`:core:designsystem`、`:core:data`、`:core:network`、
`:media`、`:feature:bookshelf`、`:feature:home`、`:feature:study`、`:feature:shadowing`、`:feature:login`。

### 6.2 版本锁定（`gradle/libs.versions.toml`）

| 组件 | 版本 |
|---|---|
| AGP / Gradle / JDK | **9.5.3** / **9.6.0**（wrapper）/ 17 |
| Kotlin（内置，靠插件对齐） | 2.5.0（`org.jetbrains.kotlin.plugin.compose`、`.serialization`） |
| Compose BOM / Material3 | 2026.12.00（runtime 1.13.1 → 可用 `computedStateOf`） |
| Navigation Compose | 2.10.2（typed routes，predictive back） |
| lifecycle-runtime-compose | 2.11.1（`collectAsStateWithLifecycle`） |
| activity-compose / core-ktx | 1.13.0 / 1.19.1 |
| Media3 | 1.11.1（exoplayer + session） |
| DataStore Preferences | 1.3.0 |
| WorkManager | 2.12.0（音频下载） |
| kotlinx-serialization / coroutines / Ktor | 1.13.0 / 1.11.0 / 3.6.2（client-okhttp） |
| 测试 | JUnit4 4.13.2、Turbine 1.2.1、Robolectric 4.18.1、androidx.test 1.3.0 / 1.7.0 |

`compileSdk = 37`（+ `compileSdkMinor = 1`）、`targetSdk = 36`、`minSdk = 29`。
**不申请 `org.jetbrains.kotlin.android`**。

> 为什么是 37.1：Compose 1.13.1 的 AAR 元数据要求 `minCompileSdk=37 + minCompileMinorSdk=1`，
> core 1.19.1 / M3 1.5.0 要求 `minCompileSdk=37`。构建机需安装
> `platforms;android-37.1`（`android sdk install "platforms;android-37.1"`）。
> 本仓库用 `local.properties` 的 `sdk.dir=.android-sdk` 指向一个仓库内本地 SDK（已 gitignore），
> 以绕开本机 `~/Android/Sdk` 只读的限制。

### 6.3 数据流

`UI(Compose) → ViewModel(UiState/Event) → Repository → { assets 兜底 manifest · R2(content/audio) · DataStore · Worker(score) }`。
UI 只收不可变状态、只发事件；`StateFlow` + `collectAsStateWithLifecycle`。

### 6.4 行为规格（网页 → App）

| 网页行为 | 依据 | App 实现 |
|---|---|---|
| 四板块 tab + part chip | `data.js.sections` / `part.section` | `TabRow` + `LazyRow` chips |
| 四种遮挡（对照/遮中文/遮英文/首字母） | `MASK_NAME`（index.html:380） | `enum` + `CompositionLocal` |
| 字号三档 / 中文开关 | 同上 | `CompositionLocal` + DataStore |
| 点句播放、播完停 | — | ExoPlayer `setMediaItem` + 单句播完回调 |
| 进度条 | `pos = line.start + currentTime`，`frac = pos / part.duration`；拖动按 `start` 选行 | 同公式（`computedStateOf` 节流） |
| 循环三态 | 关/整篇/单句 | `REPEAT_OFF/ALL/ONE` + 单句回调 |
| 生词「全部播放」0.6 s 间隔 | index.html | 顺序播 + 高亮 + `animateScrollToItem` |
| 默写 4 s 间隔 | `dictation.gap=4000` | `delay(4000)`，退出即停 |
| 跟读面板（原音/录音/我的/对比） | shadowing.js | `ModalBottomSheet` + 状态机 |
| 静音检测 | 峰值 ≥0.02、有效语音 ≥0.35 s、≤60 s（scoring.js:9-10） | 每 50 ms 读 `getMaxAmplitude()`，累计超阈值时长 |
| 评分错误文案 | `scoreErrorMessage` | 复用同一映射表 |

## 7. 后端契约变更（只加不改，网页端行为不变）

### 7.1 D1 表

```sql
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
  display_name TEXT, role TEXT NOT NULL DEFAULT 'student',
  salt TEXT NOT NULL, verifier TEXT NOT NULL,
  disabled INTEGER NOT NULL DEFAULT 0, token_version INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS idx_users_username ON users(username COLLATE NOCASE);
```

`verifier = base64url(HMAC-SHA256(AUTH_SECRET, salt + '|' + lower(trim(username)) + '|' + password))`
——**必须先归一化用户名**，否则 NOCASE 登录会算出不同校验值。

### 7.2 `POST /api/app-login`

请求 `{username, password}` → 200 `{token, expiresAt, user:{id,displayName,role}}`；
401 `invalid_credentials`；503 `login_not_configured`。Token =
`base64url(payload) + "." + hex(HMAC-SHA256(AUTH_SECRET, payload))`，payload 含 `uid/role/exp/v`，
TTL 30 天。登录路径**只查一次 D1 + 一次 HMAC，不查 DO**。

### 7.3 `/api/score` 兼容 Bearer

在 `worker.js:637` 的 Cookie 门禁前加 Bearer 分支：验签 + 查 `users.disabled` +
校验 `token_version`；Cookie 分支原样保留。Origin 校验保持"有 Origin 才校验"。

### 7.4 评分配额

DO 增加 `uid` 维度：全局 500/天 + 每 IP 200/天（不变）+ **每用户 100/天**（新增），超限 429。

### 7.5 边缘 WAF（已配置，2026-12-11）

只对新增 `/api/app-login` 限流，规则在 Cloudflare 后台配置：

- 匹配：`(http.host eq "suntone.jorinedu.top" and http.request.uri.path eq "/api/app-login")`
- 阈值：**5 次 / 10 秒（≈30 次/分钟），Block 10 秒**（免费版只支持这个粒度，与 30 次/分钟等效）
- 实测：连续第 6 次请求返回 `429`，10 秒后恢复 `401`；网页 `/api/login` 不受影响

### 7.6 部署与回滚

`wrangler.jsonc` 增加 `d1_databases` 绑定 + `migrations/`；发布前 `wrangler d1 execute --remote`
建表；worker 版本可回滚。导入工具 `tools/import-users.mjs`（CSV/TSV → salt+verifier），
支持增量、停用、重置密码，初始密码一次性清单。

## 8. 实施阶段

| 阶段 | 内容 | 依赖 | 估时 | 状态 |
|---|---|---|---|---|
| **S0 文档** | `docs/DEVPLAN.md`；修正 `plan.md`；README；`.gitignore` | 无 | 0.5 d | 完成 |
| **S1 数据管道** | `tools/books.json`、`export-content.mjs`、`verify-content.mjs`、`upload-audio.mjs`、`verify-r2.mjs`、`node --test` | 无 | 1.5 d | 完成（R2 上传待凭据） |
| **S2 骨架** | 多模块 + 版本目录；hello-world spike；主题；typed 导航；DataStore；Repositories；BookAudioManager + WorkManager；Bookshelf/Home | 真机可装 | 4 d | 完成 |
| **S3 学习页** | Study 四板块、遮挡/字号/生词、MediaSessionService + PlayerBar、自动滚动、默写 | S2 | 5 d | |
| **S4 跟读** | Recorder（OPUS/OGG 16 kHz mono）、静音检测、评分 API、结果 UI、登录引导 | 真机 + S6 | 4 d | |
| **S5 账号** | Login、token Keystore(AES-GCM) + DataStore、401 降级 | S6 | 2 d | |
| **S6 后端** | D1、导入脚本、`/api/app-login`、Bearer、DO per-user、WAF、部署手册 | wrangler 凭据 | 3 d | 完成（WAF 规则待配） |
| **S7 打磨** | 无障碍、Baseline Profile、R8、签名、真机矩阵、网页端回归 | 全部 | 3 d | 进行中 |

## 9. 测试矩阵

| 层 | 内容 |
|---|---|
| JVM 单测 | manifest/content 解析（golden 文件）、下载状态机、遮挡/循环/字号状态机、静音检测、错误映射、token 解析 |
| Robolectric/截图 | Bookshelf、Home、Study、评分结果（light/dark/大字体） |
| 真机（API 30） | 录音必须输出 Ogg/Opus、16 kHz、单声道；播放/暂停/循环/跳转/后台播放；评分 E2E；MIUI 电池优化下的长任务 |
| 数据管道 | 计数断言（46/584/396/1372）、路径前缀、`.mp3→.m4a`、新增书零代码 |
| 后端 | `node --test`：verifier 公式、大小写归一化、token 签发/验签/过期、Bearer 与 Cookie 双通道 |
| 手动 | 游客全流程、登录→评分→回原句、断网重下、磁盘满、网页端回归 |

## 10. 风险

1. **AGP 9.5.3 + 内置 Kotlin + Kotlin 2.5.0 组合**未在本机实测 → S2 首日 spike；失败则退 AGP 9.1.x + Gradle 9.1.0。
2. **wrangler 未登录 + HOME 只读** → 云端操作需用户执行或提供 token。
3. **WAF 免费名额**可能已被网页登录占用。
4. **MIUI 12.5 后台限制**：MediaSession/WorkManager 长任务可能被杀，需实测并引导电池白名单。
5. 讯飞额度与评分配额需按 App 上线重估。
6. 音频公开可读的版权风险（已接受）。
7. 教材名/版本元数据（"译林版 七年级上册"）需确认。

## 11. 假设

- 该机可长期用于开发调试；`bookId` 用 `7a`；包名 `top.jorinedu.yilinreading`；
  单开发者、暂不接 CI；网页端不做任何改动。

## 12. 执行顺序

1. S0：文档与 `plan.md` 修正。
2. S1：导出/校验/上传工具 + `content/` 产物。
3. S2：Gradle 骨架 spike（构建 + 装机）。
4. S2 其余：主题、导航、数据层、选书页/单元目录。
5. S6 后端等用户确认 wrangler 登录方式后启动。

## 13. 实现进度（2026-12-11）

**已完成**

- [x] R2：1372 个 AAC + 4 个元数据对象已上传，`verify-r2` 全 200；GET 验证 `cf-cache-status: HIT`
- [x] 构建环境：Gradle 9.6.0（华为云镜像预置）、AGP 9.5.3、内置 Kotlin 2.5.0、Compose BOM 2026.12.00
- [x] 构建环境：`compileSdk 37.1`（Compose 1.13.1 的 AAR 元数据要求），platform 37.1 装在 `.android-sdk/`
- [x] 工程：8 个模块（app / core:{model,common,network,data,designsystem} / feature:{bookshelf,home,study}）
- [x] 数据层：`ManifestRepository`（assets 兜底 → 缓存 → R2 刷新）、`BookContentRepository`（R2 下载 + 本地缓存）、`SettingsRepository`（DataStore 仅显示偏好）
- [x] UI：选书页（书卡片 + 刷新）、单元目录（8 个 Unit 卡片 + 返回）、课文占位页
- [x] 导航：typed routes（Bookshelf → Units(bookId) → Study(bookId, unitNo)），predictive back 已开启
- [x] 真机验证：Redmi Note 8 / Android 11 上安装启动，三级页面逐级点通；`content.json`（308 KB）已从 R2 缓存到 `files/books/7a/`

- [x] `BookAudioManager`：按 `audio-manifest.json` 并发（8）逐文件下载 + sha256 校验 + 按文件续传 + WorkManager 调度；`.ready` 标记记录 audioBytes，版本变化自动重下
- [x] 选书页下载状态/进度（`下载中 n/1372 · x%` → `已下载 ✓`），下载完成自动进入单元目录
- [x] 边缘缓存预热工具 `tools/warm-cache.mjs`（1372 个对象 138 s 跑完，之后学员端命中 HIT）
- [x] 真机实测：首次下载 1372 个文件 / 30.8 MB 约 6.5 分钟（8 并发、设备 WiFi）；重进书页秒开

**S3 已完成（2026-12-11）**

- [x] 四板块 TabRow + part chip 横滑；导入/阅读/综合 切换自动停播并复位
- [x] 遮挡四态（对照/遮中文/遮英文/首字母）+ 中文开关 + 三档字号，全部落 DataStore
- [x] 点句播放、上一句/下一句、整篇连播、循环三态（关/整篇/单句）、进度条按 `start/duration` 语义 seek
- [x] 高亮当前句 + `LaunchedEffect(currentLine)` 自动滚动到可视区
- [x] 正文可读性（CRAP/对比度）：英文 **18sp SemiBold + 近黑 `#101614`**，中文 14sp `#3B4A45`；
      遮英文不再用 12% 浅色文字，改为**等长圆点占位**（清晰可见、不泄露拼写）
- [x] 连续播放/循环时**句间插入 500 ms 停顿**（`INTER_SENTENCE_GAP_MS`），播放循环改由 ViewModel 驱动逐句播放
- [x] 播放栏改为通用符号：`◀◀` 上一句 / `▶`·`❚❚` 播放暂停 / `▶▶` 下一句；
      并修复「点暂停后按钮不翻转」——暂停时同步取消连播循环、复位 `sequenceActive`（此前协程仍在 await 本句结束）
- [x] 生词内联高亮 + 点击弹 `ModalBottomSheet`（音标/词性/释义/例句）
- [x] 生词板块：46 词列表、单条播放、全部播放 0.6 s 间隔、默写 4 s 间隔并遮蔽英文/音标/例句
- [x] 单测 `TextMaskTest`（首字母遮挡、字号、生词命中与后缀、空词表）5/5 通过

**S4 进行中（2026-12-11）**

- [x] 每句「跟读」入口 + `ShadowingSheet`（原音 / 录音 / 我的 / 对比播放）
- [x] `VoiceRecorder`：MediaRecorder Ogg/Opus 16 kHz 单声道（prepare 失败回退 48 kHz），`getMaxAmplitude()` 50 ms 轮询
- [x] 静音检测：峰值 ≥0.02 且有效语音 ≥0.35 s，不达标直接提示重录、不发请求
- [x] `RECORD_AUDIO` 运行时权限申请
- [x] `ScoreApi`：`POST /api/score?text=` + Bearer，结果解析（总分/四维/逐词/连读/爆破）与错误码映射
- [x] 结果 UI：总分、四维进度条、逐词 chip（按分数着色）、连读/爆破、学习建议（`adviceText` + 单测）
- [x] 播放态加固：播放协程无论成功/取消/超时都复位 `playing`，避免按钮卡死
- [x] **真实评分已端到端打通**：真机录一句 → 92 分（发音 91 / 流利 98 / 完整 100 / 节奏 96），逐词 chip 与建议正常
- [x] S6：D1 `yilin-auth` + `users` 表；`POST /api/app-login`（HMAC verifier、NOCASE、大小写/空格归一化、disabled 拦截）；`/api/score` Bearer 通道 + `disabled/token_version` 校验；DO 评分增加 `uid` 维度（默认 100 次/天）
- [x] 账号导入工具 `tools/seed-user.mjs`（生成本地验证值并写入远程 D1）
- [x] S5：登录页 + token 落 DataStore；选书页「登录/退出」；未登录点评分给出明确提示
- [x] `ScoreApiLiveTest`：用真实 token + Ogg 音频直连线上 worker，验证 Ktor 链路与解析（`plosion` 对象数组兼容）
- [x] WAF 速率规则已配置：`/api/app-login` 5 次/10 秒、Block 10 秒（免费版粒度），实测 429 生效
- [ ] Keystore 加密 token（当前明文 DataStore）
- [x] **新增书零代码验证**：导出脚本新增 `--config`，用临时 `7b` 配置跑通（manifest 出现 2 本书、`books/7a` 与 `books/7b` 路径/audioBase 各自独立）；
      `core:data` 增加多书书单解析单测（2 本、未知字段兼容）
- [x] **提交并推送**：`yilinreading@112e849`（main）、共享 Worker 仓库 `yilin-grade7A@847e0fd`（suntone）
- [ ] 首启空态与网络错误态细化
- [ ] 单元测试：ManifestRepository / BookContentRepository / BookAudioManager（fake ContentApi）

**S7 进行中（2026-12-11）**

- [x] token 改 **Android Keystore AES/GCM 加密**后再写 DataStore（真机核对：只有 `enc:iv:ciphertext`，无明文 JWT）
- [x] R8 + 资源压缩 release 构建通过：**4.6 MB**（目标 ≤20 MB，远低于）
- [x] WAF 规则实测（5 次/10 秒、Block 10 秒；第 6 次 429，10 秒后恢复）
- [x] **离线验收**（飞行模式）：选书（缓存书单）→ 单元目录（缓存 content.json）→ 点读/遮挡/字号 → 生词全部播放/默写 全部可用；
      书单刷新失败时的红色原始报错改为中性「离线：未能刷新书单，正在使用本地缓存」
- [x] **签名 release**：keystore 在仓库外 `~/.yilinreading/release.keystore`（密码在 `release.properties`，均 0600、不入 Git）；
      `app-release.apk` **4.6 MB**，`apksigner verify` 通过（证书 SHA-256 `29fa24c2…`）；debug 也改用同证书，便于覆盖安装
- [x] 选书页底部品牌页脚：`Powered by JorinEducation`（主色强调，弱化辅助文字）
- [x] **无障碍**：播放条（播放/暂停、上一句、下一句、循环模式）与顶栏（中文、遮挡、字号）、生词播放、登录/刷新按钮补 `contentDescription`；
      `uiautomator dump` 已核对读屏标签生效
- [x] **网页端回归**：`GET /`→302、`/login`→200、`/data.js`→302（门禁）、`POST /api/score` 无凭证→401、`/api/app-login`→200；
      `git diff` 中 `handleLogin`/`hasValidAuth`/`signAuth`/`/api/login` 均未改动（删除行仅为限流表列与门禁条件替换）
- [x] **后台播放：评估后不做**——App 使用场景是前台活跃（课堂点读/跟读），``MediaSessionService`` 从范围移除
- [x] 签名 release：`app-release.apk` 4.6 MB，`apksigner` 校验通过；debug 同证书便于覆盖安装
- [ ] Baseline Profile（可选，视启动/滚动性能需求再定）
- [ ] 无障碍（contentDescription/48dp/动态字体）、真机矩阵
- [ ] 网页端回归清单（登录、评分、页面）

**已知偏差**

- debug APK 33 MB（含 Compose 调试工具与未压缩资源），Release + R8 后再核对 §4 的 ≤20 MB 目标。
- 下载耗时对 TTFB 敏感：边缘缓存冷启动时单文件 1–3 s，预热后 ~0.25 s；`tools/warm-cache.mjs` 建议每次上传音频后跑一次。
- 播放器暂时是应用级前台 ExoPlayer（`AudioPlayerController`），**MediaSessionService/后台播放/通知控件留到 S7**；接口已隔离，替换成本低。
- 本机 `~/Android/Sdk` 只读，构建使用仓库内 `.android-sdk/`（`local.properties` 指向，已 gitignore）；
  正常开发机应直接 `android sdk install "platforms;android-37.1"`。
