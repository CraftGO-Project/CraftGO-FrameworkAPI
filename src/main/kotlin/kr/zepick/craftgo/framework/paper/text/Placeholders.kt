package kr.zepick.craftgo.framework.paper.text

import kr.zepick.craftgo.framework.core.text.PlaceholderText
import kr.zepick.craftgo.framework.paper.FrameworkInternal
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Answers one placeholder name for a player (null player = a global value). Return null when the name is not
 * yours. Called from any thread, often the player's (GUI titles, chat): answer from memory, quickly.
 */
fun interface PlaceholderResolver {
    fun resolve(player: Player?, name: String): String?
}

/**
 * `{name}` placeholders in CraftGO texts (module API 15, CraftGO-Docs D93). The Framework itself knows only
 * `{player}` and `{server}`; a module that owns linked values (P&V Core's CraftGO-PV) registers a resolver, and
 * from then on every Framework text (GUI titles, names, lore) shows `{mmo.level}` and the like.
 * Modules that want a value should not register resolvers of their own: register the value with P&V (D93).
 */
class Placeholders @FrameworkInternal constructor(private val serverId: () -> String) {
    private class Entry(val owner: Plugin, val resolver: PlaceholderResolver)

    private val resolvers = CopyOnWriteArrayList<Entry>()

    /** Adds [resolver]; it is asked after the ones registered before it, and goes away when [owner] is disabled. */
    fun register(owner: Plugin, resolver: PlaceholderResolver) {
        resolvers += Entry(owner, resolver)
    }

    fun unregister(resolver: PlaceholderResolver) {
        resolvers.removeIf { it.resolver === resolver }
    }

    @FrameworkInternal
    fun unregisterAll(owner: Plugin) {
        resolvers.removeIf { it.owner === owner }
    }

    /** True while some module answers names other than {player} and {server}. */
    val hasResolvers: Boolean get() = resolvers.isNotEmpty()

    /** The value of one name, or null if nobody knows it. */
    fun resolve(player: Player?, name: String): String? {
        when (name) {
            "player" -> if (player != null) return player.name
            "server" -> return serverId()
        }
        for (e in resolvers) {
            if (!e.owner.isEnabled) continue
            val v = try {
                e.resolver.resolve(player, name)
            } catch (t: Throwable) {
                e.owner.logger.warning("placeholder {$name}: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            if (v != null) return v
        }
        return null
    }

    /** Replaces every `{name}` in [text] that is known; unknown names stay as written. */
    fun apply(player: Player?, text: String): String = PlaceholderText.apply(text) { resolve(player, it) }
}
