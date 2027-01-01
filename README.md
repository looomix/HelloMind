<div align="center">
  <img src="docs/banner.png" alt="HelloMind banner" width="860" />
  <br/>
  <br/>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-F2422A" alt="License: Apache-2.0" /></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%C2%B7%20Android%20%C2%B7%20macOS%20%C2%B7%20Linux-FF8A2B" alt="Platforms" />
  <img src="https://img.shields.io/badge/Kotlin%20Multiplatform-2.5.0-FF5E2B" alt="Kotlin Multiplatform" />
  <img src="https://img.shields.io/badge/Compose%20Multiplatform-1.11.1-14B8A6" alt="Compose Multiplatform" />
</div>

# HelloMind

**HelloMind 是一款开源、免费、完全离线的思维导图软件。** 它用一套 Kotlin 代码同时构建 Windows 桌面端与 Android 端，布局引擎、渲染与文件编解码全部自研，不依赖任何第三方思维导图 SDK；没有账号体系、没有广告、没有任何网络请求，你的导图只属于你自己。

> 当前版本：`v0.1.5`（缩放预设与适应选中分支、小地图、右键框选缩放、视图历史、拖拽打开、最近文件、快捷键面板、深浅界面快切、鼠标滚轮缩放、自绘品牌文件选择器、10 种界面语言）· 协议：Apache-2.0

## 界面预览

| 首页 | 编辑器 |
| :---: | :---: |
| ![首页](docs/screens/home.png) | ![编辑器](docs/screens/editor.png) |

| 模板中心（55 套内置模板） | 更多结构（时间轴 / 鱼骨图 / 树形表格 等） |
| :---: | :---: |
| ![模板中心](docs/screens/templates.png) | ![其他结构](docs/screens/structures.png) |

## 功能特性

### 一、结构与布局（自研引擎）

| 结构 | 说明 |
| --- | --- |
| 思维导图 | 中心主题向左右两侧发散，经典辐射布局 |
| 逻辑图（右 / 左） | 从左到右或从右到左的单向树 |
| 组织架构图 | 自上而下的层级布局 |
| 树形表格 | 行列对齐的表格型思维导图 |
| 时间轴 | 水平轴 + 上下交错的里程碑节点 |
| 鱼骨图 | 因果分析专用，主骨 + 大骨 + 小骨 |
| 括号图 | 用大括号呈现整体与部分的拆解关系 |

8 种结构可一键切换，自动重新布局并适应画布。

### 二、视觉与主题

- **24 套内置主题**：极光、海洋、森林、落日、樱语、糖果、纸墨、极简、午夜、霓虹、星河、薄荷、摩卡、晨雾、柠檬、珊瑚、深海、苔藓、书卷、复古、紫罗兰、极昼、石墨、晨曦（含 5 套深色主题，工具栏自动切换深色外观）。
- **6 组快速样式**：主题强调、柔和底色、暖色卡片、冷色卡片、极简留白、重点警示；节点仍可自定义字号、加粗、文字色、填充色，或一键"恢复默认样式"。

### 三、编辑能力

