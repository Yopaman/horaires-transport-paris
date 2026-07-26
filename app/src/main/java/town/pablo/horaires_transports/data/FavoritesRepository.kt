package town.pablo.horaires_transports.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import town.pablo.horaires_transports.data.local.FavoriteLine
import town.pablo.horaires_transports.data.local.FavoriteLineDao
import town.pablo.horaires_transports.domain.DirectionBoard

class FavoritesRepository(
    private val dao: FavoriteLineDao,
    private val onFavoritesChanged: suspend () -> Unit = {},
) {

    val favorites: Flow<List<FavoriteLine>> = dao.observeAll()

    suspend fun getAll(): List<FavoriteLine> = dao.getAll()

    /** Keys ("lineKey|direction") of the favourited lines at a station, for star toggles. */
    fun stationFavoriteKeys(stationId: String): Flow<Set<String>> =
        dao.observeByStation(stationId).map { list -> list.map { keyOf(it.lineKey, it.direction) }.toSet() }

    suspend fun add(line: FavoriteLine) {
        dao.upsert(line)
        onFavoritesChanged()
    }

    suspend fun remove(id: String) {
        dao.delete(id)
        onFavoritesChanged()
    }

    companion object {
        fun keyOf(lineKey: String, direction: String): String = "$lineKey|$direction"

        fun idOf(stationId: String, lineKey: String, direction: String): String =
            "$stationId|$lineKey|$direction"

        /** Build a [FavoriteLine] row from a board card. */
        fun fromBoard(stationId: String, stationName: String, board: DirectionBoard): FavoriteLine =
            FavoriteLine(
                id = idOf(stationId, board.line.key, board.direction),
                stationId = stationId,
                stationName = stationName,
                lineKey = board.line.key,
                lineCode = board.line.code,
                lineColor = board.line.color,
                lineTextColor = board.line.textColor,
                mode = board.line.mode.name,
                direction = board.direction,
                addedAt = System.currentTimeMillis(),
            )
    }
}
