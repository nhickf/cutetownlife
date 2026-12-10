package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.Names
import com.creativegrpcx.cutetownlife.core.model.FamilyNames
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import kotlinx.serialization.Serializable

/**
 * The family's numbers (CTL-915, design doc "Children", D-1304; DECISIONS 2026-12-08): the days to a baby
 * ([babyDays]) and to an adopted child ([adoptDays]), the Village Hall's paperwork ([adoptionFeePesos], before
 * inflation), the most children a house holds ([maxChildren]), a child's first talk of a day ([childTalkPoints]) and a
 * child's bed's price at the Hardware Store ([childBedPesos], read through [furnitureBasePrice]).
 */
@Serializable
data class FamilyTunables(
    val babyDays: Int = 14,
    val adoptDays: Int = 7,
    val adoptionFeePesos: Long = 500,
    val maxChildren: Int = 3,
    val childTalkPoints: Int = 20,
    val childBedPesos: Long = 1_200,
    /** CTL-918: each CHILD or TEEN's school fee, on a season's first night, before inflation ([MoneyFlow.SCHOOL_FEE]). */
    val schoolFeePesos: Long = 300,
    /** CTL-918: a school day's hours, [schoolStartHour]:00 up to [schoolEndHour]:00 ([Child.atSchool]). */
    val schoolStartHour: Int = 8,
    val schoolEndHour: Int = 15,
    /** CTL-918: XP a school day gives each pupil in the day's subject ([schoolSubject]). */
    val schoolXp: Int = 10,
    /** CTL-918: XP an [Action.Teach] gives the child, and the minutes it takes ([teachMinutes], no stamina). */
    val teachXp: Int = 15,
    val teachMinutes: Int = 15,
)

/** How a family grows (CTL-915): a baby is born ([FamilyTunables.babyDays]) or a child is adopted ([FamilyTunables.adoptDays]). */
@Serializable
enum class FamilyKind { BABY, ADOPT }

/** How grown a child is (CTL-915): by age in years, 0, 1, 2, 3 and up. Only shown for now. */
@Serializable
enum class FamilyStage { BABY, CHILD, TEEN, YOUNG_ADULT }

/** A child on the way (CTL-915): [kind], arriving on the morning of the day [arrivesOn] ([GameDate.day]). */
@Serializable
data class Expecting(val kind: FamilyKind, val arrivesOn: Int)

/**
 * A child of the player's house (CTL-915): [id] "child-N" (per player, 1-based), [name], [pronoun], [birthday] (the
 * arrival day: its anniversary is the day of the 112-day year a year before arrival would be), whether [adopted] and
 * [ageAtArrival] in years (0 a baby, 1 adopted).
 */
@Serializable
data class Child(
    val id: String,
    val name: String,
    val pronoun: Pronoun,
    val birthday: GameDate,
    val adopted: Boolean,
    val ageAtArrival: Int,
    /** CTL-918: XP per skill from school and teaching (levels by [levelFor], the players' table). */
    val skills: Map<Skill, Int> = emptyMap(),
    /** CTL-918: the [GameDate.day] the player last taught this child ([Action.Teach], once a day). */
    val taughtOn: Int? = null,
    /** CTL-918: a teen's chore, asked with [Action.SetChore]'s childId; runs each morning after the spouse's. */
    val chore: Chore? = null,
    val choreEveryDay: Boolean = false,
    val choreDoneOn: GameDate? = null,
) {
    /** Whole years old on [today]. */
    fun ageYears(today: GameDate): Int =
        ageAtArrival + ((today.day - birthday.day) / GameDate.DAYS_PER_YEAR).coerceAtLeast(0)

    /** The stage on [today]: age 0 BABY, 1 CHILD, 2 TEEN, 3 and up YOUNG_ADULT. */
    fun stage(today: GameDate): FamilyStage = FamilyStage.entries[ageYears(today).coerceIn(0, 3)]

    /** True when [date] is a later year's anniversary of [birthday] (the gift multiplier's day). */
    fun isBirthday(date: GameDate): Boolean =
        date.day > birthday.day && (date.day - birthday.day) % GameDate.DAYS_PER_YEAR == 0

    /** True while the name can still be changed: before the first anniversary at home (CTL-915). */
    fun renamable(today: GameDate): Boolean = today.day < birthday.day + GameDate.DAYS_PER_YEAR
}

/** CTL-918: the child's XP in [skill]. */
fun Child.xp(skill: Skill): Int = skills[skill] ?: 0

/** CTL-918: the child's level in [skill], 1..10, from the players' XP table. */
fun Child.level(skill: Skill): Int = levelFor(xp(skill).toLong())

/** The player's family (CTL-915): the [children] and the child [expecting], if any. */
@Serializable
data class Family(val children: List<Child> = emptyList(), val expecting: Expecting? = null)

/**
 * Why [player] can't start a family of [kind] today (CTL-915), or null when they can, checked in this order:
 * [Rejection.NotMarried], [Rejection.NotMovedIn], [Rejection.AlreadyExpecting], [Rejection.FamilyFull],
 * [Rejection.NeedBiggerHouse] and, adopting, [Rejection.NotEnoughCash].
 */
fun GameState.startFamilyRefusal(player: Player, kind: FamilyKind): Rejection? {
    val spouse = player.spouse ?: return Rejection.NotMarried
    val children = player.family.children.size
    val fee = inflated(tunables.family.adoptionFeePesos)
    return when {
        !spouse.movedIn -> Rejection.NotMovedIn(spouse.villagerId)
        player.family.expecting != null -> Rejection.AlreadyExpecting
        children >= tunables.family.maxChildren -> Rejection.FamilyFull
        children >= player.houseLevel + 1 -> Rejection.NeedBiggerHouse
        kind == FamilyKind.ADOPT && player.cash < fee -> Rejection.NotEnoughCash(needed = fee, available = player.cash)
        else -> null
    }
}

