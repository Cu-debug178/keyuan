package top.qianze.campus

import android.app.*
import android.content.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import kotlinx.serialization.json.*
import top.qianze.campus.core.model.*
import top.qianze.campus.core.capability.*

fun devicePortKey(s:Station,c:Connector)="port:"+s.provider+":"+s.id+":"+c.connectorId

class Reminders(private val app:Campus) {
    val favorites=MutableStateFlow<Set<String>>(emptySet())
    val subscriptions=MutableStateFlow<Map<String,String>>(emptyMap())
    val banner=MutableStateFlow("")
    val permitted get()=DeviceCapabilityManager(AndroidPlatformProbe(app)).notifications()
    val manager=app.getSystemService(NotificationManager::class.java)
    private val mutex=Mutex()
    private val changes=Mutex()
    private val path="notify/subscriptions"

    private fun decode(f:JsonObject,n:JsonObject) {
        favorites.value=f.array("items").map { it.str("key") }.toSet()
        subscriptions.value=n.array("items").associate { it.str("favKey") to (it.str("name")+" "+it.str("connectorId")) }
    }
    suspend fun sync()=withContext(Dispatchers.IO) {
        changes.withLock {
            runCatching { decode(Json.parseToJsonElement(app.db.load("favorites")!!).jsonObject,
                Json.parseToJsonElement(app.db.load(path)!!).jsonObject) }
            runCatching { fetch() }
        }
    }
    private fun fetch() {
        val f=app.api.call("favorites")
        val n=app.api.call(path)
        app.db.save("favorites",f.toString())
        app.db.save(path,n.toString())
        decode(f,n)
        scheduleReminders(app,n.array("items").isNotEmpty())
    }
    suspend fun toggle(site:Station,port:Connector?,notify:Boolean) {
        val key=if(port==null)site.key else devicePortKey(site,port)
        val target=if(notify) path else "favorites"
        val active=if(notify) key in subscriptions.value else key in favorites.value
        if(active) return cancel(key,target)
        val body=buildJsonObject {
            put("key",key);put("areaId",site.areaId);put("provider",site.provider);put("name",site.name)
            put("providerName",operatorName(site.provider))
            putJsonArray("stationIds") {app.charge.feed.value.devices.filter { it.key==site.key }.forEach { add(it.id) }}
            if(port!=null){put("kind","port");put("stationId",site.id);put("connectorId",port.connectorId)}
        }
        change {app.api.call(target,"POST",body)}
    }
    suspend fun cancel(key:String,target:String=path) = change {
        app.api.call(target,"DELETE",query=mapOf("key" to key))
    }
    private suspend fun change(action:()->Unit) = withContext(Dispatchers.IO) {
        changes.withLock {
            try {action();fetch();banner.value="已同步"}
            catch(e:Exception){banner.value="同步失败，请检查网络后重试"}
        }
    }
    // Do not acknowledge an event when the user has disabled notifications.
    suspend fun poll(inApp:Boolean=false)=withContext(Dispatchers.IO) {
        mutex.withLock {
            if(subscriptions.value.isEmpty() && app.db.load(path)==null) return@withLock
            val rows=app.api.call("notify/pending").array("items")
            if(rows.isEmpty()) return@withLock
            val channel="charger_free"
            manager.createNotificationChannel(NotificationChannel(channel,"充电口空闲",NotificationManager.IMPORTANCE_DEFAULT))
            val ids=mutableListOf<Long>()
            for(row in rows) {
                val id=row.str("id").toLong()
                val message=row.str("body")
                if(app.db.load("shown:$id")==null) {
                    if(inApp && app.foreground) {
                        if(banner.value.isNotEmpty()) break
                        banner.value=message
                    }
                    else {
                        if(!permitted.available||!manager.areNotificationsEnabled()||manager.getNotificationChannel(channel)?.importance==0) continue
                        val intent=PendingIntent.getActivity(app,0,Intent(app,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
                        manager.notify("campus:$id",1,NotificationCompat.Builder(app,channel)
                            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(row.str("title"))
                            .setContentText(message).setContentIntent(intent).setAutoCancel(true).setOnlyAlertOnce(true).build())
                    }
                    app.db.save("shown:$id","1")
                }
                ids.add(id)
            }
            if(ids.isNotEmpty()) app.api.call("notify/pending/ack","POST",buildJsonObject {putJsonArray("ids"){ids.forEach{add(it)}}})
        }
    }
}

fun operatorName(code:String)=when(code){"zzsx"->"双新电器";"isfdz"->"大功率";"lyy","leyaoyao"->"乐摇摇";else->"充电桩平台"}
