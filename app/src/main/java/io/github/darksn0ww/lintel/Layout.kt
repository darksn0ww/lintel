package io.github.darksn0ww.lintel

import org.json.JSONObject

val WIDGETS = listOf("clock", "weather", "heating", "calendar")
val ROWS = listOf("favourites", "playing", "recent", "cameras", "inputs", "apps")

/** What the home screen shows and in what order. A part left out of a list is hidden. */
data class Layout(val widgets: List<String> = WIDGETS, val rows: List<String> = ROWS) {
    companion object {
        fun from(j: JSONObject?): Layout {
            fun pick(key: String, all: List<String>): List<String> {
                val chosen = j?.optJSONArray(key) ?: return all
                return (0 until chosen.length()).map { chosen.optString(it) }.filter { it in all }.distinct()
            }
            val rows = pick("rows", ROWS)
            // Without favourites or apps there would be no way to open anything.
            val usable = if ("favourites" in rows || "apps" in rows) rows else rows + "apps"
            return Layout(pick("widgets", WIDGETS), usable)
        }
    }
}