- 无限层级的主题：`Tab` 添加子主题、`Enter` 添加同级主题、`F2` 重命名、双击直接编辑；画布上右键主题可打开快捷菜单。
- **可收起的双侧面板**：大纲视图与属性面板都可以点标题栏按钮、拖拽分隔条调整宽度（分隔条 hover 显示握点，双击复位）、顶栏「大纲 / 属性」按钮或 `Alt+1` / `Alt+2` 收起；隐藏后画布左右边缘会出现加大的高对比展开把手，一点即可展开。`F9` 一键进入专注模式，也可点击顶部提示条或按 `Esc` 退出；面板开合、宽度与上次导出格式会被记住，下次启动自动还原；窄窗口下自动收起属性面板，并可在提示条中一键恢复，拉宽窗口后也会自动恢复。
- **大纲视图**：随画布实时同步，点击定位；▶/▼ 拥有独立的大点击热区，「全折 / 全展」一键处理并可撤销，无可折叠分支时按钮禁用并说明原因；双击行内就地重命名（`Enter` 完成、`Esc` 取消）；空导图显示添加引导，选中项有强调条并自动滚入视野，缩进最多 12 层，悬停显示完整标题。
- **属性面板**：未选中主题时显示明确的操作引导；所选主题的编辑项置于最前，切换主题时自动回到顶部（正在编辑备注或链接时不强制滚动）；「结构」「主题」默认折叠成一行摘要，点击展开；颜色块和标记均有选中态与提示，标签悬停变红提示删除且删除后可在提示条撤销；链接可直接打开，任务进度支持滑块和 ±10% 微调；底部一行提供上移 / 下移（首项、末项、中心主题均有对应提示）、折叠分支、外框、概括、恢复默认样式。
- **搜索**：`Ctrl+F` 聚焦并全选搜索框，输入即高亮命中，框内显示命中数（跳转后显示「当前 / 总数」），`Enter` / `Shift+Enter` 或 `F3` / `Shift+F3` 上下跳转并平滑居中，`Esc` 先清空搜索、再取消选择或退出专注模式。
- **标题区保存状态**：未保存显示可点击的红色「● 未保存」胶囊（等价于 `Ctrl+S`），保存后显示「已保存 HH:mm」；悬停标题可看到目标文件名与保存快捷键提示。删除主题、移除标签等操作后的提示条直接提供「撤销」动作。
- **撤销 / 重做**（120 步历史，输入类操作自动合并）。
- 主题附加信息：**备注、标签、64 种标记表情（优先级 / 进度 / 表情 / 箭头 / 旗帜 / 星标 / 符号 / 资源 8 组，互斥组自动替换）、超链接、任务（进度条 + 优先级）、折叠 / 展开、上移 / 下移**。
- **外框（Boundary）** 与 **概要（Summary）**：为所选主题添加/移除外框，或为其子主题生成概括区域。
- **联系线（Relationship）**：渲染并保留 `.hmm` / `.xmind` 文件中已有的主题关联连线（含标签），保存与导出时一并写出。
- 自动适配画布、鼠标滚轮直接缩放（以指针为中心，`Ctrl+滚轮` 同样可用；`Shift+滚轮` 水平平移；触控板双指滑动平移、双指捏合缩放；拖拽平移时显示手型光标）；缩放条与快捷按钮在鼠标静止后仅轻微淡出，移动即恢复，缩放到达上下限后按钮禁用并提示；缩放比例可展开 50%–200% 预设，并支持一键 100% / 适应画布 / 适应选中分支；右上角小地图支持点击或拖动快速定位；中键拖拽平移，右键空白处拖拽框选区域缩放，鼠标侧键、`Alt+←/→` 或缩放条上的 `←` / `→` 按钮可在视图历史中后退 / 前进；右键菜单会自动避免超出窗口，中心主题等不可执行操作会说明原因；底栏会显示「回到导图」以找回移出视野的导图。
- **快捷操作增强**：按 `?` 或 `F1` 打开快捷键与鼠标手势面板；工具栏按「历史 / 文件 / 面板 / 其他」分组并带图标与更醒目的悬停态；首页显示「最近打开」卡片并记住上次使用的目录；可将 `.hmm` / `.xmind` / `.md` / `.opml` / `.mm` 文件直接拖进桌面窗口打开；`Ctrl+Shift+D` 或顶栏按钮可快速切换浅色 / 深色界面（默认跟随导图主题，偏好会被记住）。
- **导出菜单**按「图片 / 文档 / 思维导图」分组，标记上次使用的格式；`Ctrl+Shift+E` 可直接重复上次导出。
- **模板、对话框与异常恢复**：模板卡片悬停放大预览，双击或点击「使用此模板」才会应用；模板中心 2.0 支持左侧分类与最近使用 / 收藏计数、关键字搜索、示例 / 空白筛选、收藏心形按钮、实时预览与空结果一键重置，首页展示 6 套精选模板；收藏与最近使用仅保存在本机。重命名、未保存确认、崩溃恢复弹窗支持自动聚焦与 `Enter` / `Esc` 键盘操作，恢复弹窗点击外部或按 `Esc` 不会丢弃内容。损坏的崩溃快照或偏好文件会隔离为 `.corrupt-时间戳` 备份，不会反复阻塞启动；导入失败时保留当前导图，保存继续使用临时文件原子替换。

