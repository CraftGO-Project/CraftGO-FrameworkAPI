package kr.zepick.craftgo.framework.paper

import kr.zepick.craftgo.framework.core.FrameworkState
import kr.zepick.craftgo.framework.core.Keys
import kr.zepick.craftgo.framework.core.data.ModuleData
import kr.zepick.craftgo.framework.core.module.CraftGOModule
import kr.zepick.craftgo.framework.core.redis.RedisService
import kr.zepick.craftgo.framework.gui.GuiService
import kr.zepick.craftgo.framework.paper.text.Placeholders
import kr.zepick.craftgo.framework.paper.tracking.Tracking
import kr.zepick.craftgo.framework.resr.api.ResrApi
import org.bukkit.plugin.Plugin

/** Marks what only CraftGO-Framework itself may call. Modules must not opt in. */
@RequiresOptIn("Only CraftGO-Framework itself uses this; modules start from CraftGO.", RequiresOptIn.Level.ERROR)
@Retention(AnnotationRetention.BINARY)
annotation class FrameworkInternal

/** What [CraftGO] forwards to: CraftGO-Framework implements it on the server. */
@FrameworkInternal
interface CraftGORuntime {
    val serverId: String
    val serverGroup: String?
    val state: FrameworkState
    val isCoreReachable: Boolean
    val redis: RedisService
    val keys: Keys
    val tracking: Tracking
    val resr: ResrApi?
    val gui: GuiService
    val placeholders: Placeholders

    fun register(owner: Plugin, module: CraftGOModule)
    fun unregister(module: CraftGOModule)
    fun data(module: CraftGOModule): ModuleData
}
