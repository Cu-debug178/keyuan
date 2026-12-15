package cn.edu.haust.campusassistant

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import cn.edu.haust.campusassistant.core.capability.AndroidPlatformProbe
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.capability.HapticPlayer
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import cn.edu.haust.campusassistant.core.common.ChargeTrack
import cn.edu.haust.campusassistant.core.common.ChargeTrack as Track
import cn.edu.haust.campusassistant.core.database.openNoticeStore
import cn.edu.haust.campusassistant.core.database.openSnapshots
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.ChargeBackend
import cn.edu.haust.campusassistant.feature.notices.CardRepository
import cn.edu.haust.campusassistant.feature.notices.NoticeRepository
import cn.edu.haust.campusassistant.feature.study.StudyRepository
import kotlinx.serialization.json.JsonObject

class Campus : Application() {
    @Volatile
    var foreground = false

    /** D11：切回前台 / 联网恢复信号（`CampusChargeApp` 监听后做静默刷新）。 */
    val foregroundFlow = MutableStateFlow(false)
    val networkAvailableFlow = MutableStateFlow(true)

    /**
     * 通知点击待消费的路由（#12）：`MainActivity.onCreate/onNewIntent` 写入，
     * `CampusChargeApp` 消费后导航并清空。取值见 `PushSchedule.ROUTE_*`。
     */
    val pendingPushRoute = MutableStateFlow<String?>(null)

    /** 当前前台 Activity（弱引用），供 #07 运行时通知权限弹窗使用。 */
    @Volatile
    var currentActivity: java.lang.ref.WeakReference<MainActivity>? = null

    /**
     * #07：向用户请求系统通知权限（Android 13+ 走运行时弹窗）。
     * 返回 true 表示已授权；false 表示用户拒绝或无法弹窗（调用方回退到系统设置引导）。
     */
    suspend fun requestNotificationPermission(): Boolean =
        currentActivity?.get()?.requestNotificationPermission() ?: false

    override fun onCreate() {
        super.onCreate()
        // #18：Application 启动即初始化渠道与 app_launch 埋点（此前 onAppCreated 0 调用者）
        runCatching { onAppCreated() }
        appScope.launch {
            // 启动后补发一次队列（`ChargeTrack.flush()` 之前没有任何生产调用者）
            runCatching { chargeTrack.flush() }
            // 15 秒周期补发（对齐参考端 `charge-track.ts` 的 FLUSH_INTERVAL_MS = 15_000）
            while (true) {
                kotlinx.coroutines.delay(15_000L)
                runCatching { chargeTrack.flush() }
            }
        }
    }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val vault by lazy { Vault(this) }
    val campusLogin by lazy { cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory(vault) }
    internal val updates by lazy { cn.edu.haust.campusassistant.ui.screen.UpdateCenter(this, prefs) }
    val prefs by lazy { AppPrefs(this, cn.edu.haust.campusassistant.feature.notices.NoticeRegistry.COLLEGES.map { it.id }.toSet()) }
    val db by lazy { openSnapshots(this) }
    val noticeStore by lazy { openNoticeStore(this) }

    /** 设备能力检测唯一入口（业务层禁止写版本号分支，见契约 §10，由 `scripts/check_no_version_check.py` 守）。 */
    val capabilities by lazy { DeviceCapabilityManager(AndroidPlatformProbe(this)) }

    /** 触觉反馈（DS-09）：设计系统通过 `LocalHaptics` 注入，注入点见 `MainActivity`。 */
    val haptics by lazy { HapticsAdapter(HapticPlayer(this)) }

    /** 暴露给 UI 的 API level 数值（只用于向原生/状态对象传值，不做能力分支）。 */
    fun sdkInt(): Int = capabilities.sdkInt()

    val deviceStore by lazy { VaultDeviceStore(vault) }

    /** 自建充电后端客户端（`https://charge.qianze.top/api/v1/`，匿名设备凭证）。 */
    val chargeBackend: ChargeBackend by lazy {
        ChargeBackend(
            baseUrl = BuildConfig.CHARGE_BASE,
            store = deviceStore,
            platform = "android",
            appVersion = BuildConfig.VERSION_NAME,
            deviceModel = android.os.Build.MODEL.orEmpty(),
            clientSource = "kexiaomiao-android",
            visitorId = { chargeTrack.visitorId },
        )
    }

    /** 埋点队列（匿名访客 ID + 白名单事件，绝不带坐标/学号/令牌）。 */
    val chargeTrack: Track.Tracker by lazy {
        Track.Tracker(
            send = { payload -> chargeBackend.trackEvents(payload.toJson()) },
            storage = PrefsTrackStorage(this),
            device = "android",
            source = "kexiaomiao-android",
        )
    }

    val chargeStore by lazy { ChargeStore(this) }
    val chargeLivePrefs by lazy { ChargeLivePrefs(this) }
    val chargeLive by lazy { ChargeLiveController(this) }

    /** 灵动岛当前监控目标（由原生层/前台服务写入；null 表示未监控）。 */
    @Volatile
    var chargeLiveTarget: ChargeLiveIsland.Target? = null

    /** 旧接口兼容字段（部分旧页面仍引用 `app.api` 的只读能力，新代码一律走 `chargeBackend`）。 */
    val reminders by lazy { Reminders(this) }
    val charge by lazy { Charging(this) }
    val study by lazy { StudyRepository(campusHttp, db, vault, prefs) }
    val notices by lazy { NoticeRepository(campusHttp, noticeStore) }

    /** N-02：校园卡余额（i 科大首页卡片，只读，不发起任何支付）。 */
    val card by lazy { CardRepository(campusHttp, db) }
    val dormPower by lazy { DormPowerRepository(campusHttp, vault, db) }
    internal val homeRefresh by lazy { HomeRefresh(this) }
    /** v0.3.5 河科汇资料库仓库（独立 OkHttp，不带校园 / 充电凭据；缓存落 Room Snapshots）。 */
    val hekehui: cn.edu.haust.campusassistant.feature.hekehui.HekehuiRepository by lazy {
        cn.edu.haust.campusassistant.feature.hekehui.HekehuiRepository(
            storage = object : cn.edu.haust.campusassistant.feature.hekehui.HekehuiRepository.Storage {
                override fun load(key: String): String? = db.load(key)
                override fun save(key: String, value: String) = db.save(key, value)
            },
            bundledCatalogJson = {
                runCatching {
                    assets.open(cn.edu.haust.campusassistant.feature.hekehui.HekehuiConstants.ASSET_CATALOG)
                        .bufferedReader()
                        .use { it.readText() }
                }.getOrNull()
            },
        )
    }

    private val cookieWriteLock = kotlinx.coroutines.sync.Mutex()
    val campusCookies: CampusCookieJar by lazy {
        CampusCookieJar {
            appScope.launch {
                cookieWriteLock.withLock { vault.write(Vault.KEY_CAMPUS_COOKIES, campusCookies.exportJson()) }
            }
        }
    }

    val campusHttp by lazy { CampusHttpClient(campusCookies) }

    /** 应用启动初始化：创建通知渠道、打 app_launch 埋点。 */
    fun onAppCreated() {
        ChargeNotifyChannels.ensureAlertChannel(this)
        ChargeNotifyChannels.ensureLiveChannel(this)
        chargeTrack.track("app_launch", Track.Opts(page = "app"))
    }
}