### 四、模板（55 套）

- **47 套示例模板**：覆盖入门、学习、工作、分析、生活、创意、知识管理七大分类 —— 既有会议纪要、项目计划、读书笔记、SWOT、头脑风暴、学习计划、旅行规划、季度 OKR、周计划、鱼骨图、产品架构拆解、方案决策与欢迎导图，也新增康奈尔笔记、考试复习、错题分析、论文提纲、周报月报、项目复盘、需求评审、发布检查单、述职报告、招聘面试、工作交接、5W2H、六顶思考帽、波特五力、风险矩阵、用户旅程、月度计划、搬家清单、购物清单、健身计划、习惯打卡、菜谱、故事大纲、人物设定、世界观、产品创意、活动策划、个人知识库、主题阅读、术语卡、学习路径、问题解决与决策记录。
- **8 套结构空白模板**：思维导图、逻辑图（右 / 左）、组织架构图、树型表格、时间轴、鱼骨图、括号图，每套带 3 个可直接填写的分支，并按该结构自动适配布局。
- 模板信息全部使用本地语义化文案并支持 10 种语言实时切换，不包含任何第三方专有素材。

### 五、文件格式与互操作

| 格式 | 导入 | 导出 | 说明 |
| --- | :---: | :---: | --- |
| `.hmm`（HelloMind） | ✅ | ✅ | 自有开放格式：ZIP 容器，内含 `document.json`（数据模型）+ `meta.json`（元信息：应用名、格式版本、标题），人类可读、易于版本管理 |
| `.xmind`（XMind 2020+ / content.json） | ✅ | ✅ | 结构、主题树、备注、标签、标记、超链接、样式、任务、联系线双向互通（XMind 8 的 `content.xml` 暂不支持导入） |
| `.md` / `.txt`（Markdown 大纲） | ✅ | ✅ | 标题 + 缩进列表 + 引用块备注 |
| `.opml` | ✅ | ✅ | 通用大纲格式（幕布、WorkFlowy、OmniOutliner 等可用） |
| `.mm`（FreeMind） | ✅ | ✅ | 经典开源思维导图格式 |
| `PNG` / `JPEG` | — | ✅ | 2x 高清位图导出（也用于图片分享） |
| `SVG` | — | ✅ | 纯矢量导出，可无损放大或二次设计 |
| `PDF` | — | ✅ | 适合打印与归档的单页文档 |

> 导入时按扩展名分发，并对内容做嗅探：把任意受支持的文件"打开"或"导入"，HelloMind 会自动识别格式。

### 六、平台与设计

- **一套代码，两端运行**：`commonMain` 承载模型、布局、渲染、编解码与全部界面；桌面端使用与主界面同源的自绘品牌风格文件选择器，Android 端使用系统文件选择器（SAF），无需存储权限。
- **完全离线**：Android 端不声明 `INTERNET` 权限，桌面端不发起任何网络请求。
- **10 种界面语言**：简体中文、繁體中文、English、한국어、日本語、Русский、Deutsch、Français、Español、العربية；首次启动跟随系统语言，首页顶栏「语言」或在编辑器「更多 → 切换语言…」里可随时切换并即时生效，选择会被记住。Windows 安装包启动后先选择语言再进入安装向导，并把所选语言同步给 HelloMind；安装/卸载向导文案随语言切换。
- **自研渲染**：基于 Compose Canvas 直接绘制节点、曲线、点阵背景、外框、概要、联系线，同一套绘制代码复用于画布、模板缩略图与图片 / PDF 导出。
- **LOGO 与品牌**：暖橙 → 珊瑚红渐变圆角图标内嵌原创 HM 字母组合（H 横梁与 M 双峰融合为思维导图分叉，末端带节点圆点），字标 `HelloMind` 采用珊瑚红 → 橙色渐变；README 横幅、Android / Windows 应用图标、安装器图标、应用内标识与 `docs/logo.svg` 均由同一品牌视觉体系生成。