/**
 * [Action.StartFamily]: sets [Family.expecting] for today + [FamilyTunables.babyDays] or [FamilyTunables.adoptDays];
 * adopting pays the Village Hall's fee now, once ([MoneyFlow.FAMILY]). No clock or stamina.
 */
internal fun GameState.startFamily(actor: String, kind: FamilyKind): Outcome {
    startFamilyRefusal(player(actor), kind)?.let { return reject(it) }
    val days = if (kind == FamilyKind.BABY) tunables.family.babyDays else tunables.family.adoptDays
    val fee = if (kind == FamilyKind.ADOPT) inflated(tunables.family.adoptionFeePesos) else 0L
    return Outcome(
        updatePlayer(actor) {
            val expecting = it.copy(family = it.family.copy(expecting = Expecting(kind, date.day + days)))
            if (fee > 0) expecting.copy(cash = it.cash - fee).flow(MoneyFlow.FAMILY, -fee) else expecting
        },
    )
}

/** [Action.RenameChild]: [childId]'s name becomes [name] ([Names.clean]) until their first birthday at home. No clock. */
internal fun GameState.renameChild(actor: String, childId: String, name: String): Outcome {
    val child = player(actor).family.children.firstOrNull { it.id == childId }
        ?: return reject(Rejection.NoSuchChild(childId))
    Names.problem(name)?.let { return reject(Rejection.InvalidName(it)) }
    if (!child.renamable(date)) return reject(Rejection.TooOldToRename(childId))
    return Outcome(
        updatePlayer(actor) { p ->
            val renamed = p.family.children.map { if (it.id == childId) it.copy(name = Names.clean(name)) else it }
            p.copy(family = p.family.copy(children = renamed))
        },
    )
}

/** What the night's arrival did: the new [childId] and whether the baby's crib went to the box ([cribBoxed]). */
internal data class ChildArrival(val childId: String, val cribBoxed: Boolean)

/**
 * The night's arrival (CTL-915, [NightStep.OVERNIGHT_JOBS]): when [player]'s child arrives tomorrow morning, it joins
 * [Family.children] with a pronoun and name from its own stream (world seed, the arrival day and the player). A baby
 * brings a [FurnitureKind.CRIB] on the first spot that passes [placementRefusal], row by row from the top-left, else
 * into the box.
 */
internal fun GameState.withArrival(player: Player): Pair<Player, ChildArrival?> {
    val expecting = player.family.expecting ?: return player to null
    if (expecting.arrivesOn != date.day + 1) return player to null
    val random = SeededRandom(mix(mix(mix(worldSeed, CHILD_STREAM), expecting.arrivesOn), childSalt(player.id)))
    val pronoun = Pronoun.entries[random.nextInt(0, Pronoun.entries.size)]
    val used = player.family.children.map { it.name }.toSet()
    val names = FamilyNames.forPronoun(pronoun).filter { it !in used }.ifEmpty { FamilyNames.forPronoun(pronoun) }
    val adopted = expecting.kind == FamilyKind.ADOPT
    val child = Child(
        id = "child-${player.family.children.size + 1}",
        name = names[random.nextInt(0, names.size)],
        pronoun = pronoun,
        birthday = GameDate(expecting.arrivesOn),
        adopted = adopted,
        ageAtArrival = if (adopted) 1 else 0,
    )
    val family = Family(player.family.children + child, expecting = null)
    if (adopted) return player.copy(family = family) to ChildArrival(child.id, cribBoxed = false)
    val room = player.furniture.room
    val spot = room.floor.sortedWith(compareBy({ it.y }, { it.x })).map { Placement(FurnitureKind.CRIB, it.x, it.y) }
        .firstOrNull { placementRefusal(room, player.furniture.placed, it) == null }
    val furniture = if (spot != null) {
        player.furniture.copy(placed = player.furniture.placed + spot)
    } else {
        val box = player.furniture.box
        player.furniture.copy(box = box + (FurnitureKind.CRIB to (box[FurnitureKind.CRIB] ?: 0) + 1))
    }
    return player.copy(family = family, furniture = furniture) to ChildArrival(child.id, cribBoxed = spot == null)
}

/**
 * The children who need a bed notice tomorrow morning (CTL-915): a child who is CHILD tomorrow and was a BABY today
 * (or arrives tomorrow, adopted), while the player's placed [FurnitureKind.CHILD_BED]s are fewer than their children
 * past BABY tomorrow. Called after the arrivals of tonight.
 */
internal fun GameState.childrenNeedingBeds(player: Player): List<Child> {
    val tomorrow = date.next()
    val past = player.family.children.count { it.stage(tomorrow) != FamilyStage.BABY }
    val beds = player.furniture.placed.count { it.kind == FurnitureKind.CHILD_BED }
    if (beds >= past) return emptyList()
    return player.family.children.filter {
        it.stage(tomorrow) == FamilyStage.CHILD && (it.stage(date) == FamilyStage.BABY || it.birthday == tomorrow)
    }
}

private fun childSalt(id: String): Int = id.fold(CHILD_SALT) { h, c -> h * 31 + c.code }

/** Salts for the arrival's own stream (CTL-915). */
private const val CHILD_STREAM = 0x0C41_1D15
private const val CHILD_SALT = 0x0FA3_1115
