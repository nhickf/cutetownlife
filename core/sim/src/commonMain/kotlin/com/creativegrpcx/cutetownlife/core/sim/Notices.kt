package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** Who wrote a [Notice] (CTL-858): a thread in the phone's Messages app. Villagers' threads come with M3. */
@Serializable
enum class NoticeFrom {
    /** Storms, festivals, land tax, board orders and supply contracts. */
    VILLAGE_HALL,

    /** Loans and crop insurance. */
    COOPERATIVE,

    /** Nora and the Village Daily (CTL-941): the stories that ran. */
    DAILY,

    /** The player's children who moved out (CTL-971): their moving out and their letters. */
    FAMILY,
}

/**
 * What a [Notice] says (CTL-858). Each kind's [Notice.args], in order, are written by the night and read by core:ui's
 * notice texts; numbers are decimal strings, item ids are catalog ids.
 */
@Serializable
enum class NoticeKind {
    /** A storm announced tonight. Args: [StormStrength] name, the day it lands ([GameDate.day]), crop loss %. */
    STORM_WARNING,

    /** A festival tomorrow (only while economy events aren't Off). Args: the festival's name. */
    FESTIVAL_TOMORROW,

    /** Land tax is charged tomorrow night, the season's last (written on day 27). Args: the amount in pesos. */
    LAND_TAX_DUE,

    /** A signed contract delivered in full tonight. Args: item id, units, pesos, "seller" or "buyer". */
    CONTRACT_DELIVERED,

    /** A signed contract delivered short tonight. Args: item id, units delivered, units missing, penalty, "seller" or "buyer". */
    CONTRACT_SHORT,

    /**
     * A board order came down at its end (not a cancel). Args: "SELL" or "BUY" ([OrderSide] name), item id, the units
     * not traded (a sell order's goods back to the bag; a buy order's units unfilled), the pesos back (a buy order's
     * held money; "0" for a sell order).
     */
    ORDER_ENDED,

    /** Tonight's loan payment was missed (part or all became debt). Args: the payment, the unpaid part, credit after. */
    LOAN_MISSED,

    /** Crop insurance paid tonight for this morning's landfall. Args: the pesos paid. */
    INSURANCE_PAID,

    /**
     * A met villager's birthday is tomorrow (CTL-862): written two nights before, so it arrives on the eve. Args: the
     * villager id ([com.creativegrpcx.cutetownlife.core.model.Villager.id]).
     */
    BIRTHDAY_TOMORROW,

    /**
     * A request the player took left the board unfinished tonight, past its due day (CTL-865). Args: the requester's
     * villager id, the item id; a fix request's (CTL-891) item id is empty and its fix spot id follows.
     */
    REQUEST_EXPIRED,

    /**
     * Tonight's festival contest results (CTL-867), to every human player. Args: the contest's name, the winner's name,
     * the winner's score, the player's place ("0": didn't enter), the player's score, the prize paid to the player.
     */
    CONTEST_RESULTS,

    /**
     * The player's wedding is tomorrow (CTL-902): written two nights before, so it arrives on the eve, as
     * [BIRTHDAY_TOMORROW]. Args: the partner's villager id, the [WeddingPlace] name.
     */
    WEDDING_TOMORROW,

    /** The player's wedding was missed today and moved (CTL-902). Args: the partner's villager id, the new day. */
    WEDDING_MOVED,

    /**
     * The pet went [PetTunables.neglectDays] nights without care and stays with Grandma Pilar now (CTL-907). Args: the
     * pet's name.
     */
    PET_AT_PILAR,

    /**
     * A child needs a bed of their own (CTL-915): the morning they turn CHILD (or an adopted child arrives) with fewer
     * child's beds placed than children past BABY. Args: the child's id, the child's name.
     */
    NEEDS_BED,

    /** The AI Chief started a town project tonight (CTL-932), to every human. Args: the [TownProject] name. */
    PROJECT_STARTED,

