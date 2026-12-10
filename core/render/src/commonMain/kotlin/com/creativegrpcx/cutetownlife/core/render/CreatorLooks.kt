package com.creativegrpcx.cutetownlife.core.render

/*
 * The character creator's look logic (D-106, CTL-607, CTL-610), shared by character creation (feature:setup) and the
 * next generation's look sheet (feature:world, CTL-974): the starting choices from a look, one row an option group,
 * and stepping a style or colour round. No feature depends on another, so it lives here beside [CreatorFamily].
 */

/** One look option group on the creator (D-106): its name, the style and colour picked, and how many there are. */
data class LookRow(
    val family: String,
    val label: String,
    val style: String,
    val styleIndex: Int,
    val styles: Int,
    val colour: String,
    val colourIndex: Int,
    val colours: Int,
)

/** The creator's starting choices: each option group at the style and colour of [look]'s layer in it, else the first. */
fun creatorChoices(creator: List<CreatorFamily>, look: List<String>): List<LookOption> = creator.map { family ->
    family.layers.forEachIndexed { style, colours ->
        val colour = colours.indexOfFirst { it in look }
        if (colour >= 0) return@map LookOption(family.id, style, colour)
    }
    LookOption(family.id, 0, 0)
}

/** One [LookRow] a choice in [choices] whose option group [creator] has, in the choices' order. */
fun creatorRows(creator: List<CreatorFamily>, choices: List<LookOption>): List<LookRow> = choices.mapNotNull { choice ->
    val family = creator.firstOrNull { it.id == choice.family } ?: return@mapNotNull null
    LookRow(
        family = family.id,
        label = CREATOR_LABELS[family.id] ?: family.id.replaceFirstChar { it.uppercase() },
        style = family.styles.getOrNull(choice.style)?.let(::creatorLabel) ?: "",
        styleIndex = choice.style,
        styles = family.styles.size,
        colour = family.colourNames.getOrNull(choice.colour)?.let(::creatorLabel) ?: "Colour ${choice.colour + 1}",
        colourIndex = choice.colour,
        colours = family.colours,
    )
}

/** [choices] with [familyId]'s style moved by [step] (1 next, -1 previous), wrapping round; unchanged without one. */
fun stepCreatorStyle(creator: List<CreatorFamily>, choices: List<LookOption>, familyId: String, step: Int) =
    stepCreator(creator, choices, familyId) { choice, family ->
        choice.copy(style = (choice.style + step).mod(family.styles.size))
    }

/** [choices] with [familyId]'s colour moved by [step], wrapping round; unchanged without one. */
fun stepCreatorColour(creator: List<CreatorFamily>, choices: List<LookOption>, familyId: String, step: Int) =
    stepCreator(creator, choices, familyId) { choice, family ->
        choice.copy(colour = (choice.colour + step).mod(family.colours))
    }

private fun stepCreator(
    creator: List<CreatorFamily>,
    choices: List<LookOption>,
    familyId: String,
    change: (LookOption, CreatorFamily) -> LookOption,
): List<LookOption> {
    val family = creator.firstOrNull { it.id == familyId } ?: return choices
    if (family.styles.isEmpty() || family.colours < 1) return choices
    return choices.map { if (it.family == familyId) change(it, family) else it }
}

/** A pack name as the creator shows it: "french_curl" -> "French curl". */
fun creatorLabel(name: String): String = name.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase() }

private val CREATOR_LABELS = mapOf(
    "skin" to "Skin",
    "eyes" to "Eyes",
    "hair" to "Hair",
    "top" to "Top",
    "bottom" to "Bottom",
    "shoes" to "Shoes",
)