## 下载与安装

前往 [Releases](../../releases) 下载最新构建：

| 平台 | 文件 | 说明 |
| --- | --- | --- |
| Windows 10/11 x64 | `HelloMind-Setup-<version>-win-x64.exe` | 与 HelloMind 界面同源的全新安装/卸载向导（浅色纸感背景、暖橙 → 珊瑚红品牌色）：可自选目录、开始菜单与桌面快捷方式，登记到系统「设置 → 应用」；安装时自动将 `.hmm` / `.hmind` / `.xmind` / `.md` / `.markdown` / `.txt` / `.opml` / `.mm` / `.json` 设为 HelloMind 默认打开方式（`HKCU`，无需管理员权限），可覆盖升级，并会自动迁移 0.1.0 / 0.1.1 旧版 MSI 安装 |
| Windows 10/11 x64 | `HelloMind-Windows-x64.zip` | 免安装绿色版，解压后运行 `HelloMind.exe` |
| Android 8.0+（API 26+） | `HelloMind-android-release.apk` | 正式版 APK |
| Android 8.0+（API 26+） | `HelloMind-android-debug.apk` | 调试版 APK |

> 卸载时可在 Windows「设置 → 应用」或开始菜单中找到 HelloMind。默认会移除程序文件、快捷方式、文件关联与卸载登记，保留 `%USERPROFILE%\.hellomind` 中的设置与恢复记录；如需彻底清理，可在卸载向导中勾选「同时删除设置与恢复记录」。

也可以直接使用 GitHub Actions 的构建产物（每次推送 `main` 自动产出；推送 `v*` 标签自动发布 Release）。

## 快捷键（桌面端）

| 快捷键 | 作用 |
| --- | --- |
| `Tab` | 为所选主题添加子主题 |
| `Enter` | 添加同级主题（选中中心主题时添加子主题） |
| `F2` / 双击 | 编辑所选主题文字（大纲中双击行可就地重命名） |
| `F` | 将所选主题平滑居中，并放大到至少 100% |
| `Delete` / `Backspace` | 删除所选主题及其子树（中心主题不可删除） |
| `Esc` | 结束编辑 / 清空搜索 / 退出专注模式 / 取消选择 |
| `Ctrl + Z` / `Ctrl + Y`（或 `Ctrl + Shift + Z`） | 撤销 / 重做 |
| `Ctrl + S` | 保存 `.hmm` |
| `Ctrl + O` | 打开文件（`.hmm` / `.xmind` / `.md` / `.opml` / `.mm`） |
| `Ctrl + N` | 新建空白导图 |
| `Ctrl + F` | 聚焦搜索框并全选（`Enter` / `F3` 下一个，`Shift + Enter` / `Shift + F3` 上一个，`Esc` 清空） |
| `Ctrl + Shift + E` | 再次导出为上次使用的格式（首次默认 PNG） |
| `Ctrl + =` / `Ctrl + -` / `Ctrl + 0` / `Ctrl + 1` / `Ctrl + 2` | 放大 / 缩小 / 重置 100% / 适应画布 / 适应选中分支 |
| `?` / `F1` | 打开快捷键与操作帮助面板 |
| `Ctrl + Shift + D` | 在浅色 / 深色界面之间快速切换（默认跟随导图主题） |
| `Alt + ←` / `Alt + →` | 视图历史后退 / 前进（也可以用鼠标侧键或缩放条上的 `←` / `→`） |
| `F9` / `Esc` | 专注模式：隐藏两侧面板；`F9` 再按一次或 `Esc` 恢复 |
| `Alt + 1` / `Alt + 2` | 收起 / 展开大纲视图 / 属性面板 |
| 右键主题 | 打开上下文菜单（子主题 / 同级 / 重命名 / 折叠 / 上移 / 下移 / 删除） |
| 滚轮 | 以指针为中心放大 / 缩小画布（`Shift + 滚轮` 水平平移；`Ctrl + 滚轮` 同样缩放） |
| 中键拖拽 / 左键空白拖拽 | 平移画布（拖拽时显示手型光标） |
| 右键空白拖拽 | 框选区域并缩放到该区域 |
| 鼠标侧键 / 缩放条 `←` `→` | 视图历史后退 / 前进 |
| 触控板双指滑动 / 捏合 | 平移 / 缩放画布 |
| 拖拽文件到窗口 | 直接打开 `.hmm` / `.xmind` / `.md` / `.opml` / `.mm` 文件 |
| 双击画布空白 | 取消选择（并结束正在进行的编辑） |
| 双击面板分隔条 | 将该侧面板宽度恢复为默认值 |

