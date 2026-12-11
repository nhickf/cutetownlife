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
    /** CTL-971: the reputation a player gains the night a young adult moves out to a life of their own. */
    val ownLifeReputation: Int = 2,
    /** CTL-971: what a moved-out child sends each season's first morning, before inflation ([MoneyFlow.FAMILY_GIFT]). */
    val letterPesos: Long = 300,
    /** CTL-973: the share (%) of the parent's XP in each skill a retiring player's young adult inherits, rounded down. */
    val inheritPercent: Int = 25,
    /** CTL-973: what (%) of each friendship's points the next generation keeps, rounded down. */
    val retireFriendshipPercent: Int = 50,
    /** CTL-973: what (%) of the reputation the next generation keeps, rounded down. */
    val retireReputationPercent: Int = 50,
)

/**
 * What a young adult does with their life (CTL-971, D-1304): stay and help at home ([HELPER], a chore each morning
 * doing everything left) or a life of their own in the village ([OWN_LIFE], moving out the night after the choice).
 */
@Serializable
enum class Future { HELPER, OWN_LIFE }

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
    /** CTL-971: the young adult's choice ([Action.ChooseFuture]); null until chosen. */
    val future: Future? = null,
    /** CTL-971: the [GameDate.day] of the first morning after moving out ([Future.OWN_LIFE]); null while at home. */
    val movedOutOn: Int? = null,
) {
    /** True once the child has moved out to a life of their own (CTL-971): never at home again. */
    val movedOut: Boolean get() = movedOutOn != null

    /** True on [today] for a young adult who stays to help at home (CTL-971): a chore that does all that is left. */
    fun isHelper(today: GameDate): Boolean =
        !movedOut && future == Future.HELPER && stage(today) == FamilyStage.YOUNG_ADULT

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
data class Family(
    val children: List<Child> = emptyList(),
    val expecting: Expecting? = null,
    /**
     * CTL-973: the highest "child-N" number given before a child left [children] by retiring into the player, so a
     * later child's id never repeats one (0: nobody retired).
     */
    val lastChildNumber: Int = 0,
) {
    /** The children still living at home (CTL-971): every child but the ones who moved out. */
    val atHome: List<Child> get() = children.filter { !it.movedOut }

    /**
     * The id the next child gets, "child-N": one past the children (CTL-915), and (CTL-973) past a child who retired
     * into the player, whose number left [children] with them.
     */
    fun nextChildId(): String = "child-${maxOf(children.size, lastChildNumber) + 1}"
}

/** The N of "child-N" (CTL-973), 0 when the id has none. */
internal fun Child.number(): Int = id.substringAfterLast('-').toIntOrNull() ?: 0

/**
 * The retired parents of a player's next generation (CTL-973, [Player.elders]): the parent's [name], the villager they
 * were married to ([spouseVillagerId], null when single) and the day ([GameDate]) they retired ([since]).
 */
@Serializable
data class Elders(val name: String, val spouseVillagerId: String? = null, val since: GameDate)

/**
 * Why [player] can't start a family of [kind] today (CTL-915), or null when they can, checked in this order:
 * [Rejection.NotMarried], [Rejection.NotMovedIn], [Rejection.AlreadyExpecting], [Rejection.FamilyFull],
 * [Rejection.NeedBiggerHouse] and, adopting, [Rejection.NotEnoughCash]. CTL-971: only children still at home count.
 */
fun GameState.startFamilyRefusal(player: Player, kind: FamilyKind): Rejection? {
    val spouse = player.spouse ?: return Rejection.NotMarried
    // CTL-971: a child who moved out no longer counts toward the house.
    val children = player.family.atHome.size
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
        id = player.family.nextChildId(),
        name = names[random.nextInt(0, names.size)],
        pronoun = pronoun,
        birthday = GameDate(expecting.arrivesOn),
        adopted = adopted,
        ageAtArrival = if (adopted) 1 else 0,
    )
    val family = player.family.copy(children = player.family.children + child, expecting = null)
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
    // CTL-971: a child who moved out frees their bed.
    val past = player.family.atHome.count { it.stage(tomorrow) != FamilyStage.BABY }
    val beds = player.furniture.placed.count { it.kind == FurnitureKind.CHILD_BED }
    if (beds >= past) return emptyList()
    return player.family.children.filter {
        it.stage(tomorrow) == FamilyStage.CHILD && (it.stage(date) == FamilyStage.BABY || it.birthday == tomorrow)
    }
}

/**
 * Why [player] can't choose [childId]'s future (CTL-971), or null when they can, checked in this order:
 * [Rejection.NoSuchChild], [Rejection.NotYoungAdult] (below YOUNG_ADULT on [today]), [Rejection.AlreadyChosen].
 */
fun chooseFutureRefusal(player: Player, childId: String, today: GameDate): Rejection? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return Rejection.NoSuchChild(childId)
    return when {
        child.stage(today) != FamilyStage.YOUNG_ADULT -> Rejection.NotYoungAdult(childId)
        child.future != null -> Rejection.AlreadyChosen(childId)
        else -> null
    }
}

/**
 * [Action.ChooseFuture] (CTL-971): [childId]'s [future] is set. No clock, stamina or money. A helper takes chores
 * ([Action.SetChore] with the child's id); a child choosing [Future.OWN_LIFE] moves out tonight ([withMovedOut]).
 */
internal fun GameState.chooseFuture(actor: String, childId: String, future: Future): Outcome {
    chooseFutureRefusal(player(actor), childId, date)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) { p ->
            p.copy(
                family = p.family.copy(
                    children = p.family.children.map { if (it.id == childId) it.copy(future = future) else it },
                ),
            )
        },
    )
}

