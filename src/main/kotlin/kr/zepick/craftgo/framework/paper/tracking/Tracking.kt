package kr.zepick.craftgo.framework.paper.tracking

import kr.zepick.craftgo.framework.core.module.CraftGOModule
import org.bukkit.entity.Entity
import java.util.UUID

/**
 * Sends chosen entities' positions to CoreServer every tick (specs/phase3-tracking.md, D27),
 * for displays Core draws through Gate (models, overhead HUD).
 */
interface Tracking {
    /**
     * Starts sending [entity]'s position, world and viewers to Core. Any thread. The same module
     * and entity give the same handle. Stops by itself when the entity is removed.
     * Throws IllegalStateException past 2000 entities per server.
     */
    fun track(module: CraftGOModule, entity: Entity): TrackedEntity

    fun tracked(module: CraftGOModule): List<TrackedEntity>
}

interface TrackedEntity : AutoCloseable {
    val entityId: UUID
    val isOpen: Boolean
    override fun close()
}
