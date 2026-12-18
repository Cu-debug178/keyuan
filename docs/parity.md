# 科小喵原生版与参考仓对照

参考端固定为 `asweopqvcbmbko-cmyk/kexiaomiao` 的 `f07e73dbb99e52d14b1b09e1e8d5570c70b5d191`（v0.3.7）。原生端本轮起点为 `e3fa891`。应用身份延续 `cn.edu.haust.campusassistant`、科小喵及原图标。原生版本号从 `0.3.6 (42)` 已对齐参考端 `0.3.7 (43)`。

[参考仓逐文件清单](parity-upstream.csv)覆盖固定提交的 463 个文件。[原生逐文件清单](parity-native.csv)反向列出对应文件和 Git blob，两个索引文件自身从校验中排除。Git blob 相同可证明文件内容相同。对应入口和分支证据分别记在两列。已逐项对照并记录各模块仍未对齐/需真机验收的分支，详见下表与 CSV 证据列。

## 核对和修改

| 范围 | 对应入口 | 已核对的分支或待验收事项 |
| --- | --- | --- |
| 教务 | `android/api.ts`、`eams.ts` → `CampusWebAuthDialog`、`StudyRepository`、`EamsParser`、`Campus` | 登录回跳、会话验活重发、失败保留快照、课表/考试独立结算、共享 CAS 5 分钟防锁号、教学周缺失提示待同步已对照并有夹具；诊断与 Issue 草稿、清凭据诊断/CAS 清理已补；VPN 快捷页与 CAS 登录页分别判定，尝试打开教务入口并保留门户路径的 Cookie。课表和考试各限时 24 秒，缺少教学周时校历查询最多 12 秒，整次同步含排队限时 68 秒。HTTP 遇到 VPN 或登录回跳时先验活再重试。 |
| 课表和考试 | `Schedule.tsx`、`adapters.ts`、`classrooms.ts`、`Subs.tsx` → `StudyScreen`、`BellSchedule`、`ScheduleExtras` | 教务首页或课表入口未报告有效周次时，用学校空闲教室服务日历匹配当天的日期区间。模拟器实测第 16 周已显示（12/14 至 12/20），课表页可进入完整考试列表，并保留已结束场次。结课周前后和学期切换仍待跨日期验收。 |
| 首页刷新 | `App.tsx`、`snapshot.ts` → `HomeRefresh`、`CampusChargeApp` | 前台 300 ms、恢复联网 1200 ms 的防抖。恢复联网追加电费校验。学习通在学习页、错误或可重试状态、恢复联网时的待认证状态刷新。两级缓存 TTL 维持 10 分钟与 6 小时。首页使用独立的已验证会话状态，登录验证、课表与考试、通知及服务分阶段显示。焦点卡与今日课表只等待课表分区，课表完成或失败时立即显示结果或重新读取按钮。课表失败也立即收起顶部教务横幅，课程已更新但考试仍在进行时只显示考试同步。重新读取只请求课表。 |
| 通知提示 | `hooks.ts` → `Reminders` | 提示 2400 ms 后消失，连续相同消息重启计时，旧计时器无法清除新消息。前台提醒以成功进入提示条为确认条件。 |
| 校园卡和宿舍电费 | `card.ts`、`dorm-electricity.ts` → `CardRepository`、`CampusHiddenBrowser`、`DormPower`、`AirconElectricity`、`CasTokenAuth` | 余额/房间验证/错误提示、WebView 优先路径、清凭据保留房间绑定已对齐；CasTokenAuth 补 CAS 缓存/锁号/冷却/密码拒绝/无 token/网络异常的脱敏诊断记录。真实寝室双表与校园卡页面仍需真机验收。 |
| 学习通和通知正文 | `chaoxing.ts`、`chaoxing-auth.ts`、`notices.ts` → `ChaoxingParser`、`ChaoxingRules`、`StudyRepository`、`NoticeRepository`、`CampusHiddenBrowser` | 作业/考试解析、pEnc、忽略/手动完成、课表匹配、活动/进度、材料 zh-CN Collator、看板 401/3xx 与 403/429 分类、显式登录 refreshAfterChaoxingLogin、后台续登保留、退出清 last-account/11 域、通知失败来源重试、portal 两栏目并发与按来源归因、路由偏好 10 分钟记忆、HTTP 全源失败后隐藏 WebView fetchList 回退已对齐；新增 CampusHiddenBrowser.loadChaoxingHtml与 loadSchoolPageHtml 与 StudyRepository 注入 loadChaoxingPage/silentRelogin：看板/活动/进度/材料 HTTP 未识别或鉴权失败走隐藏 WebView 渲染后页面或一次静默续登重试，并传播分区 authRequired。仍待真机：真实页面 DOM/验证码/短信补发、recovery retryAt/risk_required 状态完整文案、pEnc 持久化。 |
| 桌面小组件 | `WidgetSettingsView.tsx`、`campus-widget.ts`、`CampusWidgetStore.java` → `WidgetSettingsScreen`、`AcademicWidgets` | 预览缺省周次显示第 1 周、预览列数严格按 showWeekend（与原仓 WidgetSettingsView.tsx:272 一致；小组件本体由状态 builder 按周末有课自动 7 列）已对齐；主题/配色/尺寸入口/刷新已有测试。Glance 文本排版、Launcher 测量与整周待办来源口径仍需真机。 |
| 课程与充电实况 | `XiaomiFocusIslandHelper.java` → `XiaomiFocusIsland` | 端口实况与课程实况共用 HyperOS 焦点通知结构。课程实况对齐课前与课中进度、课间短胶囊、下课倒计时、勿扰授权及取消提醒入口。Android 16+ 走原生进度通知分支，焦点通知待 HyperOS 真机验证。 |
| 充电桩 | `ChargersPage.tsx`、`charge-*.ts` → `ChargerListScreen`、`ChargeStore`、`ChargeNotifyPoller` | 列表、站点和端口使用同数据夹具；按原样式调整站点标题、运营商标签和设备数量标签字重及行高。设备鉴权和读写继续接自有 `charge.qianze.top/api/v1`。生产收藏和提醒写入无需为视觉验收触发。 |
| 底栏玻璃 | `glass-lens.tsx`、`engine.ts`、`glass-layer.tsx`、`glass-button.tsx`、`glass-dialog.tsx`、`glass-tabs.tsx` → `GlassTabBar`、`GlassLens`、`GlassEffects`、`GlassBackdrop`、`GlassPressLight`、`GlassTouchFeedback` | LIGHT 白色叠加顺序、GLOW_BRIEF 峰值=1 与 GLOW/GLOW_SMALL 插值、reduced-motion 保留静态折射、bendCurve/magnify/色散参数、零模糊直接 AGSL 路径、GlassOptics(Card/Dialog/Clear) 预设、GlassProgrammaticFlash 编程脉冲簿记已实现并有 56+ 项设计测试通过。已补 MIRROR 边缘邻域反射 AGSL 近似（三抽头+under 估计）、GlassTabBar 4px 提前 apart、80ms GRACE 收回与 traveling 状态选中标签色切换；CCModal/CCDialog 折射档已接 ccLiquidBackdrop + ccGlassLighting（色散/弯折参数）与宿主模糊；已补 frostEdge/frostMix 参数与 AGSL 磨砂五抽头混合及边缘 sigma 加深、Dialog 传 b/c 参数；已补 apart 期间原选中高亮独立图层 140ms 淡出；frostEdge/blurMix 原仓为标量已在标量语义对齐；仍缺 FROST_PASS mip 预模糊/BackSkip 与 bent 七抽头色散、标签前后层折射；Dialog 独立窗口无法采样宿主背景，像素效果待真机。 |
| 地图 | `KaiyuanMap.tsx`、`campus-3d-style.ts`、`kaiyuan-3d-models.ts` → `MapLibreCampusView`、`CampusMapStyle`、`KaiyuanGlb`、`KaiyuanGlRenderer`、`KaiyuanModelsLayer`、`app/src/main/cpp` | 13 个 GLB 与参考字节一致并接入 MapLibre Native 自定义层（JNI/OpenGL ES 3）；2+5+2+3+1 分包、15.8/16.3 LOD、深色 outdoor/evening、昼夜灯光与水体、EXT_mesh_gpu_instancing、夜景 emissive 1.35、ACESFilmic r187 矩阵链、常驻 buildings-hit、宽度/阴影数值已对齐。GPT/开元 D3 专用调色板已写入 CampusMapStyle(gptPalette) 并由 HomeScreen 按 viewMode 重建样式；中文路径 NDK GBK 输出导致路径乱码已由 build.gradle.kts configure 后钩子修复，arm64/armeabi-v7a 产物入 APK。仍待真机：GPU 像素/深度遮挡/Z-fighting、deinitialize 时序、x86 失败回退、nearClipped 与 main 投影矩阵差异，campus-3d-style.ts 非运行模块未移植分层几何。 |
| 更新 | `updater.ts` → `UpdateScreen`、`UpdateCenter` | 稳定/Beta、versionCode 同名取舍、历史去重、跨版本日志聚合、哈希+应用身份校验；APK 下载候选按 mirrors→GitHub 代理前缀→直连展开去重。 |
| 独立桌面与独立河科汇 | `apps/desktop`、`apps/hekehui` | 独立 Electron/独立河科汇启动、原生桥和 OTA 按原运行边界保留，未混入 Android 运行时；对应入口见 CSV。 |
| 配置、原型与交付 | `infra`、`prototype`、构建和发布脚本、文档 | 清单覆盖文件和相关入口。构建、签名与部署环境各自独立。 |

