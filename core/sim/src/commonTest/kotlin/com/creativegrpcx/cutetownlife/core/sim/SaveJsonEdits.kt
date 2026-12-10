package com.creativegrpcx.cutetownlife.core.sim

/**
 * This save JSON with the object under the first `"[key]":` replaced by [replacement], or dropped with its leading
 * comma when [replacement] is null. Braces are matched, so a block holding nested objects (CTL-969's
 * `relationships.crafted`) is replaced whole. For tests that write an older save's shape.
 */
internal fun String.replaceJsonObject(key: String, replacement: String?): String {
    val head = "\"$key\":{"
    val start = indexOf(head)
    require(start >= 0) { "no \"$key\" object" }
    var depth = 0
    var end = start + head.length - 1
    while (true) {
        when (this[end]) {
            '{' -> depth++
            '}' -> if (--depth == 0) break
        }
        end++
    }
    return if (replacement == null) {
        val from = if (start > 0 && this[start - 1] == ',') start - 1 else start
        removeRange(from, end + 1)
    } else {
        replaceRange(start, end + 1, "\"$key\":$replacement")
    }
}
