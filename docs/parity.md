# 科小喵原生版与参考仓对照

参考端固定为 `asweopqvcbmbko-cmyk/kexiaomiao` 的 `f07e73dbb99e52d14b1b09e1e8d5570c70b5d191`（v0.3.7）。原生端本轮起点为 `e3fa891`。应用身份延续 `cn.edu.haust.campusassistant`、科小喵及原图标。原生版本号沿用 `0.3.6 (42)`。

[参考仓逐文件清单](parity-upstream.csv)覆盖固定提交的 463 个文件。[原生逐文件清单](parity-native.csv)反向列出对应文件和 Git blob，两个索引文件自身从校验中排除。Git blob 相同可证明文件内容相同。对应入口和分支证据分别记在两列。还有运行逻辑与视觉差异待验收。

## 核对和修改

| 范围 | 对应入口 | 已核对的分支或待验收事项 |
| --- | --- | --- |
| 教务 | `android/api.ts`、`eams.ts` → `CampusWebAuthDialog`、`StudyRepository`、`EamsParser` | 教务登录回跳、会话验活后重发课表及考试请求、请求失败时保留上次快照。课表和考试独立结算；一项刷新成功时清除过期登录提示。学校 CAS 续登和空调电费令牌共用五分钟防锁号状态，普通手动刷新只清一般重试冷却。前序在 API 37 模拟器实际登录并得到 13 条课程和 8 条考试，观测到课表和考试的验活重试成功。官方教学周缺失时按已确认的原生策略提示待同步。跨学期和长期失效仍需实测。 |
| 课表和考试 | `Schedule.tsx`、`adapters.ts`、`semester-courses.ts` → `StudyScreen`、`BellSchedule`、`ScheduleExtras` | 课表周区间、断节、冲突、节次时间、考试倒计时有 Kotlin 夹具。真实账号当期缺少官方周次，结课周前后和下学期切换尚未完成真实数据对照。 |
| 首页刷新 | `App.tsx`、`snapshot.ts` → `HomeRefresh`、`CampusChargeApp` | 前台 300 ms、恢复联网 1200 ms 的防抖。恢复联网追加电费校验。学习通在学习页、错误或可重试状态、恢复联网时的待认证状态刷新。两级缓存 TTL 维持 10 分钟与 6 小时。 |
| 通知提示 | `hooks.ts` → `Reminders` | 提示 2400 ms 后消失，连续相同消息重启计时，旧计时器无法清除新消息。前台提醒以成功进入提示条为确认条件。 |
| 校园卡和宿舍电费 | `card.ts`、`dorm-electricity.ts` → `CardRepository`、`CampusHiddenBrowser`、`DormPower`、`HomeServices` | 对齐「一卡通」及货币符号的余额提取、全局与 WebView 分支的提取次序、房间验证、电费错误及欠费提示。仍需用真实同一寝室、同一时间的读数比较。 |
| 学习通和通知正文 | `chaoxing.ts`、`chaoxing-auth.ts`、`notices.ts` → `ChaoxingParser`、`ChaoxingRules`、`StudyRepository`、`NoticeRepository` | 现有夹具覆盖作业、考试筛选与恢复策略，以及通知正文缓存。线上验证码、会话长期失效、正文外链和附件现场仍有待验收分支。 |
| 桌面小组件 | `WidgetSettingsView.tsx`、`campus-widget.ts`、`CampusWidgetStore.java` → `WidgetSettingsScreen`、`AcademicWidgets` | 新增今日课表、整周课表和校园状态接收器、设置入口、离线 Room 快照、按状态变更刷新以及原版课程配色和周末列规则。已对照添加尺寸、预览、背景渐变及边缘高光；Glance 的文本排版和宿主测量仍存在差异。 |
| 课程与充电实况 | `XiaomiFocusIslandHelper.java` → `XiaomiFocusIsland` | 端口实况与课程实况共用 HyperOS 焦点通知结构。课程实况对齐课前与课中进度、课间短胶囊、下课倒计时、勿扰授权及取消提醒入口。Android 16+ 走原生进度通知分支，焦点通知待 HyperOS 真机验证。 |
| 充电桩 | `ChargersPage.tsx`、`charge-*.ts` → `ChargerListScreen`、`ChargeStore`、`ChargeNotifyPoller` | 列表、站点和端口使用同数据夹具；按原样式调整站点标题、运营商标签和设备数量标签字重及行高。设备鉴权和读写继续接自有 `charge.qianze.top/api/v1`。生产收藏和提醒写入无需为视觉验收触发。 |
| 底栏玻璃 | `glass-lens.tsx`、`engine.ts` → `GlassTabBar`、`GlassLens`、`GlassEffects`、`GlassBackdrop` | 选中项按压、拖动和落位使用参考弹簧参数，减少动态效果时立即定位，轻量档保留轻量动画。Web 着色器和原生 AGSL/图层采样仍有参数与光照分支差异，尚无逐帧像素对齐结果。 |
| 地图 | `KaiyuanMap.tsx`、`campus-3d-style.ts`、`kaiyuan-3d-models.ts` → `MapLibreCampusView`、`CampusMapStyle`、`CampusMapView` | 开元精细模型渲染是缺项。原仓 13 个 GLB 分三批载入并拥有夜景发光；两份模型 JSON 也无对应实现。原生当前用 MapLibre 挤出建筑或 Canvas 后备。Android MapLibre 的自定义层入口要求 native host 指针，当前工程没有该渲染器。 |
| 更新 | `updater.ts` → `UpdateScreen`、`UpdateCenter` | 稳定/Beta 选择、同名版本号按构建号判断、历史记录去重排序、跨版本日志聚合。安装继续校验 APK 哈希和应用身份。 |
| 独立桌面与独立河科汇 | `apps/desktop`、`apps/hekehui` | Electron 适配器和手机业务入口的关系已登记。科小喵内置河科汇资料模块对应 Web 端 `HekehuiHub.tsx`，独立河科汇的启动、专用原生桥和 OTA 属于另一应用。 |
| 配置、原型与交付 | `infra`、`prototype`、构建和发布脚本、文档 | 清单覆盖文件和相关入口。构建、签名与部署环境各自独立。 |

## 运行验证

- 参考仓直接运行 Node 测试。离线逻辑、充电后端、第二阶段与充电埋点通过；地图样式 6 项通过。
- 原生执行 `gradlew.bat assembleDebug testDebugUnitTest --console=plain --max-workers=2`。642 项单测通过，0 失败、0 错误、0 跳过。
- `scripts/check_no_version_check.py` 与 `git diff --check` 通过。
- API 37 模拟器覆盖安装成功，系统识别三个新桌面小组件，「今日课表」拉起 Launcher 添加确认框。
