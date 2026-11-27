package town.pablo.horaires_transports.data

import kotlinx.coroutines.flow.Flow
import town.pablo.horaires_transports.data.local.FavoriteLine
import town.pablo.horaires_transports.data.local.FavoriteLineDao
import town.pablo.horaires_transports.domain.DirectionBoard

class FavoritesRepository(
    private val dao: FavoriteLineDao,
    private val onFavoritesChanged: suspend () -> Unit = {},
) {

    val favorites: Flow<List<FavoriteLine>> = dao.observeAll()

    suspend fun getAll(): List<FavoriteLine> = dao.getAll()

    /** The favourited lines at a station, for star toggles. */
    fun stationFavorites(stationId: String): Flow<List<FavoriteLine>> = dao.observeByStation(stationId)

    suspend fun add(line: FavoriteLine) {
        dao.upsert(line)
        onFavoritesChanged()
    }

    suspend fun remove(id: String) {
        dao.delete(id)
        onFavoritesChanged()
    }

    companion object {
        /** Same format as [DirectionBoard.favKey]. */
        val FavoriteLine.favKey: String get() = "$lineKey|$direction|$stopKey"

        fun idOf(stationId: String, board: DirectionBoard): String = "$stationId|${board.favKey}"

        /**
         * Pairs favourites with the boards they designate: exact (line, direction, stop) match
         * first. A favourite saved before bus boards were split per stop (empty stopKey) then takes
         * the first still-unclaimed board of its line+direction.
         */
        fun matchBoards(favs: List<FavoriteLine>, boards: List<DirectionBoard>): Map<FavoriteLine, DirectionBoard> {
            val byKey = boards.associateBy { it.favKey }
            val result = linkedMapOf<FavoriteLine, DirectionBoard>()
            val claimed = mutableSetOf<String>()
            for (fav in favs) {
                val board = byKey[fav.favKey] ?: continue
                result[fav] = board
                claimed += board.favKey
            }
            for (fav in favs) {
                if (fav in result || fav.stopKey.isNotEmpty()) continue
                val board = boards.firstOrNull {
                    it.line.key == fav.lineKey && it.direction == fav.direction && it.favKey !in claimed
                } ?: continue
                result[fav] = board
                claimed += board.favKey
            }
            return result
        }

        /** Build a [FavoriteLine] row from a board card. */
        fun fromBoard(stationId: String, stationName: String, board: DirectionBoard): FavoriteLine =
            FavoriteLine(
                id = idOf(stationId, board),
                stationId = stationId,
                stationName = stationName,
                lineKey = board.line.key,
                lineCode = board.line.code,
                lineColor = board.line.color,
                lineTextColor = board.line.textColor,
                mode = board.line.mode.name,
                direction = board.direction,
                addedAt = System.currentTimeMillis(),
                stopKey = board.stopKey,
                stopName = board.stopName,
            )
    }
}
