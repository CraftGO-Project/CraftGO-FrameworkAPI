package kr.zepick.craftgo.framework.paper.data

import kr.zepick.craftgo.framework.core.data.PlayerData
import org.bukkit.entity.Player
import java.util.concurrent.CompletableFuture

operator fun <T : Any> PlayerData<T>.get(player: Player): T = get(player.uniqueId)
fun <T : Any> PlayerData<T>.getOrNull(player: Player): T? = getOrNull(player.uniqueId)
fun <T : Any> PlayerData<T>.isLoaded(player: Player): Boolean = isLoaded(player.uniqueId)
fun <T : Any> PlayerData<T>.isWritable(player: Player): Boolean = isWritable(player.uniqueId)
fun <T : Any> PlayerData<T>.update(player: Player, transform: (T) -> T): T = update(player.uniqueId, transform)
fun <T : Any> PlayerData<T>.set(player: Player, value: T) = set(player.uniqueId, value)
fun <T : Any> PlayerData<T>.saveNow(player: Player): CompletableFuture<Unit> = saveNow(player.uniqueId)
