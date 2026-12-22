package kr.zepick.craftgo.framework.core.gui

/**
 * One item of a GUI (specs/gui-core.md 3.2). Modules build these for lists and updates too:
 * `GuiItem(material = "DIAMOND", name = "<aqua>보석", button = "gem", data = "42")`.
 */
data class GuiItem(
    /** Vanilla item name (`DIAMOND_SWORD`; case and `minecraft:` are ignored). */
    val material: String? = null,
    val amount: Int = 1,
    /** MiniMessage, `{var}` replaced. Italic is off unless the text turns it on. */
    val name: String? = null,
    val lore: List<String> = emptyList(),
    val glow: Boolean = false,
    /** False hides the tooltip (border panes). */
    val tooltip: Boolean = true,
    /** `item_model` component, `namespace:path`. */
    val model: String? = null,
    val customModelData: CustomModelData? = null,
    /** For PLAYER_HEAD: `{player}` (the viewer), a player name, or a base64 `textures` value. */
    val head: String? = null,
    /** Code receives clicks by this name (`[a-z0-9_.-]{1,64}`), wherever the slot moves. */
    val button: String? = null,
    /** Built-in behaviour without code (3.3): close, back, refresh, next_page, prev_page, open:<id>, player_command:<cmd>. */
    val action: String? = null,
    /** Players may put items in and take them out (6). */
    val input: Boolean = false,
    /** A list slot: filled from the list the code passes, page by page (3.4). */
    val list: Boolean = false,
    /** Free text a list entry carries back in its click event. */
    val data: String? = null,
    /** A ContentCore item ID (Content package): drawn by whoever provides content items on this server. */
    val content: String? = null,
    /** A ready-made item (an `ItemStack` on the server) used as is; never read from files. */
    val raw: Any? = null,
    /** The button type the editor placed (button, toggle, list, next_page, …); the game goes by the fields below. */
    val kind: String? = null,
    /**
     * What each click does (API 11): `left`, `right`, `shift_left`, `shift_right` ->
     * `event` (gui_click with [button]), `player:<cmd>`, `console:<cmd>` or an action (close, open:<id> …).
     * Empty: the old way — every click sends gui_click when [button] is set and runs [action].
     */
    val clicks: Map<String, String> = emptyMap(),
    /**
     * API 14: several things per click, run in order (`clicks.left: [event, "console:say hi", close]`).
     * [clicks] keeps the first of each for code written before; empty when every click has one step.
     */
    val clickSteps: Map<String, List<String>> = emptyMap(),
    /** A toggle button (API 11): the look while on. Each click that does something flips it; gui_click carries `toggled`. */
    val toggle: ToggleLook? = null,
    val toggleStart: Boolean = false,
    /** A list slot's data source (API 11): which table fills it, sorted by added|name|category, one category or all. `data:<module>/<name>` the Framework fills itself (API 13, [DataFill]); other sources the module that owns them. */
    val fill: GuiFill? = null,
)

/**
 * `fill`: where a list slot's entries come from. `from: data:<module>/<name>` is filled by the Framework itself
 * from that module's shared data ([DataFill]) when code passes no list; other sources are read by the module that owns them.
 */
data class GuiFill(val from: String?, val sort: String = "added", val category: String? = null, val columns: Map<String, String> = emptyMap())

/** The on look of a toggle button: only the fields given replace the off look's. */
data class ToggleLook(
    val material: String? = null,
    val amount: Int? = null,
    val name: String? = null,
    val lore: List<String>? = null,
    val glow: Boolean? = null,
    val model: String? = null,
    val customModelData: CustomModelData? = null,
    val head: String? = null,
    val content: String? = null,
) {
    fun over(off: GuiItem): GuiItem = off.copy(
        material = if (material != null || content != null) material else off.material,
        content = if (material != null || content != null) content else off.content,
        amount = amount ?: off.amount, name = name ?: off.name, lore = lore ?: off.lore, glow = glow ?: off.glow,
        model = model ?: off.model, customModelData = customModelData ?: off.customModelData, head = head ?: off.head,
    )
}

data class CustomModelData(
    val floats: List<Float> = emptyList(),
    val flags: List<Boolean> = emptyList(),
    val strings: List<String> = emptyList(),
    /** RGB as 0xRRGGBB. */
    val colors: List<Int> = emptyList(),
)