## 从源码构建

环境要求：**JDK 17**、Python 3（生成图标时需要 Pillow）；构建 Android 端还需 Android SDK（API 36 平台 + 对应 Build-Tools）；构建 Windows 安装程序还需 **.NET 10 SDK**。项目不提交 Gradle Wrapper，请使用 Gradle **8.14.4** 及以上版本（推荐 `gradle/actions/setup-gradle` 或手动安装）。

```bash
# 1. 生成图标（Android mipmaps / Windows ico / 文档图）
python -m pip install pillow
python scripts/gen_icons.py

# 2. 运行桌面端（调试）
gradle :composeApp:run

# 3. 运行单元测试（模型 / 8 种结构布局 / .hmm 与 .xmind 往返 / 各格式导出）
gradle :composeApp:desktopTest

# 4. 构建 Android 调试包
gradle :composeApp:assembleDebug
# 产物：composeApp/build/outputs/apk/debug/composeApp-debug.apk

# 5. 构建 Android 正式包（默认使用调试密钥；配置签名后可切换正式密钥，见下）
gradle :composeApp:assembleRelease
# 产物：composeApp/build/outputs/apk/release/composeApp-release.apk

# 6. 构建 Windows 桌面分发
gradle :composeApp:createDistributable      # 免安装应用目录（含 HelloMind.exe）

# 7. 构建 Windows 安装程序（自包含单文件 Setup，内嵌应用与轻量卸载程序）
pwsh scripts/build_setup.ps1 -Version 0.1.5
# 产物：build/setup/HelloMind-Setup-0.1.5-win-x64.exe

# 8. 运行安装器引擎单元测试（可选，需要 .NET 10 SDK）
dotnet test setup/HelloMind.Setup.Tests/HelloMind.Setup.Tests.csproj -c Release

# 旧版 MSI 构建入口仍保留（v0.1.1 及更早版本使用；正式发布推荐上面的 Setup）
gradle :composeApp:packageBrandedMsi
```

### Android 正式签名（可选）

不提交任何密钥到仓库。正式签名只在构建环境中通过环境变量注入，否则自动回退到调试密钥，保证任何机器都能直接打包安装：

| 环境变量 | 说明 |
| --- | --- |
| `HELLOMIND_KEYSTORE_PATH` | keystore 文件绝对路径 |
| `HELLOMIND_KEYSTORE_PASSWORD` | keystore 密码 |
| `HELLOMIND_KEY_ALIAS` | 密钥别名 |
| `HELLOMIND_KEY_PASSWORD` | 密钥密码 |

