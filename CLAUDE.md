# CLAUDE.md — Android 端入口（薄壳）

@../campus-docs/STANDARD.md
@../campus-docs/CONTRACT.md
@../campus-docs/AGENTS.md

- **执行清单（先读这个）**：`../campus-docs/STANDARD.md`
- **跨端一致性契约**：`../campus-docs/CONTRACT.md`（页面 IA、令牌、状态色、业务规则、刷新协议、错误码）
- **详细规则**：`../campus-docs/AGENTS.md`
- **本端文档**：`../campus-docs/docs/platforms/android.md`、`../campus-docs/docs/decisions/006-android-anonymous-device-identity.md`。
- **现有代码位置**：本目录**没有 Android 工程**（只有 `.idea/deviceManager.xml` 与本 CLAUDE.md）。业务代码在 `../充电桩/`。

## 已确认的技术决策（用户 2026-12-12 拍板）

- **minSdk 26**（Android 8.0）/ **targetSdk 36**
- **Kotlin + Jetpack Compose**，Material 3
- 对低于 API 36 的系统能力做好兼容与降级
- 扩展 `/api/v1/*`，不为兼容旧接口而限制 App 功能
- 二改 `kexiaomiao`（参考实现在 `../harmony/ref-kexiaomiao/`），替换充电桩业务
- Liquid Glass 风格：参考 `https://liquidglass.onemorethink.dev/`
- 页面结构必须与 HarmonyOS / Web / 小程序保持 `CONTRACT.md` §2 的 IA

## 本端实现约束（来自 CONTRACT.md）

- 插口编号必须用平台原始 ID，禁止 `+1`、禁止按下标重排
- 12 小时文案一律「预计最多充 12 小时」「预计最多剩余 X」
- 满载判定用 `freePorts === 0`，不是占用率 100%
- 能力检测收口到 `DeviceCapabilityManager`，业务层禁止直接写 `Build.VERSION.SDK_INT` 分支
- 凭证存 Keystore + DataStore
- 玻璃仅限 L1/L2 白名单，正文卡一律 L3 实心

## 本端现状（2026-12-13）

- ❌ 无工程：无 `build.gradle` / `settings.gradle` / `AndroidManifest.xml`，业务代码 0 行。
- 📋 已确认待实现：Kotlin + Jetpack Compose、匿名设备身份（ADR-006）。
- ❓ 未定：minSdk / targetSdk / compileSdk、首版范围、地图方案、凭证有效期、应用标识、工程落位。

## 硬约束

- 原生端统一鉴权（ADR-005）未拍板前，不得在此目录新建工程并接入已生产接口（见 `AGENTS.md` §4 #1）。
- 本端不得直连小程序业务接口（`/api/stations` 等在生产实测 401）；唯一可用通道是 `/api/v1/*` + `X-API-Key`，且仅 GET 只读。
- 插口编号必须使用平台原始 ID，不得重排为 1..N，前端展示不得 `+1`。