## 运行验证

- 参考仓直接运行 Node 测试。离线逻辑、充电后端、第二阶段与充电埋点通过；地图样式 6 项通过（本轮未改动上游）。
- 原生执行 `gradlew.bat assembleDebug testDebugUnitTest --console=plain --max-workers=2`（JDK 21，中文路径）：BUILD SUCCESSFUL；全量单测 690 项通过，0 失败 0 错误 0 跳过（71 份测试报告）。
- `python scripts/check_no_version_check.py` 与 `git diff --check` 通过。
- APK：`app/build/outputs/apk/debug/app-debug.apk`，aapt2 核对 `cn.edu.haust.campusassistant` versionCode 43 / versionName 0.3.7，包含 arm64-v8a 与 armeabi-v7a 的 `libkaiyuan_models.so` 及 13 个 GLB 资源。
- Windows 中文路径 NDK：AGP 8.13 的 `NdkBuildExternalNativeJsonGenerator` 固定按 UTF-8 解析 GBK 的 ndk-build dry-run 输出，把项目根转成 U+FFFD；`app/build.gradle.kts` 在 `configureNdkBuild*` 后还原 JSON 路径，已验证正常 `gradlew.bat assembleDebug` 入口构建通过。
- API 37 模拟器覆盖安装后，从首页手动刷新触发 VPN 回跳，随后教务验活成功，课表与考试均返回 HTTP 200。焦点卡和「今日课表」退出同步态，间隔复查未回到加载。真实手机仅 VPN 可达条件仍待确认。
- 需真机/图形环境验收：GPU GLB 深度/遮挡/像素、AGSL 各向异性光照与色泽、MapLibre 首页底栏折射、真实账号教务/学习通/通知/寝室电费、小组件 Launcher 排版、更新安装流程。
## 全仓对照进度（当前）

