# CLAUDE.md — 科小喵 Android

规范入口为 [STANDARD](../campus-docs/STANDARD.md)、[CONTRACT](../campus-docs/CONTRACT.md) 和 [AGENTS](../campus-docs/AGENTS.md)。Android 的界面和交互以只读参考仓 `../android-kexiaomiao` 的 `2127f30` 为基准。共享文档中的历史工程清单以当前仓代码与构建为准。

## 应用与模块

- 应用名为「科小喵」，包名 `cn.edu.haust.campusassistant`。当前发布标识为 `versionCode 41` / `versionName 0.3.5`，minSdk 26，compileSdk / targetSdk 36。
- `:app` 使用 Kotlin、Jetpack Compose 和 Material 3。一级导航为首页、课程、充电桩、我的（资料模块已移除）；课程 tab 固定为周一至周日的每周课程表。首页包含通知入口和 MapLibre 双校区离线矢量地图，`CampusMapView` 提供 2D 降级。高德与百度步行导航由系统 Intent 打开。
- `:core:capability` 提供 Android 版本能力、系统通知、触觉和玻璃效果，`:core:design` 提供设计令牌、玻璃组件、动画与底栏。Android 版本判断统一放在 `:core:capability`。
- `:core:network` 隔离充电、学校、学习通和统计客户端。`:core:datastore` 管理偏好、Keystore 凭据和设备状态，`:core:database` 管理 Room 缓存，`:core:model` 和 `:core:common` 提供领域模型与共享逻辑。
- `:feature:study` 管理教务、课表与学习通，`:feature:notices` 管理通知和校园卡。`:widget` 提供课表小组件。
- 校区偏好为全局设置（默认西苑，选开元需用户显式选择）：首页地图、充电列表与统计共用；首页地图视图模式与快捷筛选按钮状态持久化。

## 数据和业务规则

- 充电仅使用 `https://charge.qianze.top/api/v1/*` 和 `Bearer cc_dev_…` 设备鉴权。充电凭据限定在自建充电域，教务与学习通凭据和 Cookie 限定在各自的授权域。
- 充电插口使用原始 `connectorId`，满载按 `freePorts == 0` 判断。`CAP_MINUTES = 720`，界面用「预计最多充 12 小时」「预计最多剩余」表示估计时长。
- 匿名使用统计遵循隐私开关与引导状态。禁用时清除统计缓存，保留校园与充电业务功能。
- 本机密钥、`local.properties` 和发布签名资料保存在工作环境。参考仓及其他平台的代码由各自工程维护。

## Windows 验证

使用 PowerShell 5.1。构建前清理进程中的 HTTP、HTTPS、ALL、NO_PROXY 代理变量，使用项目指定的 JDK 21。

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'
.\gradlew.bat assembleDebug testDebugUnitTest --console=plain --max-workers=2 "-Dorg.gradle.java.home=$env:JAVA_HOME"
python scripts/check_no_version_check.py
git diff --check
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。用 `aapt2 dump badging` 核对包名、版本和标签。模拟器视觉验收使用 `MainActivity` 和 DEBUG 构建的 `.debug.PreviewActivity`。
