package kr.zepick.craftgo.framework.core.data

import java.util.UUID

/** The player's PlayerData is not loaded on this server (not online here). */
class DataNotLoadedException(player: UUID) :
    IllegalStateException("player $player has no data loaded on this server (not online here?)")

/** GlobalData.update kept conflicting with other servers. Nothing was written. */
class DataConflictException(message: String) : RuntimeException(message)

/** A value encodes to more than 1 MiB of JSON. Nothing was written. */
class DataTooLargeException(message: String) : IllegalArgumentException(message)

/**
 * A PlayerData write for a player who is moving to another server. The write was NOT applied:
 * do not swallow this; retry on the player's next server (or give it on their next join).
 */
class PlayerTransferringException(player: UUID) :
    IllegalStateException("player $player is moving to another server; the write was not applied")

/**
 * PlayerData.updateStored: the player is online (here while saving after quit, or on another server).
 * Nothing was written. Ask the server the player is on, or retry in a moment.
 */
class PlayerOnlineException(player: UUID) :
    IllegalStateException("player $player is online on a server; change the value there")
