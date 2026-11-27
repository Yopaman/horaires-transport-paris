package town.pablo.horaires_transports.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * A favourited line+direction (+ bus stop) at a station. [id] = "stationId|lineKey|direction|stopKey"
 * (rows saved before v3 have the older "stationId|lineKey|direction" id and an empty [stopKey]).
 * Line identity (code/colours/mode) is stored so the home screen and widget can render the
 * badge without an extra lookup.
 */
@Entity(tableName = "favorite_lines")
data class FavoriteLine(
    @PrimaryKey val id: String,
    val stationId: String,
    val stationName: String,
    val lineKey: String,
    val lineCode: String,
    val lineColor: Long,
    val lineTextColor: Long,
    val mode: String,
    val direction: String,
    val addedAt: Long,
    /** Normalised bus stop name (see DirectionBoard.stopKey); "" for rail and pre-v3 rows. */
    @ColumnInfo(defaultValue = "") val stopKey: String = "",
    /** Bus stop name to display, when the station has several bus stops. */
    val stopName: String? = null,
)

@Dao
interface FavoriteLineDao {
    @Query("SELECT * FROM favorite_lines ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<FavoriteLine>>

    @Query("SELECT * FROM favorite_lines ORDER BY addedAt ASC")
    suspend fun getAll(): List<FavoriteLine>

    @Query("SELECT * FROM favorite_lines WHERE stationId = :stationId")
    fun observeByStation(stationId: String): Flow<List<FavoriteLine>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(line: FavoriteLine)

    @Query("DELETE FROM favorite_lines WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [FavoriteLine::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteLineDao

    companion object {
        /** v3: favourites remember which bus stop of the station they belong to. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorite_lines ADD COLUMN stopKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE favorite_lines ADD COLUMN stopName TEXT")
            }
        }
    }
}
