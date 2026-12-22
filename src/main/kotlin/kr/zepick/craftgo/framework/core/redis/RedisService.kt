package kr.zepick.craftgo.framework.core.redis

import java.util.concurrent.CompletableFuture

/** Returned by anything you can undo. Closing twice is harmless. */
fun interface Subscription : AutoCloseable {
    override fun close()
}

/**
 * The one Redis connection every module shares. Modules never see the Redis client library.
 *
 * Commands return futures and never block the caller. They fail with [IllegalStateException]
 * until the Framework is READY; [subscribe] and [onReconnect] may be called earlier and take
 * effect as soon as Redis is connected.
 */
interface RedisService {
    val isConnected: Boolean

    /** Publishes raw bytes (MessagePack, protobuf...). Completes with the number of receivers. */
    fun publish(channel: String, payload: ByteArray): CompletableFuture<Long>

    fun publish(channel: String, text: String): CompletableFuture<Long> =
        publish(channel, text.toByteArray(Charsets.UTF_8))

    /**
     * Handlers run one at a time on a single Framework thread, in arrival order, never on the
     * server thread. Keep them short: a slow handler delays every other subscription.
     */
    fun subscribe(channel: String, handler: (ByteArray) -> Unit): Subscription

    fun get(key: String): CompletableFuture<ByteArray?>
    fun set(key: String, value: ByteArray): CompletableFuture<Unit>
    fun delete(vararg keys: String): CompletableFuture<Long>

    fun setAdd(key: String, vararg members: String): CompletableFuture<Long>
    fun setRemove(key: String, vararg members: String): CompletableFuture<Long>
    fun setMembers(key: String): CompletableFuture<Set<String>>

    /** Hash commands (API 4). Field values are raw bytes, like [get]/[set]. */
    fun hashSet(key: String, fields: Map<String, ByteArray>): CompletableFuture<Long>
    fun hashGetAll(key: String): CompletableFuture<Map<String, ByteArray>>
    fun hashDelete(key: String, vararg fields: String): CompletableFuture<Long>

    /**
     * Called after the connection was lost and came back (or CoreServer moved us to another
     * Redis). Subscriptions are restored automatically; use this to re-read state that may
     * have changed while disconnected. Runs on the same thread as subscription handlers.
     */
    fun onReconnect(listener: () -> Unit): Subscription
}
