package com.creativegrpcx.cutetownlife.core.common

/** Why a name typed at character creation (CTL-607) can't be used. */
enum class NameProblem {
    EMPTY,
    TOO_LONG,

    /** Something other than letters and spaces. */
    NOT_LETTERS,

    /** A word on [Names.BLOCKED]. */
    BLOCKED,
}

/**
 * The rules for a character's and a village's name (CTL-607): 1–[MAX_LENGTH] letters and spaces once trimmed, and no
 * word from a small list ([BLOCKED]), matched as whole words, any case.
 */
object Names {
    const val MAX_LENGTH = 16

    /** Words a name may not contain: a small list, kept short on purpose (English and Filipino). */
    val BLOCKED: Set<String> = setOf(
        "ass",
        "bitch",
        "cunt",
        "dick",
        "fuck",
        "nigga",
        "nigger",
        "puta",
        "putangina",
        "shit",
        "slut",
        "tangina",
        "whore",
        "gago",
        "bobo",
        "pakyu",
    )

    /** [name] as it would be kept: trimmed, inner runs of spaces made one. */
    fun clean(name: String): String = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    /** What is wrong with [name], or null when it can be used (as [clean] keeps it). */
    fun problem(name: String): NameProblem? {
        val clean = clean(name)
        return when {
            clean.isEmpty() -> NameProblem.EMPTY
            clean.length > MAX_LENGTH -> NameProblem.TOO_LONG
            !clean.all { it.isLetter() || it == ' ' } -> NameProblem.NOT_LETTERS
            clean.lowercase().split(' ').any { it in BLOCKED } -> NameProblem.BLOCKED
            else -> null
        }
    }
}
