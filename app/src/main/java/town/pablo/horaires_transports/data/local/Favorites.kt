package town.pablo.horaires_transports.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * A favourited line+direction at a station. [id] = "stationId|lineKey|direction".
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

@Database(entities = [FavoriteLine::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteLineDao
}
