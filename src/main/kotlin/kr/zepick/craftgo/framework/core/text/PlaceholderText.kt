package kr.zepick.craftgo.framework.core.text

/**
 * `{name}` placeholders in CraftGO texts (module API 15, CraftGO-Docs D93). Names are lower case letters,
 * digits and `_`, in dot-separated parts: `{player}`, `{mmo.level}`, `{mmo.stat.attack}` (at most 64 characters).
 * A name nobody knows stays as written, so a typo is visible.
 */
object PlaceholderText {
    /** One placeholder: group 1 is the name. */
    val PATTERN = Regex("\\{([a-z0-9_]{1,32}(?:\\.[a-z0-9_]{1,32}){0,7})}")

    /** A registrable name: `<owner>.<key>` with at least two parts. */
    val QUALIFIED = Regex("^[a-z0-9_]{1,32}(?:\\.[a-z0-9_]{1,32}){1,7}$")

    fun isQualified(name: String) = name.length <= 64 && QUALIFIED.matches(name)

    /** Replaces every `{name}` that [lookup] knows (null = leave it). Text without `{` is returned as is. */
    fun apply(text: String, lookup: (String) -> String?): String {
        if ('{' !in text) return text
        return PATTERN.replace(text) { m ->
            val name = m.groupValues[1]
            if (name.length > 64) m.value else lookup(name) ?: m.value
        }
    }

    /** Names used in [text], in order, without duplicates. */
    fun names(text: String): List<String> =
        if ('{' !in text) emptyList() else PATTERN.findAll(text).map { it.groupValues[1] }.distinct().toList()
}
