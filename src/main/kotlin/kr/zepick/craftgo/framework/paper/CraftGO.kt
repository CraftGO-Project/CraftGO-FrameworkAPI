package kr.zepick.craftgo.framework.paper

import kr.zepick.craftgo.framework.core.FrameworkState
import kr.zepick.craftgo.framework.core.Keys
import kr.zepick.craftgo.framework.core.data.ModuleData
import kr.zepick.craftgo.framework.core.module.CraftGOModule
import kr.zepick.craftgo.framework.core.redis.RedisService
import kr.zepick.craftgo.framework.paper.scheduler.Scheduler
import kr.zepick.craftgo.framework.paper.tracking.Tracking
import org.bukkit.plugin.Plugin

/**
 * Entry point for modules. Everything a module needs from the Framework starts here:
 *
 * ```
 * class MyPlugin : JavaPlugin(), CraftGOModule {
 *     override val id = "my-module"
 *     override val version = "1.0.0"
 *     override val requiredApi = 3
 *     override fun onEnable() = CraftGO.register(this, this)
 *     override fun onReady() { CraftGO.redis.subscribe(CraftGO.keys.of(id, "events")) { ... } }
 * }
 * ```
 */
@OptIn(FrameworkInternal::class)
object CraftGO {
    @Volatile private var runtime: CraftGORuntime? = null

    /** The Framework puts itself here when it is enabled, and null when it is disabled. */
    @FrameworkInternal
    fun attach(runtime: CraftGORuntime?) {
        this.runtime = runtime
    }

    private fun runtime(): CraftGORuntime =
        runtime ?: throw IllegalStateException(
            "CraftGO-Framework is not enabled. Add 'depend: [CraftGO-Framework]' to your plugin.yml.",
        )

    /** This server's name, as set in the Framework's config.yml. */
    val serverId: String get() = runtime().serverId

    /**
     * This server's group in CoreServer (`servers[].group`, e.g. "lobby", "world"; module API 8).
     * Known once the Framework has handshaken (in onReady); null before that or from an older CoreServer.
     */
    val serverGroup: String? get() = runtime().serverGroup

    val state: FrameworkState get() = runtime().state

    /** False while CoreServer is not answering. Redis may still work. */
    val isCoreReachable: Boolean get() = runtime().isCoreReachable

    val redis: RedisService get() = runtime().redis

    /** Redis key/channel names following the CraftGO convention. */
    val keys: Keys get() = runtime().keys

    /**
     * Registers [module]; its onReady runs on the server (global) thread once the Framework
     * is READY. The module is unregistered automatically when [owner] is disabled.
     * Throws IncompatibleModuleException if the module needs a different Framework API.
     */
    fun register(owner: Plugin, module: CraftGOModule) = runtime().register(owner, module)

    fun unregister(module: CraftGOModule) = runtime().unregister(module)

    /**
     * [module]'s data namespace: PlayerData, GlobalData and Counter stored in MySQL.
     * [module] must be registered. Declare PlayerData in onReady.
     */
    fun data(module: CraftGOModule): ModuleData = runtime().data(module)

    /** Sends chosen entities' positions to CoreServer every tick (for models and HUD drawn by Core). */
    val tracking: Tracking get() = runtime().tracking

    /**
     * RESR's addon API (module API 5, D41): add actions, queries and events that scripts can use.
     * Null while RESR is off on this server (resr.yml `enabled: false`) or not started yet;
     * ask for it in onReady.
     */
    val resr: kr.zepick.craftgo.framework.resr.api.ResrApi? get() = runtime().resr

    /**
     * GUIs defined in `.cggui` files (module API 6, D62): `CraftGO.gui.show(player, "shop")`,
     * `CraftGO.gui.onClick(this, "shop", "buy") { e -> ... }`. Files in your jar's
     * `src/main/resources/gui/` are registered by [register].
     */
    val gui: kr.zepick.craftgo.framework.gui.GuiService get() = runtime().gui

    /**
     * `{name}` placeholders in texts (module API 15, CraftGO-Docs D93): `CraftGO.placeholders.apply(player, "{mmo.level}")`.
     * The values come from P&V Core (CraftGO-PV registers the resolver); register values there, not here.
     */
    val placeholders: kr.zepick.craftgo.framework.paper.text.Placeholders get() = runtime().placeholders

    /** A scheduler whose tasks belong to [owner] and work on both Paper and Folia. */
    fun scheduler(owner: Plugin): Scheduler = Scheduler(owner)
}
