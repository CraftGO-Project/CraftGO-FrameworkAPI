package kr.zepick.craftgo.framework.resr.api

import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * RESR addon API (PLAN-v4 section 14, CraftGO-Docs D41, Framework module API 5): lets another
 * plugin (usually a CraftGO module) add its own actions, queries and events to RESR, so scripts
 * reach them the same way as the built-in ones. Get it with `CraftGO.resr` (null while RESR is
 * off on this server, e.g. `enabled: false` in resr.yml or before the Framework is READY).
 *
 * TPS is the addon's responsibility: handlers run on the server's game threads, inside RESR's
 * per-tick action budget, and should take well under a millisecond.
 *
 * Registrations belong to [owner] and disappear when that plugin is disabled. Each owner is
 * advertised to scripts as the capability `addon:<owner name, lowercase>` (Python
 * `s.supports("addon:shop")`).
 */
interface ResrApi {
    /** This server's id (the Framework's server-id). */
    val serverId: String

    /**
     * Adds action [name] (`[A-Z][A-Z0-9_]{0,47}`, not a built-in action). Scripts send it like any
     * action: Python `player.action("SHOP_OPEN", {"shop": "food"})` or `s.send_action(...)`.
     * [handler] runs on the target player's thread (Folia: its region), or on the global tick
     * when the action names no player. Throws IllegalArgumentException for a bad or taken name.
     */
    fun registerAction(owner: Plugin, name: String, handler: (ResrAction) -> Unit)

    /**
     * Adds query [name] (same rules as actions). Python: `s.query("SHOP_PRICE", item="APPLE")`.
     * [handler]'s return value (null, numbers, strings, booleans, lists and maps of them) is the
     * answer; throwing [ResrQueryError] answers `{"ok": false, "error": message}`.
     * It runs where an action would: the player's thread if the query has a `uuid`, else the global tick.
     */
    fun registerQuery(owner: Plugin, name: String, handler: (ResrQuery) -> Any?)

    /**
     * Sends event [name] (`[a-z][a-z0-9_.]{0,47}`) to the scripts that listen for it (Python
     * `@s.on("shop.buy")`). Nothing is sent when no script listens, so calling this is cheap.
     * [data] holds the event's fields (same value types as a query answer); [player] is who it is about.
     * Safe from any thread.
     */
    fun publish(name: String, player: Player?, data: Map<String, Any?> = emptyMap())

    /** True when some script listens for event [name] (to skip building [publish]'s data). */
    fun hasListeners(name: String): Boolean
}

/** An action a script sent. [payload] is its `payload` object as plain Kotlin values. */
class ResrAction(
    val name: String,
    /** The target player, or null when the action named none (or the player is offline). */
    val player: Player?,
    val payload: Map<String, Any?>,
)

/** A query a script sent. [params] are its fields other than `q`, `id`, `client` and `uuid`. */
class ResrQuery(
    val name: String,
    val player: Player?,
    val params: Map<String, Any?>,
)

/** Thrown by a query handler to answer with an error the script sees as `error`. */
class ResrQueryError(message: String) : Exception(message)