- 上游 463 个文件均已给出对应关系或原生等价说明（CSV 与 `git ls-tree f07e73d` 路径逐行对应）；CSV 中状态 `有对应入口，待验收` 为 0。
- 18 行仍标为 `部分对照`：14 行已知差异（玻璃 AGSL 与 WebGL/GPU 像素、镜头前后层标签独立采样、app.css 与 UpdateScreen/首页/仪表盘逐像素视觉、登录 WebView DOM），4 行页面 CSS 为 `部分对照（视觉真机待验收）`。这些属于未完全达成的视觉/真机差异，不能当作 1:1 已验证。
- 其余为已对照原生入口、字节相同的资源/GLB、平台构建配置、独立产品/资料文件或原仓未运行路径。
- 真机验收仍包括：HyperOS/Android 16 实况与精确闹钟、Keystore、Launcher 小组件排版、更新安装器、WebView 真实页面、MapLibre GLB GPU 像素/深度、AGSL 玻璃折射。
## 第 51 轮模拟器验收记录（2026-12-17）

- 在 `Medium_Phone_API_37.0` 模拟器（1080x2400, API 37）安装 debug APK（versionCode 43 / versionName 0.3.7）并实测：
  - 首页离线 2.5D 地图、顶栏/快捷胶囊、底栏玻璃与选中透镜正常渲染；
  - 学习通 WebView 实际加载 `passport2.chaoxing.com` 登录页（账号/密码/验证码登录/新用户注册）；
  - 桌面小组件设置修复后预览卡文案与「添加到桌面」胶囊正常并排（fullWidth=false）；
  - 我的页显示版本 0.3.7、缓存管理/推送/更新/指南/赞赏等分组；
  - 通知页/空教室/课表预览/学习通看板（含考试安全模式横幅）渲染正常，无 FATAL。
- 仍待真机：HyperOS/Android 16 灵动岛、精确闹钟/DND、Keystore、Launcher 小组件渲染、更新安装器、真实账号数据与学校页面交互、AGSL/GPU 像素逐项对比。
