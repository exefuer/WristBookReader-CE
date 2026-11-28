<p align="center">
  <b>一款运行在 Wear OS 智能手表上的轻量级电子书阅读器</b><br/>
  支持 TXT 与 EPUB 格式 · 纯 Kotlin + Jetpack Compose 打造
</p>

---

## 简介

**腕上小纸条CE版** 是一个面向 Wear OS（Android 手表）的独立电子书阅读应用。专为小屏圆形/方形手表的交互而设计，它不仅支持本地 TXT 文本的极速分段加载，还新增了 **EPUB 格式的解析与排版适配**（支持封面提取与缓存）。内置书架管理、章节识别、进度精确恢复、高度自定义的排版设置以及局域网文件传输功能。所有数据与解析均在手表本地运行，无需联网。

## 功能特性

- **多格式与封面解析**：支持读取 TXT 纯文本及 **EPUB 电子书**格式。自动解析 EPUB 元数据与封面，并持久化至 `CoverCache`。
- **独立详情页**：点击书籍进入 `BookOpenActivity`，提供沉浸式的封面预览与详情展示。
- **书架与章节**：自动识别 TXT 中的「第X卷」「第X章」，书架卡片直观展示“上次读到：第X章”；点击直接跳转上次阅读章节，或进入目录选择。
- **桌面小部件**：内置 `BookshelfWidgetService`，无需打开应用即可在手表桌面快速预览书架或继续阅读。
- **像素级进度恢复**：以段落和偏移量精确记录阅读位置，采用每秒落盘与 `ON_PAUSE` 兜底机制，即使杀后台也能精准恢复到最后阅读的那一行。
- **沉浸式排版**：
  - **字号联动**：修改字号时自动按比例适配**水平字距**与**垂直行间距**，保证大字号不拥挤。
  - **MD3 配色**：提供多套 Wear OS 推荐色系，全局按钮、卡片、边缘进度条跟随变色。
  - **背景与字体**：内置纯黑/纯白等预设，支持衬线、无衬线、等宽字体。
- **隐私保护**：支持“触摸隐藏文字”、“启动时隐藏文字”以及“隐藏时显示时间”，在公共场合保护阅读隐私。
- **表冠与边缘交互**：完美适配 Wear OS 表冠滚动；屏幕最外围绘制圆弧进度条（`CircularProgressIndicator`），底部无遮挡。
- **局域网文件传输**：内置 NanoHTTPD 服务器，电脑扫码即可通过网页向手表上传文件（支持中文文件名），直接保存至 Download 目录。
- **高级文件管理**：支持通过 **Whizuku/Shizuku** 获取系统级 Shell 权限，突破 Wear OS 4+ 的文件访问限制。

## 技术栈

| 类别 | 说明 |
| --- | --- |
| 语言 | Kotlin |
| UI | Jetpack Compose（Wear OS Compose Material 3） |
| 架构 | 单 Activity + 多 Screen（Compose） + 数据层 Store |
| 构建 | Gradle Kotlin DSL，AGP 8.x |
| 最低/目标 SDK | minSdk 26 / targetSdk 34（适配现代 API） |
| 关键依赖 | NanoHTTPD（本地服务器）、ZXing（二维码生成）、Shizuku API（权限管理） |
| 形态 | 独立 Wear OS 应用（`wearable.standalone = true`） |

## 项目结构

```text
app/src/main/java/com/exefuer/textreader/
├── presentation/            # 所有 Compose 界面与交互
│   ├── MainActivity.kt      # 阅读主界面（滚动恢复、圆弧进度条、隐藏遮罩）
│   ├── MenuActivity.kt      # 主菜单
│   ├── BookshelfActivity.kt # 书架列表界面
│   ├── BookOpenActivity.kt  # 书籍封面与详情预览界面
│   ├── BookActivity.kt      # 目录（章节列表）
│   ├── FilesActivity.kt     # 文件选择器
│   ├── DisplaySettingsActivity.kt # 显示设置（字体、颜色、字号）
│   ├── PreferencesActivity.kt     # 偏好设置（防偷窥、隐藏时间）
│   ├── FileTransferActivity.kt    # 文件传输（二维码页面）
│   └── theme/               # 颜色方案与全局主题
├── data/                    # 数据与逻辑层
│   ├── Book.kt              # 书籍数据模型
│   ├── BookRepository.kt    # 书架数据持久化
│   ├── ChapterParser.kt     # TXT 正则章节解析
│   ├── CoverCache.kt        # EPUB 封面缓存管理
│   ├── EpubParser.kt        # EPUB 格式解析器
│   ├── DisplaySettingsStore.kt / PreferencesStore.kt # 设置持久化
│   ├── ReadingStateStore.kt # 阅读进度存储（同步落盘）
│   ├── FileTransferServer.kt# 局域网 HTTP 上传服务器
│   └── ShizukuHelper.kt     # Shizuku/Whizuku 权限申请与执行
├── tile/                    # Wear OS 磁贴
│   └── MainTileService.kt
├── widget/                  # Wear OS 桌面小部件
│   └── BookshelfWidgetService.kt
└── complication/            # Wear OS 表盘复杂功能
    └── MainComplicationService.kt

app/src/main/
├── assets/upload.html       # 网页端上传文件 UI
└── res/drawable/            # 专属定制的 UI 图标 (book_shelf, file_open, etc.)