在 GitHub Actions 中，对应的 Secrets 为：`HELLOMIND_KEYSTORE_B64`（keystore 文件的 Base64）、`HELLOMIND_KEYSTORE_PASSWORD`、`HELLOMIND_KEY_ALIAS`、`HELLOMIND_KEY_PASSWORD`。工作流会自动解码并在构建正式包时使用。

## 项目结构

```
HelloMind/
├── composeApp/
│   ├── build.gradle.kts                  # KMP 配置：androidTarget + jvm("desktop")
│   └── src/
│       ├── commonMain/kotlin/com/hellomind/app/
│       │   ├── App.kt                    # 应用入口、导出分发、文件门接线
│       │   ├── model/
│       │   │   ├── Model.kt              # 数据模型与树操作（不可变树）
│       │   │   ├── Theme.kt              # 24 套主题与 6 组快速样式
│       │   │   └── Templates.kt          # 55 套内置模板（47 示例 + 8 结构空白）
│       │   ├── layout/Layout.kt          # 自研布局引擎（8 种结构）
│       │   ├── render/Renderer.kt        # Canvas 渲染器（画布 / 缩略图）
│       │   ├── io/
│       │   │   ├── DocCodec.kt           # .hmm 容器 + 格式嗅探
│       │   │   ├── XmindCodec.kt         # .xmind 导入 / 导出
│       │   │   ├── TextCodec.kt          # Markdown / OPML / FreeMind
│       │   │   └── Exporters.kt          # PNG / JPEG / SVG / PDF
│       │   ├── state/
│       │   │   ├── EditorState.kt        # 编辑器状态机、撤销重做
│       │   │   └── UiPrefs.kt            # 面板/宽度/导出格式偏好持久化
│       │   ├── platform/Platform.kt      # expect：Zip、图片编码、文件门
│       │   └── ui/                       # Chrome / 首页 / 画布 / 面板 / 对话框
│       ├── desktopMain/                  # 桌面 actual（AWT/Swing）

│       ├── androidMain/                  # Android actual（SAF / Bitmap）+ Manifest + 资源
│       └── desktopTest/                  # 单元测试
├── design/                               # LOGO 母版（1024px PNG，品牌唯一视觉源）
├── docs/                                 # README 配图（横幅、截图、矢量 logo）
├── setup/HelloMind.Setup/                # 现代安装/卸载向导（Avalonia，自包含单文件）
├── setup/HelloMind.Setup.Tests/          # 安装器引擎单元测试（xUnit）
├── installer/wix/                        # 旧版 MSI/WiX 模板与中文安装器配置（0.1.1 及更早）
├── scripts/gen_icons.py                  # 由母版生成全平台图标（Android mipmaps / ico / 横幅）
├── scripts/gen_installer_assets.py       # 生成旧版 MSI 向导顶部与完成页品牌图
├── scripts/polish_msi.ps1                # 将旧版 MSI 分段进度块调整为连续细线进度条
├── scripts/build_setup.ps1               # 打包应用载荷、发布卸载程序并生成 Windows Setup
├── scripts/bootstrap_assets.py           # CI 首次运行时补齐二进制素材（缺失时才下载）
└── .github/workflows/build.yml           # CI：测试 + Android APK + Windows 安装包 + Release
```

### `.hmm` 文件格式（v1）

`.hmm` 是一个普通 ZIP 文件：

```
document.json   # MindMapDoc：sheets[] → root(Topic 树) / structure / themeId / relationships / summaries / boundaries
meta.json       # 应用名（app）、格式版本（format）、首张画布标题（title）
```

主题（`Topic`）字段：`id, title, children[], note, labels[], markers[], hyperlink, task{progress,priority}, collapsed, style{fill,textColor,fontSize,bold}`。字段带默认值、向后兼容，欢迎其他工具读写。

## 路线图