/**
 * The night a young adult who chose [Future.OWN_LIFE] moves out (CTL-971, [NightStep.OVERNIGHT_JOBS]):
 * [Child.movedOutOn] = tomorrow, their chore cleared, the player's reputation +[FamilyTunables.ownLifeReputation], and
 * the village's population +1 each (never above the village ceiling). Returns the state and who moved out, a
 * (player id, child) pair each, for the notices.
 */
internal fun GameState.withMovedOut(): Pair<GameState, List<Pair<String, Child>>> {
    val moving = players.flatMap { p ->
        p.family.children.filter { it.future == Future.OWN_LIFE && !it.movedOut }.map { p.id to it }
    }
    if (moving.isEmpty()) return this to emptyList()
    val tomorrow = date.day + 1
    val moved = copy(
        players = players.map { p ->
            val leaving = moving.count { it.first == p.id }
            if (leaving == 0) {
                p
            } else {
                val children = p.family.children.map {
                    if (it.future == Future.OWN_LIFE && !it.movedOut) {
                        it.copy(movedOutOn = tomorrow, chore = null, choreEveryDay = false)
                    } else {
                        it
                    }
                }
                p.copy(
                    family = p.family.copy(children = children),
                    reputation = p.reputation + leaving * tunables.family.ownLifeReputation,
                )
            }
        },
    )
    val population = minOf(population + moving.size, maxOf(population, populationCeiling))
    return moved.copy(population = population) to moving
}

/**
 * Each moved-out child's letter (CTL-971), on a season's last night ([NightStep.CASH_FLOWS]), so it arrives on the
 * season's first morning: [FamilyTunables.letterPesos] after inflation each ([MoneyFlow.FAMILY_GIFT], a faucet; debt
 * first). Returns [player] and the children who wrote.
 */
internal fun GameState.withLetters(player: Player): Pair<Player, List<Child>> {
    val writers = player.family.children.filter { it.movedOut }
    if (writers.isEmpty()) return player to emptyList()
    val pesos = letterPesos()
    val paid = writers.fold(player) { p, _ -> p.earn(pesos).flow(MoneyFlow.FAMILY_GIFT, pesos) }
    return paid to writers
}

/** CTL-971: what one moved-out child's letter holds: [FamilyTunables.letterPesos] after inflation. */
fun GameState.letterPesos(): Long = inflated(tunables.family.letterPesos)

/**
 * Why [player] can't retire into [childId] (CTL-973), or null when they can, checked in this order:
 * [Rejection.NoSuchChild], [Rejection.MovedOut], [Rejection.NotYoungAdult], [Rejection.InOffice] (the player holds a
 * seat or is the Treasurer: finish the term first), [Rejection.RecallOpen] (a recall vote is running).
 */
fun GameState.retireRefusal(player: Player, childId: String): Rejection? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return Rejection.NoSuchChild(childId)
    return when {
        child.movedOut -> Rejection.MovedOut(childId)

        child.stage(date) != FamilyStage.YOUNG_ADULT -> Rejection.NotYoungAdult(childId)

        player.office != null || offices.seatOf(Holder.Player(player.id)) != null ||
            offices.treasurer == Holder.Player(player.id) -> Rejection.InOffice

        recall != null -> Rejection.RecallOpen

        else -> null
    }
}

/**
 * [Action.Retire] (CTL-973, the doc's Long game "Next generation"): the player retires and plays on as the young adult
 * [childId], under the same player id, so every reference to it (the Hall of Fame, the Fund book, other players' orders
 * and contracts) stays valid. Everything owned is kept as it is. The name becomes the child's and [Player.generation]
 * goes up by one; each skill's XP is the child's plus [FamilyTunables.inheritPercent] of the parent's; friendships keep
 * [FamilyTunables.retireFriendshipPercent] of their points (met kept; heart events, talks, gifts and marriage reset)
 * and the reputation [FamilyTunables.retireReputationPercent]; the reporter job ends (filed stories still pay). The
 * parents retire: partner, engagement, the bands' order and the spouse (with the chore) cleared, [Player.elders] set.
 * The other children stay at home as they are. No clock, stamina or money.
 */
internal fun GameState.retire(actor: String, childId: String): Outcome {
    val player = player(actor)
    retireRefusal(player, childId)?.let { return reject(it) }
    val child = player.family.children.first { it.id == childId }
    val family = tunables.family
    val skills = Skill.entries.associateWith { skill ->
        (child.xp(skill) + player.xp(skill) * family.inheritPercent / 100) * XP_MILLI
    }.filterValues { it > 0 }
    val friendship = (player.friendship - childId).mapValues { (_, f) ->
        Friendship(points = f.points * family.retireFriendshipPercent / 100, met = f.met, seen = f.seen)
    }
    val next = player.copy(
        name = child.name,
        generation = player.generation + 1,
        skillMilliXp = skills,
        friendship = friendship,
        reputation = player.reputation * family.retireReputationPercent / 100,
        reporter = null,
        partner = null,
        engaged = null,
        bandsOrder = null,
        spouse = null,
        elders = Elders(player.name, player.spouse?.villagerId, date),
        family = player.family.copy(
            children = player.family.children.filter { it.id != childId },
            // Every number given so far, so no later child repeats the retired one's or a sibling's.
            lastChildNumber = maxOf(
                player.family.lastChildNumber,
                player.family.children.size,
                player.family.children.maxOf { it.number() },
            ),
        ),
    )
    return Outcome(updatePlayer(actor) { next })
}

private fun childSalt(id: String): Int = id.fold(CHILD_SALT) { h, c -> h * 31 + c.code }

/** Salts for the arrival's own stream (CTL-915). */
private const val CHILD_STREAM = 0x0C41_1D15
private const val CHILD_SALT = 0x0FA3_1115
