<p align="center">
  <img src="docs/icon/icon-512.png" width="96" alt="yilinreading icon">
</p>

<h1 align="center">yilinreading · 译林初中英语跟读</h1>

<p align="center">
  面向课堂的英语课文<strong>点读 / 跟读 / 智能评测</strong> Android App<br>
  内容对应译林版初中英语教材 · 课文音频离线可用
</p>

---

## 简介

`yilinreading` 把教材课文做成可直接在平板上使用的学习工具：点一句听一句，遮住中文背英文，跟读后由讯飞 SUNTONE 给出逐词评分。课文音频按书下载到设备，下载完成后**完全离线**也能点读、跟读、回放。

网页版见 [yilin-grade7A](https://github.com/InfiniteWu/yilin-grade7A)。

## 功能

### 课文点读

- 选书 → 单元 → 课文三级导航，覆盖「导入 / 阅读 / 综合 / 生词」四个板块
- 点句播放、上一句/下一句、整篇连播（句与句之间 0.5 s 停顿）、循环三态、进度条跳转
- 四种显示模式：对照 / 遮中文 / 遮英文 / 首字母；中文开关、三档字号
- 句子里的生词自动高亮，点按查看音标、词性、释义与例句
- 生词板块：全部播放（自动高亮滚动）与默写（每词间隔 4 秒）

### 跟读与评测

- 每句跟读面板：原音 / 录音 / 我的 / 对比播放
- 本地静音检测（峰值 ≥0.02 且有效语音 ≥0.35 s），不达标直接提示重录、不消耗评测额度
- 16 kHz PCM 录音 + 峰值归一化增益，手机与平板音量一致
- AI 智能分析：总分、发音 / 流利度 / 完整度 / 节奏、逐词得分、连读与爆破提示、学习建议

### 离线与账号

- 音频按书下载：断点续传、sha256 校验、可删除释放空间；下载后飞行模式可用
- 游客可完成除评测外全部功能；「AI 智能分析」需要老师分配的账号登录
- 不记录学习进度，仅保存显示偏好；登录凭证经 Android Keystore 加密

## 界面

| 选书 | 单元目录 | 课文（对照） |
|---|---|---|
| ![选书](docs/screenshots/bookshelf_logged_in.png) | ![单元目录](docs/screenshots/home.png) | ![课文](docs/screenshots/study_contrast.png) |

| 首字母遮挡 | 遮英文 | 生词释义 |
|---|---|---|
| ![首字母](docs/screenshots/study_first_letter.png) | ![遮英文](docs/screenshots/hide_en_dots.png) | ![生词](docs/screenshots/word_sheet4.png) |

| 生词默写 | 跟读面板 | 评分结果 |
|---|---|---|
| ![默写](docs/screenshots/dictation.png) | ![跟读](docs/screenshots/shadowing_sheet.png) | ![评分](docs/screenshots/score_result.png) |

## 内容规模（七年级上册）

| 项 | 数量 |
|---|---|
| 单元 | 8 |
| 课文/对话 | 46 |
| 句子 | 584 |
| 生词 | 396 |
| 音频文件 | 1372（约 31 MB，AAC 48 kbps 单声道） |

课文文本与音素表由网页版构建期导出；音频经对象存储 + 边缘缓存分发，按书下载到设备。

## 技术栈

- **UI**：Jetpack Compose + Material 3，typed navigation，单 Activity
- **播放**：Media3 ExoPlayer（本地文件，逐句播放 + 句间停顿）
- **录音**：AudioRecord 16 kHz PCM + 归一化增益
- **网络**：Ktor Client（书单/内容/评分）
- **存储**：DataStore（显示偏好）、Android Keystore（token 加密）、WorkManager（音频下载）
- **评测**：讯飞 SUNTONE 英文评测（经 Cloudflare Worker 代理签名）
- **架构**：多模块（`app` / `core:*` / `feature:*` / `media`），单向数据流 + 手写依赖注入

## 下载与安装

1. 在 [Releases](https://github.com/InfiniteWu/yilinreading/releases) 下载最新 APK
2. 允许「安装未知来源应用」后安装
3. 首次打开进入选书页，点书下载音频包（约 31 MB），完成后即可离线使用
4. 需要 AI 评测时，用老师分配的账号登录

系统要求：**Android 10（API 29）及以上**。

## 隐私

- App 不收集账号密码以外的个人信息，不上传通讯录、位置等数据
- 录音仅在点击「AI 智能分析」时上传用于评分，不作其他用途
- 不记录学习进度、历史成绩；卸载或换设备后不保留
- 登录凭证加密存储在本机，退出登录即清除

## 版权

教材文本与音频版权归出版方所有，本项目仅用于师生课堂教学，**请勿用于商业用途或二次分发**。仓库不包含音频文件。

## 许可

[MIT License](LICENSE)