- [x] Windows 桌面端 + Android 端同源（v0.1.0）
- [x] 8 种结构、24 套主题、55 套模板、6 组快速样式、64 个分组标记
- [x] `.xmind` 双向互操作、`.hmm` 自有格式
- [x] PNG / JPEG / SVG / PDF / Markdown / OPML / FreeMind 导出
- [x] 笔记 / 标签 / 标记 / 任务 / 外框 / 概要 / 联系线 / 搜索 / 大纲
- [ ] 多 Sheet（工作簿）切换界面与多页 PDF
- [ ] 拖拽调整主题顺序与父子关系
- [ ] XMind 8（`content.xml`）导入、`.xmind` 图片资源与主题皮肤
- [ ] 从真实 `.xmind` 文件导入时保留更多样式细节
- [ ] Android 端专属手势优化与平板布局
- [ ] 命令行 / MCP 批量转换工具

## 贡献

欢迎提交 Issue 与 Pull Request。提交前请确保：

1. `gradle :composeApp:desktopTest` 全部通过；
2. 新增功能附带测试（`composeApp/src/desktopTest`）；
3. 代码风格与现有模块保持一致，不引入网络权限或闭源依赖；
4. 提交信息清晰描述改动。

## 许可证与致谢

- 本项目以 [Apache License 2.0](LICENSE) 开源，版权声明见 [NOTICE](NOTICE)。
- 使用到的开源库：Kotlin / kotlinx.coroutines / kotlinx.serialization、Compose Multiplatform、Skiko、AndroidX（均为 Apache-2.0）。
- HelloMind 是原创实现，不包含 XMind 或任何商业思维导图软件的代码、资源或二进制文件；`.xmind` 兼容仅基于公开的文件容器结构实现互通，`Xmind` 为其各自权利人的商标。

---

## English

**HelloMind** is an open-source, free and fully offline mind-mapping app for **Windows and Android**, written in Kotlin with **Compose Multiplatform** (single codebase). The layout engine, renderer and all file codecs are original and self-contained.

- **8 layouts**: mind map, logic chart (right/left), org chart, tree table, timeline, fishbone, brace map
- **24 themes**, **55 built-in templates** (47 examples + 8 structure starters), **6 quick styles** and **64 markers in 8 groups** with searchable categories, favorites and recent history in Template Center 2.0
- **Editing**: notes, labels, 64 emoji markers, hyperlinks, tasks (progress + priority), collapse, reorder, boundaries, summaries, relationships, collapsible & resizable outline/inspector panels (remembered between launches, `Alt+1`/`Alt+2`/`F9`), right-click context menu, live search (`Ctrl+F`, `Enter`/`Shift+Enter`/`F3`), undoable delete/label toasts, unlimited undo/redo
- **Navigation**: wheel pans the canvas, `Ctrl`+wheel (or trackpad pinch) zooms, `Ctrl+=`/`-`/`0`/`1` zoom shortcuts, `F` centres the selected topic, double-click on blank canvas deselects, hover tooltips throughout
- **Interop**: open & save `.hmm` (ZIP with `document.json` + `meta.json`); import & export `.xmind` (XMind 2020+ `content.json`); import & export Markdown, OPML, FreeMind `.mm`; export PNG, JPEG, SVG, PDF
- **10 UI languages**: 简体中文, 繁體中文, English, 한국어, 日本語, Русский, Deutsch, Français, Español, العربية. The app follows the system language on first launch and can switch instantly from the home header **Language** button or **More → Switch Language…** in the editor; the choice is remembered. The Windows installer starts with a language picker, localizes the whole setup/uninstall wizard, and syncs the selected language to HelloMind.
- **Privacy first**: no accounts, no ads, no network calls; the Android build does not request the `INTERNET` permission
- **Build**: `python scripts/gen_icons.py`, then `gradle :composeApp:desktopTest`, `:composeApp:assembleDebug`, `:composeApp:createDistributable`, then `pwsh scripts/build_setup.ps1 -Version 0.1.5` for the Windows installer (requires .NET 10 SDK). See `.github/workflows/build.yml` for CI.

Licensed under Apache-2.0. Contributions are welcome!