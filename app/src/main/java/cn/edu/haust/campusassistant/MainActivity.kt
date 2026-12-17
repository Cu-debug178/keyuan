package cn.edu.haust.campusassistant

import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.core.datastore.GlassMode as PrefGlassMode
import cn.edu.haust.campusassistant.core.datastore.ThemeMode
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.theme.CampusChargeTheme
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalCapability
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.ui.CampusChargeApp
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {

    /** 正在等待系统 POST_NOTIFICATIONS 权限弹窗结果的协程（#07）。 */
    private var permissionContinuation: CancellableContinuation<Boolean>? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val continuation = permissionContinuation
            permissionContinuation = null
            if (continuation != null && continuation.isActive) continuation.resume(granted)
        }

    private var screenHealRegistered = false
    private var lastScreenHealAt = 0L

    private val screenHealReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
            if (ctx == null || intent == null) return
            val nowUp = android.os.SystemClock.uptimeMillis()
            // 原仓 MainActivity.java:186-207：亮屏/解锁按 3 秒去抖即时补刷实况/课程边界。
            if (nowUp - lastScreenHealAt < 3_000L) return
            lastScreenHealAt = nowUp
            val appContext = ctx.applicationContext
            runCatching {
                val now = System.currentTimeMillis()
                if (CoursePushRuntime.shouldHealOnScreen(CoursePushRuntime.config(appContext), CoursePushRuntime.sessions(appContext), now)) {
                    CoursePushRuntime.refresh(appContext)
                }
            }
        }
    }

    private fun registerScreenSelfHeal() {
        if (screenHealRegistered) return
        screenHealRegistered = runCatching {
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_ON)
                addAction(android.content.Intent.ACTION_USER_PRESENT)
            }
            appContext().registerReceiver(screenHealReceiver, filter)
            true
        }.getOrDefault(false)
    }

    private fun appContext(): android.content.Context = applicationContext

    /** 原仓 applyExcludeFromRecents：按偏好控制最近任务是否排除当前任务。 */
    private fun applyExcludeFromRecents(excluded: Boolean) {
        runCatching {
            val am = getSystemService(android.app.ActivityManager::class.java) ?: return
            am.appTasks.forEach { task -> runCatching { task.setExcludeFromRecents(excluded) } }
        }
    }

    override fun onResume() {
        super.onResume()
        applyExcludeFromRecents(false)
    }

    override fun onStart() {
        super.onStart()
        val app = application as Campus
        app.foreground = true
        app.foregroundFlow.value = true
    }

    override fun onStop() {
        val app = application as Campus
        // 原仓 MainActivity.java:162-167：若开启隐藏最近任务，退后台时排除任务以保护闹钟/实况。
        if (PushRuntime.hideFromRecents(this)) applyExcludeFromRecents(true)
        app.foreground = false
        app.foregroundFlow.value = false
        // 切后台时把埋点队列补发一次（参考端 `charge-track.ts` 的 visibilitychange → flush）
        app.appScope.launch { runCatching { app.flushChargeStatistics() } }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // SplashScreen 必须在 super.onCreate 之前安装，消费 Theme.CampusCharge.Launch
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as Campus
        app.currentActivity = WeakReference(this)
        registerScreenSelfHeal()
        // #12：读取通知点击带来的推送路由（冷启动）
        consumePushRoute(intent)
        setContent {
            val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // DS-01：把持久化的玻璃质感档位注入 CompositionLocal，玻璃组件据此切换渲染分支
            val glassMode = when (prefs.glassMode) {
                PrefGlassMode.REFRACTION -> GlassMode.REFRACTION
                PrefGlassMode.LITE -> GlassMode.LITE
            }
            // DS-02：系统栏图标随主题切换深浅（参考端 `theme.ts:39-47` 的 statusBar 同步）
            LaunchedEffect(darkTheme) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            // DS-09：触觉反馈、设备能力与无障碍减弱动效注入
            var reducedMotion by remember { mutableStateOf(app.capabilities.reducedMotion()) }
            DisposableEffect(app) {
                val scaleUri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        reducedMotion = app.capabilities.reducedMotion()
                    }
                }
                contentResolver.registerContentObserver(scaleUri, false, observer)
                reducedMotion = app.capabilities.reducedMotion()
                onDispose { contentResolver.unregisterContentObserver(observer) }
            }
            CompositionLocalProvider(
                LocalHaptics provides app.haptics,
                LocalCapability provides app.capabilities,
            ) {
                CampusChargeTheme(
                    darkTheme = darkTheme,
                    glassMode = glassMode,
                    reducedMotion = reducedMotion,
                ) {
                    CampusChargeApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // #12：应用已在栈中时点击通知，也要把路由交给 Compose 导航（参考端 MainActivity.java:142）
        consumePushRoute(intent)
    }

    override fun onDestroy() {
        val app = application as Campus
        if (app.currentActivity?.get() === this) app.currentActivity = null
        val pending = permissionContinuation
        permissionContinuation = null
        if (pending != null && pending.isActive) pending.resume(false)
        if (screenHealRegistered) {
            runCatching { applicationContext.unregisterReceiver(screenHealReceiver) }
            screenHealRegistered = false
        }
        super.onDestroy()
    }

    /**
     * #07：请求 Android 13+ 的 `POST_NOTIFICATIONS` 运行时权限。
     *
     * - API 33 以下或权限已授予（含用户已在设置中打开）直接返回 true，不弹窗；
     * - 需要请求时走系统运行时权限弹窗（不再让用户手动去设置里翻）；
     * - Activity 不可用或启动失败返回 false，由调用方回退到系统设置引导。
     */
    suspend fun requestNotificationPermission(): Boolean {
        val app = application as Campus
        val cap = app.capabilities.notifications()
        val permission = cap.permission
        if (permission == null || cap.available) return true
        return withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val previous = permissionContinuation
                permissionContinuation = cont
                if (previous != null && previous.isActive) previous.resume(false)
                cont.invokeOnCancellation {
                    if (permissionContinuation === cont) permissionContinuation = null
                }
                try {
                    notificationPermissionLauncher.launch(permission)
                } catch (_: Throwable) {
                    if (permissionContinuation === cont) permissionContinuation = null
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    /** 把通知栏点击的 `haust_push_route` 取出并写入单例状态；取走后清除 extra 防重复触发。 */
    private fun consumePushRoute(intent: Intent?) {
        val raw = intent?.getStringExtra(PushRuntime.EXTRA_ROUTE) ?: return
        intent.removeExtra(PushRuntime.EXTRA_ROUTE)
        val route = cn.edu.haust.campusassistant.feature.study.PushSchedule.normalizeRoute(raw) ?: return
        (application as Campus).pendingPushRoute.value = route
    }
}
