package cn.edu.haust.campusassistant.core.database

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction

@Entity(tableName = "snapshots")
data class Snapshot(
    @PrimaryKey val id: String,
    val body: String,
)

@Entity(tableName = "notices")
data class NoticeEntity(
    @PrimaryKey val key: String,
    val source: String,
    val sourceName: String,
    val noticeId: String,
    val title: String,
    val date: String,
    val dept: String,
    val url: String,
    val mirrorUrl: String,
    val cachedAt: Long,
)

@Entity(tableName = "notice_bodies")
data class NoticeBodyEntity(
    @PrimaryKey val key: String,
    val title: String,
    val date: String,
    val dept: String,
    val paragraphsJson: String,
    val imagesJson: String,
    val attachmentsJson: String,
    val url: String,
    val fetchedAt: Long,
    @ColumnInfo(defaultValue = "''") val expectedTitle: String,
    @ColumnInfo(defaultValue = "0") val bodyVersion: Int,
)

@Dao
interface Records {
    @Query("SELECT body FROM snapshots WHERE id = :id")
    fun load(id: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun save(record: Snapshot)

    @Query("DELETE FROM snapshots WHERE id = :id")
    fun delete(id: String)

    @Query("DELETE FROM snapshots WHERE id LIKE 'school:%' OR id LIKE 'chaoxing:%' OR id LIKE 'classroom:%'")
    fun clearCampus()

    @Query("SELECT id FROM snapshots WHERE substr(id,1,length(:prefix)) = :prefix")
    fun keysStartingWith(prefix: String): List<String>
}

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notices ORDER BY date DESC, cachedAt DESC")
    fun listAll(): List<NoticeEntity>

    @Query("SELECT `key` FROM notices")
    fun listKeys(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(items: List<NoticeEntity>)

    @Query(
        """
        DELETE FROM notices WHERE `key` NOT IN (
            SELECT `key` FROM notices ORDER BY date DESC, cachedAt DESC LIMIT :maxItems
        )
        """,
    )
    fun trimTo(maxItems: Int)

    @Query("DELETE FROM notice_bodies WHERE `key` NOT IN (SELECT `key` FROM notices)")
    fun pruneOrphanBodies()

    @Transaction
    fun upsertAndTrim(items: List<NoticeEntity>, maxItems: Int) {
        if (items.isNotEmpty()) insertAll(items)
        trimTo(maxItems)
        pruneOrphanBodies()
    }

    @Query("SELECT * FROM notice_bodies WHERE `key` = :key")
    fun getBody(key: String): NoticeBodyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveBody(body: NoticeBodyEntity)

    @Query("DELETE FROM notices")
    fun deleteAllNotices()

    @Query("DELETE FROM notice_bodies")
    fun deleteAllBodies()
}

@Database(
    entities = [Snapshot::class, NoticeEntity::class, NoticeBodyEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class CampusDB : RoomDatabase() {
    abstract fun records(): Records
    abstract fun notices(): NoticeDao

    companion object {
        private val noticeIdentityMigration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notice_bodies ADD COLUMN expectedTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notice_bodies ADD COLUMN bodyVersion INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile
        private var instance: CampusDB? = null

        fun get(context: Context): CampusDB =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CampusDB::class.java,
                    "campus.db",
                )
                    .addMigrations(noticeIdentityMigration)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}

internal fun openDatabase(context: Context): Snapshots {
    val records = CampusDB.get(context).records()
    return object : Snapshots {
        override fun load(key: String) = records.load(key)
        override fun save(key: String, data: String) = records.save(Snapshot(key, data))
        override fun remove(key: String) = records.delete(key)
        override fun removeCampus() = records.clearCampus()
        override fun keysStartingWith(prefix: String) = records.keysStartingWith(prefix)
    }
}

internal fun openNoticeDatabase(context: Context): NoticeStore {
    val dao = CampusDB.get(context).notices()
    return object : NoticeStore {
        override fun listAll(): List<CachedNotice> = dao.listAll().map {
            CachedNotice(
                key = it.key,
                source = it.source,
                sourceName = it.sourceName,
                id = it.noticeId,
                title = it.title,
                date = it.date,
                dept = it.dept,
                url = it.url,
                mirrorUrl = it.mirrorUrl,
                cachedAt = it.cachedAt,
            )
        }

        override fun listKeys(): Set<String> = dao.listKeys().toSet()

        override fun upsertNotices(items: List<CachedNotice>, maxItems: Int) {
            val now = System.currentTimeMillis()
            dao.upsertAndTrim(
                items.map {
                    NoticeEntity(
                        key = it.key,
                        source = it.source,
                        sourceName = it.sourceName,
                        noticeId = it.id,
                        title = it.title,
                        date = it.date,
                        dept = it.dept,
                        url = it.url,
                        mirrorUrl = it.mirrorUrl,
                        cachedAt = if (it.cachedAt > 0L) it.cachedAt else now,
                    )
                },
                maxItems,
            )
        }

        override fun getBody(key: String): CachedNoticeBody? = dao.getBody(key)?.let {
            CachedNoticeBody(
                key = it.key,
                title = it.title,
                date = it.date,
                dept = it.dept,
                paragraphsJson = it.paragraphsJson,
                imagesJson = it.imagesJson,
                attachmentsJson = it.attachmentsJson,
                url = it.url,
                fetchedAt = it.fetchedAt,
                expectedTitle = it.expectedTitle,
                bodyVersion = it.bodyVersion,
            )
        }

        override fun saveBody(body: CachedNoticeBody) {
            dao.saveBody(
                NoticeBodyEntity(
                    key = body.key,
                    title = body.title,
                    date = body.date,
                    dept = body.dept,
                    paragraphsJson = body.paragraphsJson,
                    imagesJson = body.imagesJson,
                    attachmentsJson = body.attachmentsJson,
                    url = body.url,
                    fetchedAt = if (body.fetchedAt > 0L) body.fetchedAt else System.currentTimeMillis(),
                    expectedTitle = body.expectedTitle,
                    bodyVersion = body.bodyVersion,
                ),
            )
        }

        override fun clearAll() {
            dao.deleteAllBodies()
            dao.deleteAllNotices()
        }
    }
}
