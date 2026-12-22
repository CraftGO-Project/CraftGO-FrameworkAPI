package kr.zepick.craftgo.framework.core

/**
 * Version of the API that modules compile against. Bump [VERSION] when something is added,
 * and [MIN_SUPPORTED] when something a module may rely on is removed or changes meaning.
 */
object FrameworkApi {
    const val VERSION = 15
    const val MIN_SUPPORTED = 1
}

enum class FrameworkState {
    /** Plugin enabled, first handshake not attempted yet. */
    STARTING,

    /** Trying to reach CoreServer (retrying with backoff). */
    CONNECTING,

    /** Handshake done and Redis connected. Modules run only in this state. */
    READY,

    /**
     * CoreServer refused this server (not authorized, or it cannot speak our protocol).
     * Final: the Framework and every module plugin are disabled.
     */
    REJECTED,

    STOPPED,
}

/**
 * Builds Redis keys and channel names so every module follows one convention:
 * `craftgo:<module>:<server-id>:<part>:...`. Use [shared] for names all servers must agree on.
 */
class Keys(private val serverId: String) {
    fun of(module: String, vararg parts: String): String =
        (listOf("craftgo", module, serverId) + parts).joinToString(":")

    fun shared(module: String, vararg parts: String): String =
        (listOf("craftgo", module, "*shared*") + parts).joinToString(":")
}
