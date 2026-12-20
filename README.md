# 科小喵 · 校园助手 Android（原生 Kotlin 改写）

[![CI](https://github.com/QianZe0628/kexiaomiao-android/actions/workflows/ci.yml/badge.svg)](https://github.com/QianZe0628/kexiaomiao-android/actions/workflows/ci.yml)

科小喵是一款面向河科大同学的校园助手 Android 应用，使用 **Kotlin + Jetpack Compose + Material 3 + Jetpack Glance + MapLibre Native** 原生实现。应用以本机离线缓存为主、按需直连学校官方系统与自有充电后端，不经过任何第三方中转服务器。

> 本项目为原仓库 [`asweopqvcbmbko-cmyk/kexiaomiao`](https://github.com/asweopqvcbmbko-cmyk/kexiaomiao) 的**原生 Android Kotlin 改写**，逐文件对照基线为参考端 `f07e73dbb99e52d14b1b09e1e8d5570c70b5d191`（v0.3.7）。逐文件对照与已知差异见 [docs/parity.md](docs/parity.md) 与 [docs/parity-upstream.csv](docs/parity-upstream.csv)。

## 功能

- **首页**：MapLibre 离线矢量地图与 2.5D 校园建筑、天气/日期、通知入口、3D 建筑/取件/快递/澡堂/空教室快捷胶囊、上滑课表/考试/校园服务卡片、馆藏地图与定位测距。
- **学习通**：原生学习通看板（待办 / 资料 / 进度）、课程任务与考试整理、手动完成与撤销、忽略课程、考试安全模式、续登与缓存恢复；二维码 / 短信 / 密码三种登录方式。
- **教务与课表**：统一身份认证 WebView 登录（含密码/短信/二维码与官方页面回退）、多学期课表、单双周/断节、周次日/周视图、考试安排、课程详情与同一时段冲突提示、空闲教室查询、精确到节的学校作息。
- **通知与校园卡**：全校/教务/学院/新闻通知分组、已读状态、正文离线缓存、图片与附件、应用内 WebView 打开原文、校园卡余额只读展示。
- **充电桩**：站点与设备列表、空闲口/功率/12 小时预计、单口与站点收藏提醒、后台空闲轮询、桌椅与用电实况、高德/百度步行导航、小程序引导；仅连接 `charge.qianze.top` 自有后端。
- **宿舍电费**：电控/空调电表绑定、剩余电量与低电量预警（24 小时冷却）、阈值提醒；支持统一支付平台授权与凭据加密续登。
- **资料库（河科汇）**：9 大学科资料检索、收藏与缓存、PDF/DOCX 原生在线预览与下载、AI 专区与 GPA 计算。
- **桌面小组件**：今日课表 4×2、整周课表 4×4、校园状态 2×2（Jetpack Glance），支持磨砂玻璃/纯净卡片、透明度与周末显示设置。
- **我的**：外观主题与液态玻璃模式、推送与提醒（含超级岛/实时更新说明、课程实况、午报测试）、软件更新（多镜像下载、SHA-256 校验、应用身份校验、慢节点切换）、缓存管理、账号与凭据清除、隐私许可、诊断与捐赠致谢。

## 模块结构

| 模块 | 职责 |
| --- | --- |
| `:app` | 应用入口、MainActivity、导航、主题、全局状态与平台桥接 |
| `:core:design` | 设计令牌、玻璃组件、底栏、动效与图标 |
| `:core:capability` | Android 版本与设备能力、通知/触觉/媒体/玻璃 AGSL 能力收口 |
| `:core:datastore` | Preferences DataStore、Keystore 凭据与设备状态 |
| `:core:database` | Room 离线快照缓存 |
| `:core:network` | 校园/学习通/充电/匿名统计 HTTP 客户端与会话隔离 |
| `:core:model` / `:core:common` | 领域模型与共享纯逻辑 |
| `:feature:study` | 教务、课表、考试、空闲教室、学习通与认证 WebView |
| `:feature:notices` | 通知、通知正文与校园卡 |
| `:feature:hekehui` | 河科汇资料库与 PDF/DOCX 预览 |
| `:widget` | Glance 桌面小组件与快照聚合 |

## 构建

环境要求：JDK 17+（验证使用 JDK 21）、Android SDK 36、NDK 28.2.13676358（MapLibre 自定义层构建）。Windows 中文路径下可直接使用 `gradlew.bat`。

```powershell
# 清理本机代理环境变量（如本机配置了全局代理）
Remove-Item Env:HTTP_PROXY,Env:HTTPS_PROXY,Env:ALL_PROXY,Env:NO_PROXY -ErrorAction SilentlyContinue
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot"

# Debug 构建与全量单元测试（694 项）
.\gradlew.bat assembleDebug testDebugUnitTest --console=plain --max-workers=2 "-Dorg.gradle.java.home=$env:JAVA_HOME"

# 版本判断门禁（业务代码禁止直接判断 SDK_INT）
python scripts/check_no_version_check.py

# Release 构建（先行生成本机 release keystore，见下方说明）
.\gradlew.bat assembleRelease --console=plain --max-workers=2 "-Dorg.gradle.java.home=$env:JAVA_HOME"
```

### Release 签名

仓库不包含任何签名密钥。首次发布前在项目根目录运行一次：

```powershell
.\scripts\init-release-keystore.ps1 -JdkHome $env:JAVA_HOME
```

脚本会在本地生成 `kexiaomiao-release.jks` 与 `keystore.properties`（均被 `.gitignore` 忽略，绝不提交）。请自行加密备份这两个文件；后续升级必须沿用同一密钥，否则已安装用户无法覆盖升级。

## 发布包

本项目已发布 v0.3.7 (versionCode 43) 签名 Release APK：

- [GitHub Releases](https://github.com/QianZe0628/kexiaomiao-android/releases/tag/v0.3.7-43)
- 直接下载：[kexiaomiao-v0.3.7-43-release.apk](https://github.com/QianZe0628/kexiaomiao-android/releases/download/v0.3.7-43/kexiaomiao-v0.3.7-43-release.apk)
- SHA-256：`AD7C77C0310F4872B72B75F56C4FA68FB8D9A2C4E65B9EB8DD374FB025EED4CA`
- 应用 ID：`cn.edu.haust.campusassistant`，minSdk 26，targetSdk 36

## 测试与验收

- 全量 JVM 单元测试：**694 项通过，0 失败 / 0 错误 / 0 跳过**（71 份测试报告），覆盖解析器、缓存、刷新队列、认证策略、充电后端、下载校验、玻璃动效参数、地图数据与小组件状态等。
- `scripts/check_no_version_check.py` 门禁通过：SDK 版本判断仅允许出现在 `:core:capability`。
- 在 Android 17 API 37 模拟器实测首页离线地图、通知、空教室、课表、学习通看板、我的页与学习通官方登录 WebView 页面渲染；截图见 `docs/screenshots/`。
- 仍待真机验收：HyperOS / Android 16 灵动岛与超级岛、精确闹钟与勿扰、Keystore 真机链路、Launcher 小组件排版、更新安装器、真实学校账号数据交互、AGSL 玻璃与 MapLibre GLB GPU 像素对比。详见 [docs/parity.md](docs/parity.md)。

## 隐私与安全

- 业务数据保存在本机；仅在你主动勾选「保存密码」时，账号凭据写入本机 Android Keystore（AES-256-GCM）加密区域。
- 不申请通讯录、短信、通话记录、相机或麦克风权限。
- 网络访问限定在学校官方域名（`*.haust.edu.cn`）、校园电控平台（`17wanxiao.com`）、超星学习通官方接口（`*.chaoxing.com`）、自有充电后端（`charge.qianze.top`）、河科汇资料库与 GitHub / jsDelivr 版本更新清单；匿名统计可随时关闭。
- 仓库不包含任何真实账号、Cookie、Keystore 文件、`local.properties` 或签名密钥。

## 致谢与许可

- 原项目：[`asweopqvcbmbko-cmyk/kexiaomiao`](https://github.com/asweopqvcbmbko-cmyk/kexiaomiao)（MIT License）
- Android 原生改写来源：[`QianZe0628/kexiaomiao-android`](https://github.com/QianZe0628/kexiaomiao-android)（MIT License），本仓库在其基础上进行二次开发
- 地图数据与模型来源：见 `app/src/main/assets/` 内附许可文件
- 本项目以 [MIT License](LICENSE) 开源，并保留原项目的版权声明与许可声明

> 科小喵为学生自发维护的非官方开源工具，与河南科技大学官方及超星官方无隶属关系。