package top.qianze.campus

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import top.qianze.campus.core.database.openNoticeStore
import top.qianze.campus.core.database.openSnapshots
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.Vault
import top.qianze.campus.core.network.CampusCookieJar
import top.qianze.campus.core.network.CampusHttpClient
import top.qianze.campus.core.network.ChargeApi
import top.qianze.campus.feature.notices.NoticeRepository
import top.qianze.campus.feature.study.StudyRepository

class Campus : Application() {
    @Volatile
    var foreground = false

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val vault by lazy { Vault(this) }
    val prefs by lazy { AppPrefs(this) }
    val db by lazy { openSnapshots(this) }
    val noticeStore by lazy { openNoticeStore(this) }

    val api by lazy {
        ChargeApi(
            url = BuildConfig.CHARGE_BASE,
            read = { runBlocking { vault.read(Vault.KEY_DEVICE_TOKEN) } },
            save = { runBlocking { vault.write(Vault.KEY_DEVICE_TOKEN, it) } },
            readUid = { runBlocking { vault.read(Vault.KEY_DEVICE_UID) } },
            saveUid = { runBlocking { vault.write(Vault.KEY_DEVICE_UID, it) } },
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    val campusCookies by lazy {
        CampusCookieJar { serialized ->
            appScope.launch { vault.write(Vault.KEY_CAMPUS_COOKIES, serialized) }
        }
    }

    val campusHttp by lazy { CampusHttpClient(campusCookies) }

    val reminders by lazy { Reminders(this) }
    val charge by lazy { Charging(this) }
    val study by lazy { StudyRepository(campusHttp, db, vault, prefs) }
    val notices by lazy { NoticeRepository(campusHttp, noticeStore) }
}
