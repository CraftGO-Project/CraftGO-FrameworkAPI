package kr.zepick.craftgo.framework.core.module

import kr.zepick.craftgo.framework.core.FrameworkApi

/**
 * A feature built on the Framework (RESR, RPMS, MotionEngine...). Register it from your
 * plugin's onEnable; do your real startup in [onReady], not in onEnable, because the
 * Framework may still be waiting for CoreServer at that point.
 */
interface CraftGOModule {
    /** Short unique name, e.g. "resr". (Not called `name` so a JavaPlugin can implement this.) */
    val id: String
    val version: String

    /** The [FrameworkApi.VERSION] this module was compiled against. */
    val requiredApi: Int

    /** Called exactly once, when Redis and CoreServer are available. */
    fun onReady()

    /** Called once when the module is unregistered or the server stops, only if [onReady] was started. */
    fun onShutdown() {}
}

class IncompatibleModuleException(message: String) : RuntimeException(message)
