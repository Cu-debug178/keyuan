package top.qianze.campus

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import top.qianze.campus.core.capability.AndroidPlatformProbe
import top.qianze.campus.core.capability.DeviceCapabilityManager
import top.qianze.campus.core.common.ChargeLiveIsland
import top.qianze.campus.core.common.ChargeTrack
import top.qianze.campus.core.common.ChargeTrack as Track
import top.qianze.campus.core.database.openNoticeStore
import top.qianze.campus.core.database.openSnapshots
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.Vault
import top.qianze.campus.core.network.CampusCookieJar
import top.qianze.campus.core.network.CampusHttpClient
import top.qianze.campus.core.network.ChargeBackend
import top.qianze.campus.feature.notices.NoticeRepository
import top.qianze.campus.feature.study.StudyRepository
import kotlinx.serialization.json.JsonObject

class Campus : Application() {
    @Volatile
    var foreground = false

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val vault by lazy { Vault(this) }
    val prefs by lazy { AppPrefs(this) }
    val db by lazy { openSnapshots(this) }
    val noticeStore by lazy { openNoticeStore(this) }

    /** 设备能力检测唯一入口（业务层禁止写版本号分支，见契约 §10，由 `scripts/check_no_version_check.py` 守）。 */
    val capabilities by lazy { DeviceCapabilityManager(AndroidPlatformProbe(this)) }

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

    val campusCookies by lazy {
        CampusCookieJar { serialized ->
            appScope.launch { vault.write(Vault.KEY_CAMPUS_COOKIES, serialized) }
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
