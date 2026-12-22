package kr.zepick.craftgo.framework.core.data

import kotlinx.serialization.KSerializer
import kr.zepick.craftgo.framework.core.redis.Subscription
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * One module's data namespace (`CraftGO.data(module)`). Every value has a name the module picks;
 * names are unique within the module: `[a-z0-9_-]{1,64}`.
 *
 * Values are stored as JSON made by kotlinx.serialization. Adding a field with a default is safe;
 * removed fields are ignored when old values are read. Renaming a field or changing its type is
 * the module's responsibility.
 */
interface ModuleData {
    /**
     * Per-player document, kept in memory while the player is on this server. Declare it in
     * `onReady` (before players can log in); later calls throw IllegalStateException.
     * Declaring the same name twice throws IllegalArgumentException.
     */
    fun <T : Any> player(name: String, serializer: KSerializer<T>, default: () -> T): PlayerData<T>

    /** Key-value documents all servers share. May be declared any time. */
    fun <T : Any> global(name: String, serializer: KSerializer<T>): GlobalData<T>

    /** Integers many servers change at once. May be declared any time. */
    fun counter(name: String): Counter

    /**
     * Records that pile up per player (inventory snapshots, trade logs; API 8, P17). May be declared
     * any time; methods work from onReady on.
     */
    fun history(name: String): PlayerHistory

    /**
     * Called right before this server saves a player's PlayerData (API 8, P16): every 30 s autosave,
     * quit, and the moment the player moves to another server. Runs on the player's thread
     * (Folia: entity thread), so the hook may read the player's game state and write it into
     * PlayerData with `update`. When the player moves, writes are refused for everything else
     * (isWritable is false) but the hook's writes still go into the handoff save.
     * Keep it short: a save waits for hooks at most 1 s and then saves what it has.
     * One hook per module; calling again replaces it. Not called for saveNow.
     */
    fun beforeSave(hook: (UUID) -> Unit)
}

interface PlayerData<T : Any> {
    /** Current value of a player loaded on this server. Throws [DataNotLoadedException] otherwise. Any thread. */
    operator fun get(player: UUID): T
    fun getOrNull(player: UUID): T?
    fun isLoaded(player: UUID): Boolean

    /**
     * False while the player is moving to another server (writes are refused then), and when the
     * player is not loaded here.
     */
    fun isWritable(player: UUID): Boolean

    /**
     * Changes the value atomically and marks it for saving. [transform] runs under the player's
     * lock, one at a time per player: keep it short and free of side effects. Returns the new value.
     * Throws [PlayerTransferringException] while the player moves to another server (the write is
     * not applied) and [DataTooLargeException] if the value encodes to more than 1 MiB.
     */
    fun update(player: UUID, transform: (T) -> T): T
    fun set(player: UUID, value: T)

    /** Writes the changes so far to the database now. Completes when committed. */
    fun saveNow(player: UUID): CompletableFuture<Unit>

    /**
     * The stored value of a player who is not on this server (a read-only snapshot that may be
     * changing on another server). Null if never saved.
     */
    fun readStored(player: UUID): CompletableFuture<T?>

    /**
     * Changes the stored value of a player who is not online (API 8): takes the player's data lease
     * for a moment, so it never races a server that holds the player. [transform] gets the stored
     * value (or the default) and may run on a CraftGO-DB thread. If the player is loaded here it
     * is the same as update + saveNow. Fails with [PlayerOnlineException] when the player is on
     * another server (or still saving after quitting here): ask that server instead.
     */
    fun updateStored(player: UUID, transform: (T) -> T): CompletableFuture<T>
}

interface GlobalData<T : Any> {
    fun get(key: String): CompletableFuture<T?>
    fun set(key: String, value: T): CompletableFuture<Unit>
    fun delete(key: String): CompletableFuture<Boolean>

    /**
     * Compare-and-swap loop. [transform] may run several times on conflicts, so keep it pure;
     * returning null deletes the key. Fails with [DataConflictException] after 8 conflicts in a row.
     * Completes with the value finally stored.
     */
    fun update(key: String, transform: (T?) -> T?): CompletableFuture<T?>

    /** Keys starting with [prefix], at most [limit] (default 1000, max 10000), sorted. */
    fun keys(prefix: String = "", limit: Int = 1000): CompletableFuture<List<String>>

    /**
     * Called when a value of this store changes on any server (sent after commit). May miss
     * changes: after a Redis reconnect it is called once with `key == null`, meaning "re-read
     * everything". Runs on the CraftGO-Redis thread.
     */
    fun observe(listener: (DataChange) -> Unit): Subscription
}

data class DataChange(val key: String?, val sourceServer: String?)

interface Counter {
    /** 0 if never set. */
    fun get(key: String): CompletableFuture<Long>

    /** Atomic; completes with the new value. */
    fun add(key: String, delta: Long): CompletableFuture<Long>
    fun set(key: String, value: Long): CompletableFuture<Unit>

    /** Highest values first, [limit] at most 1000. */
    fun top(limit: Int): CompletableFuture<List<Pair<String, Long>>>
}

/** One record to add to a [PlayerHistory]. */
data class HistoryRecord(
    /** What the record belongs to, for filtering (e.g. a server group). 0..64 characters. */
    val tag: String = "",
    /** Why it was written (e.g. "auto", "death"). 1..32 characters. */
    val reason: String,
    /** Small numbers to compare or search without reading the body (e.g. item counts). */
    val summary: Map<String, Long> = emptyMap(),
    /** The record itself, usually JSON. Stored gzipped, up to 4 MiB compressed. */
    val body: String,
    /** Free text up to 512 characters. */
    val note: String = "",
)

/** A stored record. [body] is null in lists; [PlayerHistory.read] fills it. [atMs] is the database clock. */
data class HistoryEntry(
    val id: Long,
    val player: UUID,
    val tag: String,
    val reason: String,
    val atMs: Long,
    val server: String,
    val summary: Map<String, Long>,
    val note: String,
    val body: String?,
)

/**
 * Per-player records that pile up (API 8, P17), in the table cg_player_history. Ids grow with time.
 * Any server may write any player's history. All methods run on CraftGO-DB threads.
 */
interface PlayerHistory {
    /** Adds a record; completes with its id. */
    fun append(player: UUID, record: HistoryRecord): CompletableFuture<Long>

    /** Newest first, without bodies. [beforeId] pages back; [tag] filters. [limit] 1..1000. */
    fun list(player: UUID, tag: String? = null, beforeId: Long? = null, limit: Int = 50): CompletableFuture<List<HistoryEntry>>

    /** One record with its body, or null. */
    fun read(id: Long): CompletableFuture<HistoryEntry?>

    /** Records of every player written at or after [atMs], oldest first, without bodies. [afterId] pages on. */
    fun since(atMs: Long, tag: String? = null, afterId: Long? = null, limit: Int = 1000): CompletableFuture<List<HistoryEntry>>

    /** Players that have records, sorted; [afterPlayer] pages on. For clean-up sweeps. */
    fun players(afterPlayer: UUID? = null, limit: Int = 1000): CompletableFuture<List<UUID>>

    /** Deletes records by id; completes with how many were deleted. */
    fun delete(ids: Collection<Long>): CompletableFuture<Int>

    /** Replaces a record's note. False if there is no such record. */
    fun setNote(id: Long, note: String): CompletableFuture<Boolean>
}
