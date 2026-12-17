# 科小喵原生版与参考仓对照

参考端固定为 `asweopqvcbmbko-cmyk/kexiaomiao` 的 `f07e73dbb99e52d14b1b09e1e8d5570c70b5d191`（v0.3.7）。原生端本轮起点为 `e3fa891`。应用身份延续 `cn.edu.haust.campusassistant`、科小喵及原图标。原生版本号沿用 `0.3.6 (42)`。

[参考仓逐文件清单](parity-upstream.csv)覆盖固定提交的 463 个文件。[原生逐文件清单](parity-native.csv)反向列出对应文件和 Git blob，两个索引文件自身从校验中排除。Git blob 相同可证明文件内容相同。对应入口和分支证据分别记在两列。已逐项对照并记录各模块仍未对齐/需真机验收的分支，详见下表与 CSV 证据列。

## 核对和修改

| 范围 | 对应入口 | 已核对的分支或待验收事项 |
| --- | --- | --- |
| 教务 | `android/api.ts`、`eams.ts` → `CampusWebAuthDialog`、`StudyRepository`、`EamsParser`、`Campus` | 登录回跳、会话验活重发、失败保留快照、课表/考试独立结算、共享 CAS 5 分钟防锁号、教学周缺失提示待同步已对照并有夹具；诊断与 Issue 草稿、清凭据诊断/CAS 清理已补；WebView 真实回退、跨学期与长期失效仍需真机。 |
| 课表和考试 | `Schedule.tsx`、`adapters.ts`、`semester-courses.ts` → `StudyScreen`、`BellSchedule`、`ScheduleExtras` | 课表周区间、断节、冲突、节次时间、考试倒计时有 Kotlin 夹具。真实账号当期缺少官方周次，结课周前后和下学期切换尚未完成真实数据对照。 |
| 首页刷新 | `App.tsx`、`snapshot.ts` → `HomeRefresh`、`CampusChargeApp` | 前台 300 ms、恢复联网 1200 ms 的防抖。恢复联网追加电费校验。学习通在学习页、错误或可重试状态、恢复联网时的待认证状态刷新。两级缓存 TTL 维持 10 分钟与 6 小时。 |
| 通知提示 | `hooks.ts` → `Reminders` | 提示 2400 ms 后消失，连续相同消息重启计时，旧计时器无法清除新消息。前台提醒以成功进入提示条为确认条件。 |
| 校园卡和宿舍电费 | `card.ts`、`dorm-electricity.ts` → `CardRepository`、`CampusHiddenBrowser`、`DormPower`、`AirconElectricity` | 余额/房间验证/错误提示已对照；清除登录凭据现在调用 `clearCredentialsCache` 保留宿舍与空调房间绑定（对齐 `clearAccountCache` 保留 DORM_ROOM_KEY），WebView 优先、HTTP 兜底路径一致；真实寝室双表读数与校园卡页面仍需真机验收。 |
| 学习通和通知正文 | `chaoxing.ts`、`chaoxing-auth.ts`、`notices.ts` → `ChaoxingParser`、`ChaoxingRules`、`StudyRepository`、`NoticeRepository`、`ChaoxingSignIn`、`ChaoxingProgressLoader` | 作业/考试解析、pEnc 缓存及失败重读、忽略/手动完成、课程与课表匹配、活动/进度分区、材料 zh-CN Collator 排序已对齐；显式学习通登录回调已接 `refreshAfterChaoxingLogin()` 清缓存重拉，后台无感续登保留 `refreshChaoxing` 原入口；退出学习通清上次账号，CHAXING 域补齐 11 个 host；看板 403/429 风控冷却与 401/3xx 分类已补。通知认证失败由 `Campus.sessionRecovery` 触发恢复并仅重试失败来源。仍待真机/补缺：学习通 HTTP 未识别后官方 WebView DOM 回退、活动/进度分区一次静默续登重试与 recovery 文本完整状态、WebView 表单宽匹配/短信补发。 |
| 桌面小组件 | `WidgetSettingsView.tsx`、`campus-widget.ts`、`CampusWidgetStore.java` → `WidgetSettingsScreen`、`AcademicWidgets` | 新增今日课表、整周课表和校园状态接收器、设置入口、离线 Room 快照、按状态变更刷新以及原版课程配色和周末列规则。已对照添加尺寸、预览、背景渐变及边缘高光；Glance 的文本排版和宿主测量仍存在差异。 |
| 课程与充电实况 | `XiaomiFocusIslandHelper.java` → `XiaomiFocusIsland` | 端口实况与课程实况共用 HyperOS 焦点通知结构。课程实况对齐课前与课中进度、课间短胶囊、下课倒计时、勿扰授权及取消提醒入口。Android 16+ 走原生进度通知分支，焦点通知待 HyperOS 真机验证。 |
| 充电桩 | `ChargersPage.tsx`、`charge-*.ts` → `ChargerListScreen`、`ChargeStore`、`ChargeNotifyPoller` | 列表、站点和端口使用同数据夹具；按原样式调整站点标题、运营商标签和设备数量标签字重及行高。设备鉴权和读写继续接自有 `charge.qianze.top/api/v1`。生产收藏和提醒写入无需为视觉验收触发。 |
| 底栏玻璃 | `glass-lens.tsx`、`engine.ts`、`glass-layer.tsx`、`glass-button.tsx`、`glass-dialog.tsx`、`glass-tabs.tsx` → `GlassTabBar`、`GlassLens`、`GlassEffects`、`GlassBackdrop`、`GlassPressLight`、`GlassTouchFeedback` | 选中项弹簧/按压/拖动/落位参数、LIGHT 亮度叠加顺序、GLOW_BRIEF 目标与 GLOW/GLOW_SMALL reach 插值、扩大采样、RGB 色散、reduced-motion 保留静态折射已修并对齐；73+ 项设计/玻璃单测通过。已知未对齐：MIRROR 环境反射、磨砂 blurMix/frostEdge/径向弯折、移动透镜标签前后层折射、apart/leaving/80ms grace 状态机、CCDialog 玻璃 pane 与编程 light/pulse API。 |
| 地图 | `KaiyuanMap.tsx`、`campus-3d-style.ts`、`kaiyuan-3d-models.ts` → `MapLibreCampusView`、`CampusMapStyle`、`KaiyuanGlb`、`KaiyuanGlRenderer`、`KaiyuanModelsLayer`、`app/src/main/cpp` | 13 个 GLB 与参考字节一致并接入 MapLibre Native 自定义层（JNI/OpenGL ES 3）；2+5+2+3+1 分包、15.8/16.3 LOD、深色 outdoor/evening、昼夜灯光与水体、EXT_mesh_gpu_instancing、昼夜水体配色、夜景 emissive 1.35、ACESFilmic 映射链已对齐。常驻 buildings-hit 透明命中层已写入样式；模型层用 activeStyle 重建/切换/失败回退挤出，并将 state 重建挂到 D3 模式。Windows 中文路径的 NDK GBK 输出导致 AGP 解析 .so 乱码，已在 app/build.gradle.kts 增加 configure 后路径还原钩子并验证 arm64/armeabi-v7a 产物入 APK。仍待真机：GPU 像素/深度遮挡/Z-fighting、deinitialize 时序、x86 失败回退、近裁剪矩阵与 GPT 专用底图配色（尚未移植 fine3D palette）。 |
| 更新 | `updater.ts` → `UpdateScreen`、`UpdateCenter` | 稳定/Beta、versionCode 同名取舍、历史去重、跨版本日志聚合、哈希+应用身份校验已对照；APK 下载候选按 `buildApkDownloadUrls` 顺序（mirrors → GitHub 代理前缀 → 直链）展开并去重，不再截断 6 个。 |
| 独立桌面与独立河科汇 | `apps/desktop`、`apps/hekehui` | 独立 Electron/独立河科汇启动、原生桥和 OTA 按原运行边界保留，未混入 Android 运行时；对应入口见 CSV。 |
| 配置、原型与交付 | `infra`、`prototype`、构建和发布脚本、文档 | 清单覆盖文件和相关入口。构建、签名与部署环境各自独立。 |

