package cn.edu.haust.campusassistant

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.core.capability.AndroidPlatformProbe
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.capability.HapticPlayer
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import cn.edu.haust.campusassistant.core.common.ChargeTrack
import cn.edu.haust.campusassistant.core.common.ChargeTrack as Track
import cn.edu.haust.campusassistant.core.database.openNoticeStore
import cn.edu.haust.campusassistant.core.database.openSnapshots
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusHiddenBrowser
import cn.edu.haust.campusassistant.core.network.CampusRelogin
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import cn.edu.haust.campusassistant.core.network.SchoolHomeInfo
import cn.edu.haust.campusassistant.core.network.ChargeApiError
import cn.edu.haust.campusassistant.core.network.ChargeBackend
import cn.edu.haust.campusassistant.core.network.AppEventName
import cn.edu.haust.campusassistant.core.network.DauReporter
import cn.edu.haust.campusassistant.core.network.DauScreen
import cn.edu.haust.campusassistant.core.network.StatisticsConsent
import cn.edu.haust.campusassistant.core.network.StatisticsGate
import cn.edu.haust.campusassistant.core.network.UmamiDauTransport
import cn.edu.haust.campusassistant.feature.notices.CardRepository
import cn.edu.haust.campusassistant.feature.notices.NoticeRepository
import cn.edu.haust.campusassistant.feature.notices.NoticeParser
import cn.edu.haust.campusassistant.feature.study.CampusAuthTarget
import cn.edu.haust.campusassistant.feature.study.StudyRepository
import cn.edu.haust.campusassistant.feature.study.campusReloginPage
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
        runCatching { onAppCreated() }
        appScope.launch {
            prefs.preferences.map { it.dauEnabled }.distinctUntilChanged().collect { enabled ->
                applyStatisticsPreference(enabled)
            }
        }
        appScope.launch {
            combine(statisticsState, foregroundFlow) { enabled, visible -> enabled to visible }
                .collect { (enabled, visible) ->
                    if (visible) mainActivityOpened = true
                    if (!enabled || !visible) return@collect
                    if (statisticsGate.claimAppLaunch(visible = true)) {
                        chargeTrack.track("app_launch", Track.Opts(props = mapOf("entry" to "app")))
                    }
                    appScope.launch { flushChargeStatistics() }
                }
        }
        appScope.launch {
            while (true) {
                kotlinx.coroutines.delay(15_000L)
                flushChargeStatistics()
            }
        }
    }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val statisticsConsent = StatisticsConsent()
    private val statisticsGate = StatisticsGate(statisticsConsent)
    private val statisticsState = MutableStateFlow(false)
    private val umamiTransport by lazy { UmamiDauTransport(statisticsConsent) }
    @Volatile private var mainActivityOpened = false
    internal val dau by lazy {
        DauReporter(
            consent = statisticsConsent,
            transport = umamiTransport,
            version = BuildConfig.VERSION_NAME,
            screen = {
                val display = resources.displayMetrics
                DauScreen((display.widthPixels / display.density).toInt(), (display.heightPixels / display.density).toInt())
            },
            lastSentDay = { prefs.lastDauDay() },
            rememberDay = { day -> prefs.markDauDay(day) },
        )
    }

    internal fun trackAppEvent(event: AppEventName) {
        appScope.launch { dau.track(event) }
    }

    internal fun disableStatisticsNow() = applyStatisticsPreference(false)

    internal fun setOnboardingReady(ready: Boolean) {
        statisticsGate.setOnboardingReady(ready)
        statisticsState.value = statisticsGate.isActive
    }

    private fun applyStatisticsPreference(enabled: Boolean) {
        val shouldClear = statisticsGate.setPreferenceEnabled(enabled)
        if (shouldClear) {
            umamiTransport.clearCache()
            chargeTrack.clear()
        }
        statisticsState.value = statisticsGate.isActive
    }

    internal suspend fun setStatisticsEnabled(enabled: Boolean) {
        if (!enabled) applyStatisticsPreference(false)
        prefs.setDauEnabled(enabled)
        if (enabled) applyStatisticsPreference(true)
    }

    internal suspend fun flushChargeStatistics() {
        if (!mainActivityOpened) return
        statisticsConsent.ticket()?.let { statisticsConsent.whileEnabled(it) { chargeTrack.flush() } }
    }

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
            visitorId = { chargeTrack.visitorId.takeIf { statisticsConsent.enabled } },
            statisticsAllowed = { statisticsConsent.enabled },
        )
    }

    /** 埋点队列（匿名访客 ID + 白名单事件，绝不带坐标/学号/令牌）。 */
    val chargeTrack: Track.Tracker by lazy {
        Track.Tracker(
            send = { payload ->
                try {
                    chargeBackend.trackEvents(payload.toJson())
                } catch (failure: ChargeApiError) {
                    throw Track.FailureException(failure.status, failure.code, failure)
                }
            },
            storage = PrefsTrackStorage(this),
            device = "android",
            source = "kexiaomiao-android",
            statisticsAllowed = { statisticsConsent.enabled },
            onThresholdReached = { appScope.launch { flushChargeStatistics() } },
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
    internal val campusBrowser by lazy { CampusHiddenBrowser(this, campusCookies) }
    val study by lazy {
        StudyRepository(
            campusHttp, db, vault, prefs,
            loadEamsInBrowser = campusBrowser::fetchEamsTableHtml,
            readSchoolHome = campusBrowser::readSchoolHomeInfo,
            verifySchoolSession = campusBrowser::verifySchoolSession,
            renewClassroomToken = { (casTokenAuth.fetchIdToken() as? CasTokenResult.Success)?.token },
        )
    }
    val notices by lazy {
        NoticeRepository(campusHttp, noticeStore).apply {
            webviewBodyLoader = { url, title ->
                campusBrowser.loadNoticeHtml(url)?.let { page ->
                    withContext(Dispatchers.Default) {
                        NoticeParser.parseNoticeBodyHtml(page.html, page.url, expectedTitle = title)
                    }
                }
            }
        }
    }

    /** N-02：校园卡余额（i 科大首页卡片，只读，不发起任何支付）。 */
    val card by lazy { CardRepository(campusHttp, db, webFetcher = campusBrowser::fetchCardBalance) }
    val casTokenAuth by lazy { CasTokenAuth(vault, campusLogin) }
    val aircon by lazy { AirconElectricityRepository(casTokenAuth, vault, db) }
    val dormPower by lazy {
        DormPowerRepository(
            campusHttp, vault, db, casTokenAuth,
            browserSession = campusBrowser::ensureCwpaySession,
            browserPost = campusBrowser::cwpayPost,
        )
    }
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

    private val schoolLoginLock = kotlinx.coroutines.sync.Mutex()

    internal suspend fun readSchoolSessionAccount() =
        vault.read(Vault.KEY_SCHOOL_SESSION_ACCOUNT) ?: campusLogin.load(CampusAccount.SCHOOL)?.account

    internal suspend fun acceptSchoolSession(incoming: CampusCookieJar, info: SchoolHomeInfo) = schoolLoginLock.withLock {
        // Confirm that the isolated login session can reach EAMS before replacing any saved account.
        val verify = campusBrowser.verifySchoolSession(incoming)
        if (!verify.verified) {
            val failure = verify.failure ?: cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure.UNKNOWN
            cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(
                stage = "accept_school_session",
                url = if (verify.finalHost.isNotBlank()) "https://${verify.finalHost}${verify.finalPath}" else "",
                outcome = "rejected",
                reason = failure.name,
            )
            throw cn.edu.haust.campusassistant.core.network.SchoolSessionVerifyException(
                failure = failure,
                message = "教务会话尚未通过校验 (${failure.name})",
            )
        }
        val eamsInfo = verify.info
        require(info.account.isBlank() || eamsInfo.account.isBlank() || info.account == eamsInfo.account)
        val verified = SchoolHomeInfo(
            studentName = eamsInfo.studentName.ifBlank { info.studentName },
            currentWeek = eamsInfo.currentWeek.takeIf { it > 0 } ?: info.currentWeek,
            account = eamsInfo.account.ifBlank { info.account },
        )
        val previous = readSchoolSessionAccount()
        val different = previous != null && verified.account.isNotBlank() && verified.account != previous
        if (different) {
            campusBrowser.invalidateSchoolSession()
            study.clearSchoolAccountData()
            card.clearCache()
            dormPower.clearReadingCache()
            aircon.clearReadingCache()
            homeRefresh.clearCache()
            campusLogin.erase(CampusAccount.SCHOOL)
            CampusWebSession.clear(CampusWebSession.Realm.SCHOOL)
            campusCookies.clearHostSuffix("haust.edu.cn")
        }
        val eamsHost = "jwgl-haust-edu-cn-s.haust.edu.cn"
        cookieWriteLock.withLock {
            if (incoming.hasCookieForHost(eamsHost)) campusCookies.clearHostSuffix(eamsHost)
            campusCookies.mergeRealmFrom(incoming, CampusWebSession.Realm.SCHOOL.hosts)
            vault.write(Vault.KEY_CAMPUS_COOKIES, campusCookies.exportJson())
        }
        if (verified.account.isNotBlank()) vault.write(Vault.KEY_SCHOOL_SESSION_ACCOUNT, verified.account)
        cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(
            stage = "accept_school_session",
            url = if (verify.finalHost.isNotBlank()) "https://${verify.finalHost}${verify.finalPath}" else CampusHiddenBrowser.EAMS_HOME,
            cookieNames = campusCookies.cookiesForRealm(CampusWebSession.Realm.SCHOOL.hosts).map { it.name },
            outcome = "persisted",
            reason = "week=${verified.currentWeek}",
        )
        study.updateSchoolIdentity(verified)
    }

    internal suspend fun resetElectricitySession() {
        casTokenAuth.clearFailCooldown()
        aircon.clearSession()
        dormPower.sessionChanged(refreshReading = false)
    }

    internal suspend fun recoverCampus(target: CampusAuthTarget): CampusRelogin = schoolLoginLock.withLock {
        val realm = if (target == CampusAuthTarget.CHAOXING) CampusAccount.CHAOXING else CampusAccount.SCHOOL
        if (realm == CampusAccount.CHAOXING && study.silentReloginBlock() != null) return@withLock CampusRelogin.UNAVAILABLE
        val credentials = campusLogin.reserveRecovery(realm) ?: return@withLock CampusRelogin.UNAVAILABLE
        val page = campusReloginPage(target)
        val result = try {
            if (realm == CampusAccount.SCHOOL) campusBrowser.silentReloginSchool(credentials.account, credentials.password, page)
            else campusBrowser.silentReloginChaoxing(credentials.account, credentials.password, page)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CampusRelogin.UNAVAILABLE
        }
        cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(
            stage = "recover_campus",
            url = target.startUrl,
            outcome = result.name,
        )
        when (result) {
            CampusRelogin.SUCCESS -> campusLogin.confirmed(realm, null, true)
            CampusRelogin.CHALLENGE, CampusRelogin.CREDENTIALS_REJECTED -> campusLogin.blockRecovery(realm)
            CampusRelogin.UNAVAILABLE -> Unit
        }
        result
    }

    /** 应用启动初始化通知渠道。统计等隐私偏好加载后再决定。 */
    fun onAppCreated() {
        ChargeNotifyChannels.ensureAlertChannel(this)
        ChargeNotifyChannels.ensureLiveChannel(this)
    }
}
