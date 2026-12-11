# <img src="docs/icon/icon.svg" width="72" alt="icon"> yilinreading

译林初中英语跟读系统的 **Android 版**（Jetpack Compose）。

网页版在 `../yilin-grade7A`（游客参考版 <https://reading.jorinedu.top>），本仓库只做 App，
不复制、不改动网页源码；课文/生词/音素等文本从网页版仓库**构建期导出**。

## 当前状态

- 设计文档：`plan.md`（原始方案）与 [`docs/DEVPLAN.md`](docs/DEVPLAN.md)（落地版，含实测修正与进度）。
- 数据管道：`tools/` 下导出/校验/上传脚本，产物在 `content/`（文本入 Git）。
- 音频：`audio/`（1372 个 AAC，34 MB，版权归出版社，**不入 Git**）；已全部上传 R2 并通过校验。
- Android 工程：8 个模块，`minSdk 29`、`compileSdk 37.1`，目标机 Redmi Note 8（Android 11 / API 30）。
- 已实现：选书页（含下载状态/进度）、单元目录、typed 导航；课文正文按需下载缓存；
  音频按 `audio-manifest.json` 并发下载（sha256 校验 + 按文件续传 + WorkManager 调度）。
- 已实现：课文页四板块、遮挡四态、字号/中文开关、生词内联高亮与释义弹层、
  整篇连播（句间 0.5 s 停顿）/循环/进度条、自动滚动、生词「全部播放」与「默写」
  （播放器为前台 ExoPlayer，底部 `◀◀ / ▶❚❚ / ▶▶`）。
- 已实现：跟读（录音/回放/对比/静音检测）+ 登录 + AI 评分（讯飞 SUNTONE，真机实测 92 分）。
- 安全与体积：登录 token 经 Android Keystore AES/GCM 加密后落盘；Release（R8 + 资源压缩）约 **4.6 MB**。

## 图标

![icon](docs/icon/icon-512.png)

设计稿见 `docs/icon/icon.svg`（自适应图标前景 `icon-foreground.svg`）。

## 界面

| 选书 | 登录 | 跟读评分 | 课文（对照） |
|---|---|---|---|
| ![选书](docs/screenshots/bookshelf_logged_in.png) | ![登录](docs/screenshots/login_screen.png) | ![评分](docs/screenshots/score_result.png) | ![课文](docs/screenshots/study_contrast.png) |

| 下载中 | 单元目录 | 首字母遮挡 |
|---|---|---|
| ![下载](docs/screenshots/download.png) | ![单元目录](docs/screenshots/home.png) | ![首字母](docs/screenshots/study_first_letter.png) |

| 遮英文（圆点占位） | 生词释义 | 生词默写 | 跟读面板 |
|---|---|---|---|
| ![遮英文](docs/screenshots/hide_en_dots.png) | ![生词](docs/screenshots/word_sheet4.png) | ![默写](docs/screenshots/dictation.png) | ![跟读](docs/screenshots/shadowing_sheet.png) |

## 用法

```bash
# 1) 从网页版仓库导出内容（生成 content/manifest.json 等）
node tools/export-content.mjs

# 2) 校验产物与音频（计数、路径、sha256）
node tools/verify-content.mjs

# 3) 单测（自动发现 tools/test/*.test.mjs）
node --test

# 4) 上传到 R2（需要 wrangler 登录或 CLOUDFLARE_API_TOKEN）
node tools/upload-audio.mjs --dry-run    # 先看要传什么
node tools/upload-audio.mjs --meta       # 书单 + content/phonemes/audio-manifest
node tools/upload-audio.mjs              # 1372 个音频

# 5) 预热边缘缓存并校验（上传后建议跑一次 warm-cache）
node tools/warm-cache.mjs
node tools/verify-r2.mjs

# 6) 构建 App（沙箱内 HOME 只读，必须重定向 GRADLE_USER_HOME）
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> Gradle 发行包默认从 GitHub 下载，国内网络容易超时；可先用镜像下载
> <https://repo.huaweicloud.com/gradle/gradle-9.6.0-bin.zip>，解压到
> `.gradle-home/wrapper/dists/gradle-9.6.0-bin/<hash>/` 并补一个 `.ok` 文件即可离线使用。

## 目录

| 路径 | 说明 |
|---|---|
| `docs/DEVPLAN.md` | 落地版开发计划（阶段、契约、验收） |
| `plan.md` | 原始设计方案（已按实测修正 7 处） |
| `tools/` | 内容导出、R2 上传与校验脚本 |
| `content/` | 构建产物：`manifest.json`、`<bookId>/content.json`、`phonemes.json`、`audio-manifest.json` |
| `audio/` | 转码后的 AAC 资源（gitignore） |
| `app/ core/ media/ feature/` | Android 多模块工程 |

## 版权

课文与音频版权归出版方所有，仅用于师生教学，请勿出售牟利。