## 运行验证

- 参考仓直接运行 Node 测试。离线逻辑、充电后端、第二阶段与充电埋点通过；地图样式 6 项通过（本轮未改动上游）。
- 原生执行 `gradlew.bat assembleDebug testDebugUnitTest --console=plain --max-workers=2`（JDK 21，中文路径）：BUILD SUCCESSFUL；全量单测 0 失败 0 错误 0 跳过，汇总见本轮最终日志。
- `python scripts/check_no_version_check.py` 与 `git diff --check` 通过。
- APK：`app/build/outputs/apk/debug/app-debug.apk`，aapt2 核对 `cn.edu.haust.campusassistant` versionCode 42 / versionName 0.3.6，包含 arm64-v8a 与 armeabi-v7a 的 `libkaiyuan_models.so` 及 13 个 GLB 资源。
- Windows 中文路径 NDK：AGP 8.13 的 `NdkBuildExternalNativeJsonGenerator` 固定按 UTF-8 解析 GBK 的 ndk-build dry-run 输出，把项目根转成 U+FFFD；`app/build.gradle.kts` 在 `configureNdkBuild*` 后还原 JSON 路径，已验证正常 `gradlew.bat assembleDebug` 入口构建通过。
- 需真机/图形环境验收：GPU GLB 深度/遮挡/像素、AGSL 各向异性光照与色泽、MapLibre 首页底栏折射、真实账号教务/学习通/通知/寝室电费、小组件 Launcher 排版、更新安装流程。