    /**
     * The running town project has all it costs (CTL-932): the builders start tomorrow. Args: the [TownProject] name,
     * the day it is finished (the night of [ProjectRun.doneOn], [GameDate.day]).
     */
    PROJECT_FUNDED,

    /** A town project was finished tonight and is open from the morning (CTL-932). Args: the [TownProject] name. */
    PROJECT_FINISHED,

    /**
     * Tonight's election results (CTL-936), to every human. Args: the Chief's holder id (a villager or player id), the
     * Chief's share %, the seat this player won ([Seat] name, or "" for none), this player's share % in the race they
     * ran ("0" when they didn't run), then the councilors' holder ids in seat order.
     */
    ELECTION_RESULTS,

    /**
     * The council voted on the Chief's proposal tonight (CTL-938), to every human. Args: "rate", "project", "fiesta" or
     * "treasurer" (CTL-947), the [Rate] name, the [TownProject] name, the fiesta budget's pesos or the Treasurer's holder
     * id, the new percent ("" but for a rate), yes votes, no votes, abstentions, "passed" or "rejected", the proposer's
     * id (a player or villager id).
     */
    COUNCIL_RESULT,

    /**
     * A reporter's story runs in tomorrow's Village Daily (CTL-941), from [NoticeFrom.DAILY], written the night it was
     * filed. Args: the [LeadKind] name, the lead's subject (a [TownProject] name, a player id or a villager id), the
     * [Page] name ("ONE" or "INSIDE"), the pesos it paid.
     */
    STORY_RUNS,

    /**
     * Enough players asked to recall the Chief (CTL-947): every human may vote until the night of the closing day. Args:
     * the Chief's player id, the closing day ([GameDate.day]).
     */
    RECALL_OPEN,

    /**
     * The recall closed tonight (CTL-947), to every human. Args: "passed" or "kept", the Chief's player id, recall votes,
     * keep votes, the new Chief's holder id ("" when kept).
     */
    RECALL_RESULT,

    /** A plaque was earned tonight (CTL-949), one notice each, to every human. Args: the [Plaque] name. */
    PLAQUE_EARNED,

    /** A rank by net worth reached tonight (CTL-994), to that human. Args: the [Rank] name, the net worth it needs. */
    RANK_UP,

    /** The settlement went up a level tonight (CTL-995), to every human. Args: the [TownLevel] name. */
    TOWN_LEVEL,

    /**
     * A growing pain started or ended tonight (CTL-1024, [painsOvernight]), to every human from
     * [NoticeFrom.VILLAGE_HALL]. Args: the [GrowingPain.key] ("costs", "traffic" or "pollution"), "started" or "ended".
     */
    GROWING_PAIN,

    /**
     * Tonight's photo contest results (CTL-951), to every human, as [CONTEST_RESULTS]. Args: the contest's name, the
     * winner's name, the winner's score, this player's place (0: didn't enter), their score, their prize.
     */
    PHOTO_CONTEST_RESULTS,

    /**
     * The regional fair's results (CTL-998), to every human. Args, a category after another ([FairCategory] order): the
     * category's name, the village's place, the winning [FairVillage]'s name, the winning entrant's player id (empty:
     * an AI village or the villager's entry won).
     */
    FAIR_RESULTS,

    /**
     * A town building closed tonight for want of upkeep (CTL-1030, [upkeepPaid]), to every human from
     * [NoticeFrom.VILLAGE_HALL]. Args: the [TownProject] name, the pesos it owes.
     */
    BUILDING_CLOSED,

    /**
     * A closed town building reopened tonight, its upkeep paid back (CTL-1030, [arrearsPaid]), to every human from
     * [NoticeFrom.VILLAGE_HALL]. Args: the [TownProject] name.
     */
    BUILDING_REOPENED,

    /** The Village Daily picked this player's photo (CTL-951), from [NoticeFrom.DAILY]. Args: the photo id, the pesos. */
    READER_PHOTO_PICKED,

    /** A thief took goods from the house in the night (CTL-956), from [NoticeFrom.VILLAGE_HALL]. Args: the item id, the units. */
    THEFT,

