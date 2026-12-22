package kr.zepick.craftgo.framework.gui

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** One item of a GUI (specs/gui-core.md 3.2): same fields as a `.cggui` item. */
typealias GuiItem = kr.zepick.craftgo.framework.core.gui.GuiItem

/** Makes [GuiItem]s from items the module already built. */
object GuiItems {
    /** [stack] shown as is (copied), with a [button] and [data] for click events. */
    @JvmStatic
    @JvmOverloads
    fun of(stack: ItemStack, button: String? = null, data: String? = null): GuiItem = GuiItem(raw = stack.clone(), button = button, data = data)
}

/**
 * GUIs defined in `.cggui` files (module API 6, CraftGO-Docs D62, specs/gui-core.md 5). The
 * definitions come from ContentCore's GUI package (edited in the web panel) and from module jars
 * (`src/main/resources/gui/`, registered by `CraftGO.register`). Code only uses the GUI's id and
 * the buttons' names, so a planner may move slots around without touching code.
 *
 * ```
 * CraftGO.gui.show(player, "shop", mapOf("price" to "100"))
 * CraftGO.gui.onClick(this, "shop", "buy_sword") { e -> e.player.sendMessage("bought") }
 * ```
 *
 * Every type opens: `chest`, `dispenser`, `hopper`, `anvil` (click events carry the typed `text`),
 * `merchant` (`SELECT` and `TAKE` clicks with `tradeIndex`) and `dialog` (answers come to [onSubmit]).
 * A dialog closed with Escape sends nothing; its session ends when the next GUI opens or the player leaves.
 */
interface GuiService {
    fun exists(id: String): Boolean

    fun ids(): Set<String>

    /**
     * Opens GUI [id] for [player]. Safe from any thread: it runs on the player's thread (Folia:
     * their region). [list] fills the `list: true` slots page by page. Throws
     * [GuiNotFoundException] when no definition has that id.
     */
    fun show(player: Player, id: String, vars: Map<String, String> = emptyMap(), list: List<GuiItem>? = null): GuiSession

    /** The CraftGO GUI [player] has open, if any. */
    fun session(player: Player): GuiSession?

    fun close(player: Player)

    /**
     * Click on GUI [id] ([button] null = any slot). [handler] runs on the player's thread after
     * the click was cancelled (items never move unless the slot is `input: true`). Handlers go
     * away when [owner] is disabled.
     */
    fun onClick(owner: Plugin, id: String, button: String? = null, handler: (GuiClickEvent) -> Unit)

    /** A `dialog` GUI's button (API 7). [button] null = every button of that GUI. Runs on the player's thread. */
    fun onSubmit(owner: Plugin, id: String, button: String? = null, handler: (GuiSubmitEvent) -> Unit)

    /** GUI [id] closed, for any reason. Input items are given back to the player after this. */
    fun onClose(owner: Plugin, id: String, handler: (GuiCloseEvent) -> Unit)

    /** A definition was added, changed or removed (runs on a Framework thread, not a game thread). */
    fun onChange(owner: Plugin, handler: (id: String) -> Unit)

    /**
     * Draws `content: <id>` items (ContentCore's Content package items). The pair plugin of
     * ContentCore registers this; without it such items show as a barrier with the id.
     */
    fun contentItems(owner: Plugin, provider: (id: String, player: Player) -> ItemStack?)
}

/** An open GUI. Every method may be called from any thread; changes happen on the player's thread. */
interface GuiSession {
    val id: String
    val player: Player
    /** Changes every time a GUI is opened; RESR actions for an older session are dropped. */
    val sessionId: String
    /** 0-based list page. Setting it redraws. */
    var page: Int

    /** Merges [vars] into the current ones and redraws title, names and lore. */
    fun setVars(vars: Map<String, String>)

    /** Replaces the item of every slot with layout character [char] (null = empty). */
    fun setItem(char: String, item: GuiItem?)

    fun setSlot(slot: Int, item: GuiItem?)

    fun setList(items: List<GuiItem>)

    /** Items in `input: true` slots now, by slot. */
    fun inputItems(): Map<Int, ItemStack>

    fun close()
}

enum class GuiClick { LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT, MIDDLE, NUMBER_KEY, DROP, CONTROL_DROP, DOUBLE_CLICK, SWAP_OFFHAND, SELECT, TAKE }

class GuiClickEvent(
    val session: GuiSession,
    val player: Player,
    val gui: String,
    val button: String?,
    val slot: Int,
    /** The slot's layout character. */
    val char: String?,
    val click: GuiClick,
    /** 0-8 for NUMBER_KEY. */
    val hotbar: Int?,
    val item: ItemStack?,
    /** Position in the whole list (not the page) for list slots. */
    val listIndex: Int?,
    val data: String?,
    /** anvil: the text typed (trimmed, cut at `max_length`). */
    val text: String? = null,
    /** merchant: index in `merchant.trades`. SELECT clicks have slot -1. */
    val tradeIndex: Int? = null,
    /**
     * API 10: [GuiArea.PLAYER] for a click in the player's 36 slots under the window (`player_inventory`).
     * With `use: true` those are GUI slots ([slot] = window size + 0..35); otherwise it is the player's own item.
     */
    val area: GuiArea = GuiArea.GUI,
    /** API 10: for [GuiArea.PLAYER], the player inventory index (0-8 hotbar, 9-35 inventory rows). */
    val playerSlot: Int? = null,
    /** API 11: a toggle button's state after this click (true = on). */
    val toggled: Boolean? = null,
)

/** API 10: where a click landed. */
enum class GuiArea { GUI, PLAYER }

class GuiSubmitEvent(val session: GuiSession, val player: Player, val gui: String, val button: String?, val values: Map<String, Any?>)

enum class GuiCloseReason { PLAYER, REPLACED, PLUGIN, DISCONNECT }

class GuiCloseEvent(
    val session: GuiSession,
    val player: Player,
    val gui: String,
    val reason: GuiCloseReason,
    /** What was in the input slots; given back to the player right after the handlers. Empty a slot with setSlot(slot, null) beforehand to keep it. */
    val inputItems: Map<Int, ItemStack>,
)

class GuiNotFoundException(id: String) : IllegalArgumentException("No GUI named '$id' (see /craftgo gui or the web panel's GUI tab)")
