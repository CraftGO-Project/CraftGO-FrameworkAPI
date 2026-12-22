package kr.zepick.craftgo.framework.paper.scheduler

import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.plugin.Plugin
import java.time.Duration
import java.util.concurrent.TimeUnit

/** Cancels a scheduled task. Safe to call more than once. */
fun interface TaskHandle {
    fun cancel()
}

/**
 * One scheduling API for Paper and Folia. On Folia there is no single "main thread", so
 * pick the method by what the task touches:
 *
 * - [global]: things not tied to a place (commands, broadcasts, console)
 * - [at]: blocks and chunks around a location
 * - [on]: one entity or player (follows it across regions and worlds)
 * - [async]: anything that touches no game state (I/O, computation)
 *
 * On Paper the first three all run on the server thread, so code written this way is
 * correct on both. Get one with `CraftGO.scheduler(yourPlugin)`; its tasks are cancelled
 * when your plugin is disabled.
 */
class Scheduler(private val plugin: Plugin) {

    fun global(task: () -> Unit): TaskHandle =
        handle(Bukkit.getGlobalRegionScheduler().run(plugin) { task() })

    fun globalLater(delayTicks: Long, task: () -> Unit): TaskHandle =
        handle(Bukkit.getGlobalRegionScheduler().runDelayed(plugin, { task() }, delayTicks.coerceAtLeast(1)))

    fun globalTimer(delayTicks: Long, periodTicks: Long, task: () -> Unit): TaskHandle =
        handle(
            Bukkit.getGlobalRegionScheduler()
                .runAtFixedRate(plugin, { task() }, delayTicks.coerceAtLeast(1), periodTicks.coerceAtLeast(1)),
        )

    fun at(location: Location, task: () -> Unit): TaskHandle =
        handle(Bukkit.getRegionScheduler().run(plugin, location) { task() })

    fun atLater(location: Location, delayTicks: Long, task: () -> Unit): TaskHandle =
        handle(Bukkit.getRegionScheduler().runDelayed(plugin, location, { task() }, delayTicks.coerceAtLeast(1)))

    /** [retired] runs instead of [task] if the entity is gone by the time the task is due. */
    fun on(entity: Entity, retired: (() -> Unit)? = null, task: () -> Unit): TaskHandle =
        handle(entity.scheduler.run(plugin, { task() }, retired?.let { Runnable(it) }))

    fun onLater(entity: Entity, delayTicks: Long, retired: (() -> Unit)? = null, task: () -> Unit): TaskHandle =
        handle(
            entity.scheduler.runDelayed(plugin, { task() }, retired?.let { Runnable(it) }, delayTicks.coerceAtLeast(1)),
        )

    fun async(task: () -> Unit): TaskHandle =
        handle(Bukkit.getAsyncScheduler().runNow(plugin) { task() })

    fun asyncLater(delay: Duration, task: () -> Unit): TaskHandle =
        handle(Bukkit.getAsyncScheduler().runDelayed(plugin, { task() }, delay.toMillis(), TimeUnit.MILLISECONDS))

    fun asyncTimer(delay: Duration, period: Duration, task: () -> Unit): TaskHandle =
        handle(
            Bukkit.getAsyncScheduler().runAtFixedRate(
                plugin, { task() }, delay.toMillis(), period.toMillis().coerceAtLeast(1), TimeUnit.MILLISECONDS,
            ),
        )

    // The entity scheduler returns null when the entity was already removed.
    private fun handle(task: ScheduledTask?): TaskHandle = TaskHandle { task?.cancel() }
}