    /** The player caught a cold (CTL-956), from [NoticeFrom.VILLAGE_HALL]. Args: the last sick day ([GameDate.day]). */
    SICK,

    /** A kitchen fire scorched the player's kitchen in the night (CTL-965), from [NoticeFrom.VILLAGE_HALL]. No args. */
    FIRE,

    /**
     * A scandal's hearing was held tonight (CTL-958), to every human, from [NoticeFrom.VILLAGE_HALL]. Args: the official's
     * holder id (a villager or player id), the [TownProject] name, the pesos skimmed, the fine (0 for a fair story: no
     * claw-back).
     */
    HEARING,

    /** A young adult moved out tonight to a life of their own (CTL-971), from [NoticeFrom.FAMILY]. Args: child id, name. */
    MOVED_OUT,

    /**
     * A moved-out child's letter with money, on a season's first morning (CTL-971), from [NoticeFrom.FAMILY]. Args: child
     * id, name, the pesos.
     */
    FAMILY_LETTER,

    /**
     * The helpers stopped tonight (CTL-980, [helpersAtWork]), from [NoticeFrom.VILLAGE_HALL]. Args: the day
     * ([com.creativegrpcx.cutetownlife.core.model.GameDate.day]) when cash couldn't cover their wages, or "7 days" (the
     * [HelperTunables.maxAwayDays]) when the player has been away too long and is on hold.
     */
    HELPERS_STOPPED,

    /**
     * The hired driver stopped tonight (CTL-1012, [driversAtWork]), from [NoticeFrom.VILLAGE_HALL]. Args: the
     * [VehicleKind] name, then the day ([com.creativegrpcx.cutetownlife.core.model.GameDate.day]) when cash couldn't
     * cover the wage, or "7 days" (the [HelperTunables.maxAwayDays]) when the player has been away too long.
     */
    DRIVER_STOPPED,

    /**
     * A vehicle broke down in the night after a ridden day (CTL-1005, [vehicleBreakdowns]), from
     * [NoticeFrom.VILLAGE_HALL]. Args: the [VehicleKind] name, its condition.
     */
    VEHICLE_BROKE,

    /**
     * A Town vehicle ordered from the City arrived in the night (CTL-1010, [vehicleArrived]), from
     * [NoticeFrom.VILLAGE_HALL]. Args: the [VehicleKind] name.
     */
    VEHICLE_ARRIVED,

    /**
     * A typhoon or super typhoon lands tomorrow (CTL-1005): the vehicles not under a carport take damage, from
     * [NoticeFrom.VILLAGE_HALL], to each player who owns a vehicle. Args: the [StormStrength] name, whether the house has a
     * carport ("true" / "false").
     */
    VEHICLE_STORM,

    /**
     * The player's Trades course ran its days unfinished and lapsed (CTL-1017, [coursesLapsed]): enrol again pays again;
     * from [NoticeFrom.VILLAGE_HALL]. No args.
     */
    COURSE_LAPSED,

    /**
     * Another player fixed the player's broken-down vehicle (CTL-1021, [askForMechanic]'s request), from
     * [NoticeFrom.VILLAGE_HALL], dated the day it was done. Args: the [VehicleKind] name, the mechanic's player id, the
     * pesos paid.
     */
    VEHICLE_FIXED,
}

/**
 * One notice in a player's inbox (CTL-858, D-302's Messages): written at night, dated [day] = the morning it arrives
 * ([GameDate.day] of the new day), from [from], of [kind] with its [args] (see [NoticeKind]).
 */
@Serializable
data class Notice(val day: Int, val from: NoticeFrom, val kind: NoticeKind, val args: List<String> = emptyList())

/** The inbox's size: the newest notices are kept, the oldest dropped past it (CTL-858). */
const val MAX_NOTICES_KEPT: Int = 50

/** The notices from [from] (every thread when null) dated after the player's read mark for that thread. */
fun Player.unreadNotices(from: NoticeFrom? = null): List<Notice> =
    inbox.filter { (from == null || it.from == from) && it.day > (noticesReadUpTo[it.from] ?: 0) }
