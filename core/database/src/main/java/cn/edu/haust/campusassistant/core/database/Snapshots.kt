package cn.edu.haust.campusassistant.core.database

import android.content.Context

interface Snapshots {
    fun load(key: String): String?
    fun save(key: String, data: String)
    fun remove(key: String)
    fun removeCampus()
    fun keysStartingWith(prefix: String): List<String>
}

data class CachedNotice(
    val key: String,
    val source: String,
    val sourceName: String,
    val id: String,
    val title: String,
    val date: String,
    val dept: String,
    val url: String,
    val mirrorUrl: String = "",
    val cachedAt: Long = 0L,
)

data class CachedNoticeBody(
    val key: String,
    val title: String,
    val date: String,
    val dept: String,
    val paragraphsJson: String,
    val imagesJson: String,
    val attachmentsJson: String,
    val url: String,
    val fetchedAt: Long = 0L,
    val expectedTitle: String = "",
    val bodyVersion: Int = 0,
)

interface NoticeStore {
    fun listAll(): List<CachedNotice>
    fun listKeys(): Set<String>
    fun upsertNotices(items: List<CachedNotice>, maxItems: Int = 300)
    fun getBody(key: String): CachedNoticeBody?
    fun saveBody(body: CachedNoticeBody)
    fun clearAll()
}

fun openSnapshots(context: Context): Snapshots = openDatabase(context.applicationContext)

fun openNoticeStore(context: Context): NoticeStore = openNoticeDatabase(context.applicationContext)
