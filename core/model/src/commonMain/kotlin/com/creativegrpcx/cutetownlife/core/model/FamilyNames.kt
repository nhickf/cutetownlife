package com.creativegrpcx.cutetownlife.core.model

/** The short list a new child's name is rolled from (CTL-915): six names for each [Pronoun]. */
object FamilyNames {
    /** The names a [Pronoun.SHE] child may get. */
    val SHE: List<String> = listOf("Luz", "Mara", "Tala", "Ana", "Isa", "Lia")

    /** The names a [Pronoun.HE] child may get. */
    val HE: List<String> = listOf("Paco", "Nico", "Tomi", "Gabo", "Enzo", "Kiko")

    /** All twelve, the SHE names first. */
    val ALL: List<String> = SHE + HE

    /** The names for [pronoun]. */
    fun forPronoun(pronoun: Pronoun): List<String> = if (pronoun == Pronoun.SHE) SHE else HE
}
