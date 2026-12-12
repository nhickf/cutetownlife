package com.creativegrpcx.cutetownlife.feature.world

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.data.ChatSent
import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.PhotoRepository
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.CreatorFamily
import com.creativegrpcx.cutetownlife.core.render.Door
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.LookOption
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.creatorChoices
import com.creativegrpcx.cutetownlife.core.render.stepCreatorColour
import com.creativegrpcx.cutetownlife.core.render.stepCreatorStyle
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.CLEAN_UP_PLACE
import com.creativegrpcx.cutetownlife.core.sim.CastTiming
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FamilyKind as Birth
import com.creativegrpcx.cutetownlife.core.sim.FirstSeasonGoals
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.Future
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HAUL_QUARRY
import com.creativegrpcx.cutetownlife.core.sim.HaggleAnswer
import com.creativegrpcx.cutetownlife.core.sim.HearingResult
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.RAF
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.TERMINAL_PLACE
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.XpAction
import com.creativegrpcx.cutetownlife.core.sim.ballotFor
import com.creativegrpcx.cutetownlife.core.sim.carriedGrams
import com.creativegrpcx.cutetownlife.core.sim.carryGrams
import com.creativegrpcx.cutetownlife.core.sim.cartOpen
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.cleanUpJoinsThisSeason
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.sim.collectionProgress
import com.creativegrpcx.cutetownlife.core.sim.collectionSetOf
import com.creativegrpcx.cutetownlife.core.sim.contestCancelled
import com.creativegrpcx.cutetownlife.core.sim.contestEntryOf
import com.creativegrpcx.cutetownlife.core.sim.contestToday
import com.creativegrpcx.cutetownlife.core.sim.dailyGoalsOf
import com.creativegrpcx.cutetownlife.core.sim.fairEntryOf
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.goalProgress
import com.creativegrpcx.cutetownlife.core.sim.houseLevel
import com.creativegrpcx.cutetownlife.core.sim.inFirstSeason
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.isRiding
import com.creativegrpcx.cutetownlife.core.sim.isTradesCertified
import com.creativegrpcx.cutetownlife.core.sim.jeepneyTripAt
import com.creativegrpcx.cutetownlife.core.sim.jewelerRefusal
import com.creativegrpcx.cutetownlife.core.sim.leasePrice
import com.creativegrpcx.cutetownlife.core.sim.licenseRefusal
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.passenger
import com.creativegrpcx.cutetownlife.core.sim.photo
import com.creativegrpcx.cutetownlife.core.sim.photoInUse
import com.creativegrpcx.cutetownlife.core.sim.placementRefusal
import com.creativegrpcx.cutetownlife.core.sim.polluted
import com.creativegrpcx.cutetownlife.core.sim.proLicenseRefusal
import com.creativegrpcx.cutetownlife.core.sim.refreshed
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.sim.skimPesos
import com.creativegrpcx.cutetownlife.core.sim.startsOf
import com.creativegrpcx.cutetownlife.core.sim.tool
import com.creativegrpcx.cutetownlife.core.sim.unreadNotices
import com.creativegrpcx.cutetownlife.core.sim.vehicleOfRepair
import com.creativegrpcx.cutetownlife.core.sim.wetToday
import com.creativegrpcx.cutetownlife.core.sim.worn
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.sim.xpFor
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_FULL
import com.creativegrpcx.cutetownlife.core.ui.ALREADY_CERTIFIED_LINE
import com.creativegrpcx.cutetownlife.core.ui.ALREADY_ENROLLED_LINE
import com.creativegrpcx.cutetownlife.core.ui.ASK_OUT_YES
import com.creativegrpcx.cutetownlife.core.ui.CERTIFIED_TOAST
import com.creativegrpcx.cutetownlife.core.ui.CLASS_TODAY_LINE
import com.creativegrpcx.cutetownlife.core.ui.DELETE_PHOTO_NOTE
import com.creativegrpcx.cutetownlife.core.ui.FEELING_BETTER
import com.creativegrpcx.cutetownlife.core.ui.FRAMED_OVERNIGHT
import com.creativegrpcx.cutetownlife.core.ui.FRANCHISE_BOUGHT
import com.creativegrpcx.cutetownlife.core.ui.HEARING_TONIGHT
import com.creativegrpcx.cutetownlife.core.ui.LEASE_WITHDRAWN
import com.creativegrpcx.cutetownlife.core.ui.LEFT_LINE
import com.creativegrpcx.cutetownlife.core.ui.MECHANIC_ASKED_TOAST
import com.creativegrpcx.cutetownlife.core.ui.NORA_NOT_ENOUGH
import com.creativegrpcx.cutetownlife.core.ui.NORA_ONE_A_DAY
import com.creativegrpcx.cutetownlife.core.ui.NORA_QUIT
import com.creativegrpcx.cutetownlife.core.ui.NORA_TAKEN
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED_LINE
import com.creativegrpcx.cutetownlife.core.ui.NOT_ENROLLED_LINE
import com.creativegrpcx.cutetownlife.core.ui.NO_WORKBENCH_LINE
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_MISSING
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_NOT_SAVED
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSaveResult
import com.creativegrpcx.cutetownlife.core.ui.PhotoSticker
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.REPAIRED_TOAST
import com.creativegrpcx.cutetownlife.core.ui.RIDE_TO_HAUL
import com.creativegrpcx.cutetownlife.core.ui.ROUTE_FRANCHISE_BOUGHT
import com.creativegrpcx.cutetownlife.core.ui.SCORCHED_LINE
import com.creativegrpcx.cutetownlife.core.ui.SENT_TO_DAILY
import com.creativegrpcx.cutetownlife.core.ui.appliedToast
import com.creativegrpcx.cutetownlife.core.ui.askOutNo
import com.creativegrpcx.cutetownlife.core.ui.benchRepairedToast
import com.creativegrpcx.cutetownlife.core.ui.boughtMaterialToast
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedShort
import com.creativegrpcx.cutetownlife.core.ui.builtToast
import com.creativegrpcx.cutetownlife.core.ui.cantSellLine
import com.creativegrpcx.cutetownlife.core.ui.classDoneToast
import com.creativegrpcx.cutetownlife.core.ui.cleanUpToast
import com.creativegrpcx.cutetownlife.core.ui.craftedToast
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.driverGoneToast
import com.creativegrpcx.cutetownlife.core.ui.driverHiredToast
import com.creativegrpcx.cutetownlife.core.ui.enrolledToast
import com.creativegrpcx.cutetownlife.core.ui.fairEnteredToast
import com.creativegrpcx.cutetownlife.core.ui.findDoneToast
import com.creativegrpcx.cutetownlife.core.ui.firstFindCard
import com.creativegrpcx.cutetownlife.core.ui.firstFindToast
import com.creativegrpcx.cutetownlife.core.ui.haulDoneToast
import com.creativegrpcx.cutetownlife.core.ui.haulLoadedToast
import com.creativegrpcx.cutetownlife.core.ui.haulNeedsCargo
import com.creativegrpcx.cutetownlife.core.ui.helperChosenToast
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.leaseEndedToast
import com.creativegrpcx.cutetownlife.core.ui.leaseOfferedToast
import com.creativegrpcx.cutetownlife.core.ui.leasedFromToast
import com.creativegrpcx.cutetownlife.core.ui.leasedToast
import com.creativegrpcx.cutetownlife.core.ui.leftToast
import com.creativegrpcx.cutetownlife.core.ui.licenseResultLine
import com.creativegrpcx.cutetownlife.core.ui.mechanicDoneToast
import com.creativegrpcx.cutetownlife.core.ui.noClassLine
import com.creativegrpcx.cutetownlife.core.ui.noraFiledLine
import com.creativegrpcx.cutetownlife.core.ui.orderedToast
import com.creativegrpcx.cutetownlife.core.ui.ownLifeChosenToast
import com.creativegrpcx.cutetownlife.core.ui.passedToast
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.photoRefusalLine
import com.creativegrpcx.cutetownlife.core.ui.photoSaveLine
import com.creativegrpcx.cutetownlife.core.ui.playerRepairDoneToast
import com.creativegrpcx.cutetownlife.core.ui.proLicenseResultLine
import com.creativegrpcx.cutetownlife.core.ui.recallAskedToast
import com.creativegrpcx.cutetownlife.core.ui.recallVotedLine
import com.creativegrpcx.cutetownlife.core.ui.repairDoneToast
import com.creativegrpcx.cutetownlife.core.ui.rideDoneToast
import com.creativegrpcx.cutetownlife.core.ui.ridingChip
import com.creativegrpcx.cutetownlife.core.ui.scandalEvidenceToast
import com.creativegrpcx.cutetownlife.core.ui.skimToast
import com.creativegrpcx.cutetownlife.core.ui.soldFurnitureToast
import com.creativegrpcx.cutetownlife.core.ui.stickerLimitLine
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.youVotedLine
import kotlin.math.abs
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The world of save [slot]: the village, your house and the HUD (CTL-506). */
@Serializable
data class WorldKey(val slot: Int) : NavKey

/** Reads a file from the app's resources ("files/maps/village-v1.tmj"); composeApp provides it. */
fun interface WorldResources {
    suspend fun read(path: String): ByteArray
}

/** Where the player appears: at [at] (map px, the feet) on [mapId]. [serial] makes each arrival new. */
data class Arrival(val mapId: String, val at: PixelPoint, val serial: Int)

/** The HUD clock's weather icon (D-103): the moon replaces the sun from 18:00; Storm on a storm day (D-206). */
enum class WeatherIcon(val label: String) {
    Clear("Clear"),
    Rain("Rain"),
    ClearNight("Clear night"),
    Storm("Storm"),
}

/**
 * The HUD's numbers: [time] turns to the warning colour [afterMidnight]. [wet] is a day the ground is wet (rain, or
 * a storm's rain: the wet terrain sheet).
 */
data class HudUi(
    val time: String,
    val afterMidnight: Boolean,
    val date: String,
    val weather: WeatherIcon,
    val cash: String,
    val stamina: Int,
    val maxStamina: Int,
    val wet: Boolean = weather == WeatherIcon.Rain,
    /** "16:40" while Refreshed (CTL-890, D-904): the chip under the stamina bar; null otherwise. */
    val refreshedUntil: String? = null,
    /** "06:00 Rainy 12" while sick (CTL-960): the chip under the stamina bar; null otherwise. */
    val sickUntil: String? = null,
    /** True while the kitchen is scorched (CTL-966): the Scorched chip under the stamina bar. */
    val scorched: Boolean = false,
    /** True while riding (CTL-1001): the riding chip. */
    val riding: Boolean = false,
    /** The riding chip's words (CTL-1006): "On the motorcycle"; null on foot. */
    val ridingChip: String? = null,
    /** The terminal line chip (CTL-1009): "Line · 2nd" while in line; null out of it. */
    val lineChip: String? = null,
    /** The cargo chip (CTL-1016): "Cargo 120 / 150 kg" while a haul is loaded; null otherwise. */
    val cargoChip: String? = null,
    /**
     * The walker's speed factor while riding a bicycle that isn't worn (CTL-1001): footCrossMinutes / bicycleCrossMinutes
     * (20 / 12), 1 otherwise. A flag in the state, never per frame.
     */
    val speedFactor: Float = 1f,
)

/**
 * The world screen. [map] is where the player is ([arrival] says where they appear, a new one after each door and
 * each night); [tile] is the tile the player's feet are on, as last reported, and [facing] the way they last
 * stepped. [inReach] is what the context button offers there; [plots] are the player's plots on this map (crops are
 * walk-through, CTL-989). [seedPicker] is the plot sheet while it is open; [feedback] is the last action's floats and
 * effect, until the screen has shown it. [clerk] is the shopkeeper behind an open counter on this map; [talk] is
 * their talk box (CTL-863: any villager's, with the [gift] picker over it), then [market] or [store] the counter's sheet (CTL-603). [stall] is your stall's sheet and [haggle]
 * the haggler waiting there for an answer (CTL-604). After a night: the pass-out screen ([wake]), the night summary
 * ([night]), then the [morning] card; [lateSleep] asks before going to bed after midnight (CTL-605). Eating (CTL-606):
 * Mel's menu ([eatery]), the bag's food ([bag]), and [mealConfirm] before a meal past the day's full ones. The
 * cooperative's animals and feed counter ([coop]: bait, CTL-707). CTL-607:
 * the player's [look] (layer ids; empty: the atlas's default), Grandma Pilar's [tip] (none over a night card), the
 * [skipConfirm] before skipping them all, the [goals] chip and its panel while [goalsOpen]. Fishing (CTL-705): the
 * cast under way ([casting]: the screen plays its bar), the [catchCard] after a bite, and the crab [traps] sheet while
 * [trapsOpen]. The quarry (CTL-804): its HUD chips ([quarry]) and the trip, pass and cart sheets ([travel], [pass],
 * [cart]; [quarrySheet] says which is open). The cave (CTL-805, D-1103): the floor in view ([cave]), the cave mouth's
 * sheet ([caveMouth]), the cave-in prompt that holds everything else ([caveIn]) and the card after being hurt
 * ([injury]). Using what you mine (CTL-806, D-1104): Ramon's [smelt] sheet, Joel's [junkshop] and the Village [fund]
 * ([orePlace] says which is open, [fundTab] the fund's tab). Animals (CTL-808, D-203): the cooperative's counter has
 * three tabs ([coop]), and a butcher's coop or pen sheet ([animals], open for [animalsPlace]). Per-frame values (the
 * exact position, the camera, the timing bar's marker) stay in Compose state. Side jobs (CTL-810, D-204): the jobs
 * [jobs] board while [jobsOpen], and the [shift] card of the shift just worked (its working animation is Compose state).
 * The marketplace board (CTL-823, D-302): its [board] sheet while [boardView] is set (tab, filter, steppers), and
 * [takeDown] asking before an own order comes down. The AI neighbours (CTL-877): [neighbours] are the ones drawn on
 * this map at the game's clock (their target spots; the screen tweens them), and [neighbourTalk] the talk box of the
 * one spoken to (no hearts, no gift: they are players).
 * The skills panel (CTL-811, D-204): the bag's Skills tab ([bag]'s tab) shows [skills], with a skill's detail open.
 * The festival day (CTL-868, D-901, D-902): the contest table's [contest] sheet while [contestView] is set (the mini-game
 * is [ContestSheet.play]; its marker and beats are Compose state), and the [contestResults] card after the night.
 * Storms (CTL-813, D-206): the [landfall] card on the morning a storm lands (after the summary, before the morning
 * card), and the weather [fx] over the world (outdoors only; its animation is Compose state).
 * The phone (CTL-819, D-202): [phone] while its sheet is open (the home, or the Village Daily over it), and
 * [phoneGlow] while today's paper is unread (the HUD's phone button glows; the badge on the home's tile).
 * The pause menu (CTL-814, D-802): [pause] while it (or its Controls list) is open; walking waits. [left] once the
 * game is saved and closed, with [exit] when the player asked to quit to the desktop.
 */
data class WorldUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val hud: HudUi? = null,
    val map: TiledMap? = null,
    val arrival: Arrival? = null,
    val tile: Tile? = null,
    val facing: Facing = Facing.Down,
    val inReach: InReach? = null,
    val plots: List<PlotUi> = emptyList(),
    val hotbar: List<HotbarSlot> = EMPTY_HOTBAR,
    val held: Int = 0,
    val seedPicker: SeedPicker? = null,
    val feedback: Feedback? = null,
    val night: NightSheet? = null,
    val morning: MorningCard? = null,
    val landfall: LandfallCard? = null,

    /** The festival contest's results after the night (CTL-868): between the summary and the landfall card. */
    val contestResults: ContestResultsCard? = null,
    val fx: WeatherFx? = null,

    /** The little life drawn over the world (CTL-879; outdoors by day or night, no engine state). */
    val ambient: AmbientLife? = null,
    val wake: WakeUi? = null,
    val lateSleep: LateSleepUi? = null,
    val clerks: List<ClerkUi> = emptyList(),
    val talk: TalkUi? = null,
    val neighbours: List<NeighbourUi> = emptyList(),
    val neighbourTalk: NeighbourTalkUi? = null,
    val gift: GiftPicker? = null,

    /** A heart scene playing (CTL-896, D-1302): the HUD and hotbar hide; everything else waits. */
    val heartScene: HeartSceneUi? = null,
    val market: MarketSheet? = null,
    val store: StoreSheet? = null,
    val stall: StallSheet? = null,
    val haggle: HaggleUi? = null,
    val eatery: EaterySheet? = null,
    val coop: CoopSheet? = null,
    val bank: BankSheet? = null,
    val phone: PhoneSheet? = null,
    val phoneGlow: Boolean = false,
    val bag: BagSheet? = null,
    val skills: SkillsPanel? = null,

    /** The bag's Vehicle tab (CTL-1001); null on the other tabs. */
    val vehicle: VehiclePanel? = null,
    val mealConfirm: MealConfirmUi? = null,
    val look: List<String> = emptyList(),
    val tip: TipUi? = null,
    val skipConfirm: Boolean = false,
    val goals: GoalsUi? = null,
    val today: TodayUi? = null,
    val goalsOpen: Boolean = false,
    val casting: CastingUi? = null,
    val catchCard: CatchCard? = null,
    val traps: TrapsSheet? = null,
    val trapsOpen: Boolean = false,
    val quarry: QuarryChips? = null,
    val rocks: List<MapSprite> = emptyList(),
    val travel: TravelSheet? = null,
    val pass: PassSheet? = null,
    val cart: CartSheet? = null,
    val quarrySheet: QuarrySheet? = null,
    val cave: CaveUi? = null,
    val caveMouth: CaveMouthSheet? = null,
    val caveIn: CaveInUi? = null,
    val injury: InjuryCard? = null,
    val smelt: SmeltSheet? = null,
    val junkshop: JunkshopSheet? = null,
    val fund: FundSheet? = null,
    val orePlace: OrePlace? = null,
    /** The Donate tab's chosen amount (CTL-933); null: the default, capped by cash and what the project needs. */
    val donateAmount: Long? = null,
    /** The chief desk's project sheet (CTL-933): [projectsOpen] while it is open, [projects] what it shows. */
    val projectsOpen: Boolean = false,
    val projects: ProjectSheetUi? = null,
    /** The **Projects** button beside Permits while the chief desk is in reach (CTL-933). */
    val projectsButton: Boolean = false,
    /**
     * The Fund board at the chief desk (CTL-935): [fundBoardView] the tab and line chosen while it is open, [fundBoard]
     * what it shows; [fundBoardButton] the **Fund board** button while the desk is in reach.
     */
    val fundBoardView: FundBoardView? = null,
    val fundBoard: FundBoardUi? = null,
    val fundBoardButton: Boolean = false,
    /**
     * The town board at the chief desk (CTL-996, D-1504): [townBoardOpen] while it is open, [townBoard] what it shows;
     * [townBoardButton] the **Town board** button, exactly when [fundBoardButton] shows; [chiefDeskLabel] the desk
     * button's name ("Chief's desk", "Mayor's desk" from Town).
     */
    val townBoardOpen: Boolean = false,
    /** The town board's tab and open plaque (CTL-997); reset when it closes. */
    val townBoardView: TownBoardView = TownBoardView(),
    val townBoard: TownBoardUi? = null,
    val townBoardButton: Boolean = false,
    val chiefDeskLabel: String = CHIEF_DESK_BUTTON,
    /**
     * The Offices sheet at the chief desk (CTL-937, D-1401): [officesView] the page and picks chosen while it is open,
     * [offices] what it shows; [officesButton] the **Offices** button while the desk is in reach.
     */
    val officesView: OfficesView? = null,
    val offices: OfficesUi? = null,
    val officesButton: Boolean = false,
    /**
     * The Chief's desk (CTL-939, D-1402): [chiefDeskView] the page and draft while it is open, [chiefDesk] what it shows;
     * [chiefDeskButton] the **Chief's desk** button while the desk is in reach and the player is the Chief.
     */
    val chiefDeskView: ChiefDeskView? = null,
    val chiefDesk: ChiefDeskUi? = null,
    val chiefDeskButton: Boolean = false,
    /**
     * The driver's license test (CTL-1007, D-1502): [licenseButton] the **License test** button at the chief desk while
     * unlicensed, [licenseView] the card's stage (VM memory, not saved), [licenseTest] what it shows.
     */
    val licenseButton: Boolean = false,
    /** CTL-1015: the button is **Professional test** (licensed, from Town) and opens the professional test. */
    val licenseProfessional: Boolean = false,
    val licenseView: LicenseView? = null,
    val licenseTest: LicenseTestUi? = null,
    /**
     * The Trades course and the workbench (CTL-1019): [tradesButton] **Trades course** at the chief desk until certified,
     * [tradesOpen] its card (VM memory) and [tradesCourse] what it shows; [workbenchOpen] the workbench sheet (VM memory)
     * and [workbench] what it shows; [materialAmounts] the Hardware Store's stepper for each material (missing: 1).
     */
    val tradesButton: Boolean = false,
    val tradesOpen: Boolean = false,
    val tradesCourse: TradesCourseUi? = null,
    val workbenchOpen: Boolean = false,
    val workbench: WorkbenchUi? = null,
    val materialAmounts: Map<String, Int> = emptyMap(),
    /**
     * The vehicles that broke down last night (CTL-1007; VM memory, not saved) and [breakdown], the card for the first
     * still broken once the cards are away.
     */
    val brokeDownKinds: List<VehicleKind> = emptyList(),
    val breakdown: BreakdownCardUi? = null,
    /**
     * The tricycle franchise and the terminal (CTL-1009, D-1503): [franchiseButton] **Tricycle franchise** at the chief
     * desk until held, [franchiseOpen] its card (VM memory) and [franchiseCard] what it shows; [driving] the passenger
     * the player chose to take (VM memory) and [passengerCard] the card for the first passenger offered to them.
     */
    val franchiseButton: Boolean = false,
    val franchiseOpen: Boolean = false,
    val franchiseCard: FranchiseCardUi? = null,
    val driving: String? = null,
    val passengerCard: PassengerCardUi? = null,
    /**
     * The jeepney (CTL-1015, D-1503): [routeFranchiseButton] **Route franchise** at the chief desk (from Town, with a
     * jeepney, until held), [routeFranchiseOpen] its card (VM memory) and [routeFranchiseCard] what it shows;
     * [jeepneyTripHour] the trip the player set off on (VM memory) and [jeepneyTrip] its card.
     */
    val routeFranchiseButton: Boolean = false,
    val routeFranchiseOpen: Boolean = false,
    val routeFranchiseCard: FranchiseCardUi? = null,
    val jeepneyTripHour: Int? = null,
    val jeepneyTrip: JeepneyTripCardUi? = null,
    /** The council's result (CTL-939), toasted once the night's and the morning's cards are away. */
    val councilToast: ToastMessage? = null,

    /** "Hearing tonight at the Hall." (CTL-961): toasted after [councilToast], when the cards are away. */
    val hearingToast: ToastMessage? = null,

    /** "The health center is closed until the Fund pays ₱500. ..." (CTL-1031): a warning after [hearingToast]. */
    val closureToast: ToastMessage? = null,

    /**
     * The hearing of a scandal whose official is you (CTL-961): pending until the night summary, the results and the
     * set cards are away, then it becomes the hearing scene ([heartScene]) before the landfall and morning cards.
     */
    val hearing: HearingResult? = null,

    /** The election's results after the night (CTL-937): between the contest results and the landfall card. */
    val electionResults: ElectionResultsCard? = null,

    /**
     * The collection sets completed on the day that just ended (CTL-946, D-1201), the first one shown as a card after the
     * election results and before the landfall and morning cards.
     */
    val setComplete: List<SetCompleteUi> = emptyList(),

    /**
     * The town level reached on the night that just ended (CTL-996): "We're a Town!", after the set-complete card and
     * before the landfall and morning cards. [TownLevelUpUi.showing] is the "what opened" part.
     */
    val townLevelUp: TownLevelUpUi? = null,

    /** The first-find card (CTL-946): shown for 3 seconds on the first entry of a set, never over a night card. */
    val firstFind: FirstFindUi? = null,

    /** A find was made since the Collection app was last opened this session (CTL-946): its tile says NEW. Not saved. */
    val bookFresh: Boolean = false,
    /** The kitchen counter's sheet (CTL-887): [cookBatches] is each recipe's stepper (missing: 1); null while closed. */
    val cookBatches: Map<String, Int>? = null,
    val cook: CookSheet? = null,
    /** The chest's sheet (CTL-888): [storageView] is the choice in it, [storage] what it shows; null while closed. */
    val storageView: StorageView? = null,
    val storage: StorageSheet? = null,
    /** The festival food cart's sheet (CTL-890, D-904): [foodCartView] is the choice in it, [foodCart] what it shows. */
    val foodCartView: FoodCartView? = null,
    val foodCart: FoodCartSheet? = null,
    /**
     * The festival stalls (CTL-927, D-904): [rentStall] asks before renting a free slot, [festivalStallView] is the
     * choice in your festival stall's sheet and [festivalStall] what it shows; [festivalVendors] stand at the slots
     * nobody rented.
     */
    val rentStall: RentStallUi? = null,
    val festivalStallView: FestivalStallView? = null,
    val festivalStall: FestivalStallSheet? = null,
    val festivalVendors: List<FestivalVendorUi> = emptyList(),

    /**
     * The traveling jeweler (CTL-929, D-904): [jewelerView] is the choice in the sheet, [jeweler] what it shows;
     * [jewelerAt] is where the jeweler stands behind the stand while the stand is on the map.
     */
    val jewelerView: JewelerView? = null,
    val jeweler: JewelerSheet? = null,
    /** The Hall of Fame (CTL-949): [hallOfFameView] the tab and plaque chosen while it is open, [hallOfFame] what it shows. */
    val hallOfFameView: HallOfFameView? = null,
    val hallOfFame: HallOfFameUi? = null,
    val jewelerAt: PixelPoint? = null,
    val fundTab: FundTab = FundTab.Sell,

    /** Ramon's forge tab (CTL-900): Smelt or Jewelry. */
    val forgeTab: ForgeTab = ForgeTab.Smelt,

    /** The partner's date sheet over the talk box (CTL-900, D-1302); null while closed. */
    val dateSheet: DateSheetUi? = null,

    /** The wedding sheet over the fiance(e)'s talk box (CTL-904, D-1303): place, day and bands; null while closed. */
    val weddingSheet: WeddingSheetUi? = null,

    /** The ask-out card over the gift picker (CTL-900, D-1302): jewelry for a candidate at 8 hearts asks first. */
    val askOut: AskOutUi? = null,

    /** The propose card over the gift picker (CTL-904, D-1303): a ring for the partner at 10 hearts asks first. */
    val propose: ProposeUi? = null,

    /** The break-up card over the People profile (CTL-904); null while closed. */
    val breakUp: BreakUpUi? = null,

    /** The Leave question over the Offices sheet (CTL-968); null while closed. */
    val leavePost: LeavePostUi? = null,

    /** The chore sheet over the spouse's talk box (CTL-906): which chore, how often; null while closed. */
    val choreSheet: ChoreSheetUi? = null,

    /** CTL-919: the teach sheet over a child's talk box; null while closed. */
    val teachSheet: TeachSheetUi? = null,

    /** CTL-943: the story builder over Nora's talk box (a reporter's **Story**); null while closed. */
    val storyBuilder: StoryBuilderUi? = null,

    /** The separation card over the spouse's People profile (CTL-906); null while closed. */
    val separate: SeparateUi? = null,

    /** Your pet at home (CTL-908, D-1304): on its tile in your house, drawn as an actor; null elsewhere. */
    val homePet: HomePetUi? = null,

    /** The pet's care sheet (CTL-908): [petCareView] is the choice in it, [petCare] what it shows; null while closed. */
    val petCareView: PetCareView? = null,
    val petCare: PetCareUi? = null,

    /** The love emote over the pet after care (CTL-908), once per serial; the screen plays it. */
    val petEmote: PetEmoteUi? = null,

    /** The stray's card (CTL-908): [strayView] is what it remembers (not saved), [stray] what it shows; null while none. */
    val strayView: StrayView = StrayView(),
    val stray: StrayUi? = null,

    /** Your children at home (CTL-917, D-1304): standing figures and the baby's crib tiles; empty elsewhere. */
    val homeChildren: List<HomeChildUi> = emptyList(),

    /** The **Family** button above the context button: your own bed with your spouse moved in (CTL-917). */
    val familyButton: Boolean = false,

    /** True while the start-family card is open (CTL-917); [startFamily] is what it shows (null: closed). */
    val startFamilyOpen: Boolean = false,

    /** The Sick chip was tapped (CTL-960): [sickCard] shows while the player is still sick. */
    val sickOpen: Boolean = false,

    /** The cold's card with the healer's cure (CTL-960); null while closed or healthy. */
    val sickCard: SickCardUi? = null,

    /** The Scorched chip was tapped (CTL-966): [scorchedCard] shows while the kitchen is still scorched. */
    val scorchedOpen: Boolean = false,

    /** The scorched kitchen's card (CTL-966); null while closed or not scorched. */
    val scorchedCard: ScorchedCardUi? = null,
    val startFamily: StartFamilyUi? = null,

    /** The arrival card (CTL-917): [arrivalView] is what it remembers (not saved), [childArrival] what it shows. */
    val arrivalView: ArrivalView = ArrivalView(),
    val childArrival: ArrivalUi? = null,

    /** The young adult's choice (CTL-972): [futureView] is what it remembers (not saved), [futureChoice] what it shows. */
    val futureView: FutureView = FutureView(),
    val futureChoice: FutureChoiceUi? = null,

    /**
     * The next generation (CTL-974): [retireView] is what the flow remembers (not saved); [retire] the retire card,
     * [lookSheet] the new generation's look sheet and [newGeneration] the card after it. Each holds walking.
     */
    val retireView: RetireView = RetireView(),
    val retire: RetireCardUi? = null,
    val lookSheet: LookSheetUi? = null,
    val newGeneration: NewGenerationUi? = null,
    val animals: AnimalsSheet? = null,
    val animalsPlace: AnimalPlace? = null,
    val jobs: JobsBoard? = null,
    val jobsOpen: Boolean = false,
    /** The jobs board's tab (CTL-866): Jobs, Requests or Mine. */
    val jobsTab: JobsTab = JobsTab.Jobs,
    /** CTL-1016: the jobs board's request chip, and on Deliveries Fits my vehicle (null: while riding). */
    val requestFilter: RequestFilter = RequestFilter.All,
    val deliveriesFit: Boolean? = null,
    /** The villagers who carry the request mark over their head (CTL-866, D-903), by id. */
    val requestMarks: Set<String> = emptySet(),
    /** The fix spots with a fix request on the board (CTL-892): where the broken-thing decals stand. */
    val fixSpots: Set<String> = emptySet(),
    val shift: ShiftCard? = null,
    val board: BoardSheet? = null,
    val boardView: BoardView? = null,
    /** The contest table's sheet (CTL-868, D-901, D-902): [contestView] is its own state, [contest] what it shows. */
    val contest: ContestSheet? = null,
    val contestView: ContestView? = null,
    val takeDown: TakeDownUi? = null,
    /** Photo mode (CTL-953, D-1203): the camera over the world; the camera's pan and zoom are Compose state. */
    val photo: PhotoModeUi? = null,
    /** The newest photo for the phone's Camera tile (CTL-954), read when the phone opens. */
    val cameraPhoto: PhotoBytes? = null,
    /**
     * Photo PNGs shown outside the album (CTL-955: the hall photo, the Daily's reader photo, framed photos at home), by
     * photo id, read through [loadPhotoFiles]; a null value is a missing file.
     */
    val photoFiles: AlbumFiles = AlbumFiles(),
    /** The framed photos hanging on your own house's back wall (CTL-955); empty elsewhere. */
    val homeFrames: List<HomeFrameUi> = emptyList(),
    /** The photo contest's results card (CTL-955): after the main contest's, before the election's. */
    val photoContestResults: PhotoContestResultsCard? = null,
    /** The regional fair's results card (CTL-999): after the contests' results, before the election's. */
    val fairResults: FairResultsCardUi? = null,
    /**
     * The Village Hall's winning photo (CTL-955): the **Look** button at the records shelf while one hangs
     * ([hallPhotoButton]), [hallPhotoOpen] once looked at, [hallPhotoCard] what it shows.
     */
    val hallPhotoButton: Boolean = false,
    val hallPhotoOpen: Boolean = false,
    val hallPhotoCard: HallPhotoUi? = null,
    val toast: ToastMessage? = null,
    val pause: PauseMenu? = null,
    /** Decorate mode (CTL-856, D-805): the room, the box and the piece in hand; the HUD and the player hide. */
    val decorate: DecorateUi? = null,
    /** The Decorate button under the wallet (D-805): inside your own house, no talk box or sheet open. */
    val canDecorate: Boolean = false,
    val left: Boolean = false,
    val exit: Boolean = false,
    val openSettings: Boolean = false,
    /**
     * The shared day on a server (CTL-989, D-1003): [otherPlayers] the other humans who are up on this map; [sleeping]
     * Sleeping… after you go to bed while others are up (replaces the world's input); [timer] the host's day timer as
     * last seen and [timerChip] the chip under the clock for you while you are still up; [sleepHeld] you went to bed
     * and the night hasn't come (VM memory); [connectionLost] the banner while the connection is down and tried
     * again, [cantReach] the give-up sheet, [hostStopped] the host's name once the game ended under you (with [left]).
     */
    val otherPlayers: List<OtherPlayerUi> = emptyList(),
    val sleeping: SleepingUi? = null,
    val timer: TimerUi? = null,
    val timerChip: TimerUi? = null,
    val sleepHeld: Boolean = false,
    val connectionLost: String? = null,
    val cantReach: CantReachUi? = null,
    val hostStopped: String? = null,
    /** While you were away (CTL-990, D-1003): the away nights the host handed back, until Continue. */
    val awayCard: AwayCardUi? = null,
    /** Chat on a server (CTL-991, D-1004): [chatView] which chat sheet is open (VM state), [chat] what it shows. */
    val chatView: ChatView = ChatView(),
    val chat: ChatUi = ChatUi(),
    /**
     * A player's card (CTL-992, D-1004): [playerCardView] whose and its choices (VM state), [playerCard] what it shows;
     * [openHostScreen] asks the route for the hosting screen (the menu's **Host screen**).
     */
    val playerCardView: PlayerCardView? = null,
    val playerCard: PlayerCardUi? = null,
    val openHostScreen: Boolean = false,
) {
    /** The first shopkeeper standing at an open counter on this map, or null (the first of [clerks]). */
    val clerk: ClerkUi? get() = clerks.firstOrNull()

    /** A sheet, the talk box, a cast or its catch card is open: Esc or Back closes it ([WorldAction.CloseSheet]). */
    val sheetOpen: Boolean
        get() = seedPicker != null || talk != null || neighbourTalk != null || market != null || store != null ||
            stall != null ||
            eatery != null || coop != null || bank != null || phone != null || bag != null || traps != null ||
            travel != null ||
            pass != null || cart != null || caveMouth != null || smelt != null || junkshop != null ||
            fund != null || projects != null || animals != null || jobs != null || board != null || contest != null ||
            fundBoard != null || townBoard != null || offices != null || chiefDesk != null || casting != null ||
            catchCard != null || cook != null || storage != null || foodCart != null || petCare != null ||
            festivalStall != null || jeweler != null || hallOfFame != null || hallPhotoCard != null || workbench != null
}

sealed interface WorldAction {
    /** The player's feet entered [tile] (one event per tile crossed, never per frame). */
    data class Moved(val tile: Tile) : WorldAction

    /** The player walked into the blocked [tile]: a door there opens. */
    data class Bumped(val tile: Tile) : WorldAction

    /** The context button (E on desktop). */
    data object Use : WorldAction

    /** A tap or click on [tile] next to the player (D-603): acts on the plot there, as the button would. */
    data class UseAt(val tile: Tile) : WorldAction

    /** Plants [cropId] on the plot the seed picker is open for. */
    data class PlantSeed(val cropId: String) : WorldAction

    data object CloseSheet : WorldAction

    /** A job's button on the jobs board: waits for its next start if need be, then works the shift (D-204). */
    data class WorkJob(val job: Job) : WorldAction

    /** The shift card's OK. */
    data object DismissShift : WorldAction

    /** The jobs board's tab: Jobs, Requests or Mine (CTL-866). */
    data class ChooseJobsTab(val tab: JobsTab) : WorldAction

    /** The jobs board's request chip (CTL-1016): All or Deliveries. */
    data class ChooseRequestFilter(val filter: RequestFilter) : WorldAction

    /** On Deliveries (CTL-1016): Fits my vehicle ([fits]) or All. */
    data class ChooseDeliveriesFit(val fits: Boolean) : WorldAction

    /** The lease-out row's boundary stepper (CTL-1016): ₱50 up or down, inside the allowed range. */
    data class StepLeaseBoundary(val up: Boolean) : WorldAction

    /** **Take it** on a request's card, on the jobs board or the phone (CTL-866, D-903). */
    data class TakeRequest(val requestId: Int) : WorldAction

    /** **Drop** on one of your requests: back to the board, no penalty. */
    data class DropRequest(val requestId: Int) : WorldAction

    /** **Give …** in the requester's talk box: hands the request's goods over (the engine's FinishRequest). */
    data class GiveRequest(val requestId: Int) : WorldAction

    /** Their orders in a neighbour's talk box: the phone opens on the Market board app's Orders tab (CTL-877). */
    data object OpenNeighbourOrders : WorldAction

    /** Their offer in a neighbour's talk box: a toast says where it is posted (CTL-877). */
    data object ShowNeighbourOffer : WorldAction

    /** Shop in the talk box: the counter's sheet opens. */
    data object Shop : WorldAction

    /** Gift in the talk box (D-703): the gift picker opens over it. */
    data object OpenGift : WorldAction

    /** Back in the gift picker: the talk box again. */
    data object CloseGift : WorldAction

    /** **Spend time · 30 min** in the talk box (CTL-896): the due heart scene starts; nothing is sent yet. */
    data object StartHeartScene : WorldAction

    /** The scene's closing line was passed with [replies] (one 0/1 a beat): sends the engine's PlayHeartEvent. */
    data class FinishHeartScene(val replies: List<Int>) : WorldAction

    /** Back / Esc in a scene: "Leave the scene? You can see it another day." */
    data object LeaveHeartScene : WorldAction

    /** The leave question's answer: [leave] ends the scene with nothing sent, else it plays on. */
    data class ConfirmLeaveScene(val leave: Boolean) : WorldAction

    /** A tab of the gift picker. */
    data class ChooseGiftTab(val tab: GiftTab) : WorldAction

    /** A cell of the gift picker: [itemId] of [quality]. */
    data class SelectGift(val itemId: String, val quality: Quality) : WorldAction

    /** Give the selected gift. */
    data object GiveSelectedGift : WorldAction

    /** The wholesale sheet's tab. */
    data class ChooseMarketTab(val tab: MarketTab) : WorldAction

    /** A good on the wholesale sheet. */
    data class SelectGood(val itemId: String) : WorldAction

    /** The wholesale sheet's quantity. */
    data class SetQuantity(val quantity: Long) : WorldAction

    /** Buy or sell the selected good and quantity, as the tab says. */
    data object Trade : WorldAction

    /** The Hardware Store's tab. */
    data class ChooseStoreTab(val tab: StoreTab) : WorldAction

    /** Buy or repair at the Hardware Store. */
    data class BuyAtStore(val item: StoreItem) : WorldAction

    /** The answer to [StoreSheet.endLease] (CTL-1006): end the lease, or keep it. */
    data class ConfirmEndLease(val end: Boolean) : WorldAction

    /** A good from the bag on the stall sheet. */
    data class SelectStallGood(val itemId: String) : WorldAction

    /** How many of it to show. */
    data class SetStallQuantity(val quantity: Long) : WorldAction

    /** The price tier to show it at. */
    data class ChooseTier(val tier: Tier) : WorldAction

    /** Put the selected good, quantity and tier on the stall. */
    data object StockStall : WorldAction

    /** Wait at the stall for a haggler ([TEND_MINUTES] at most). */
    data object TendStall : WorldAction

    /** Answer the haggler at the stall. */
    data class AnswerHaggle(val answer: HaggleAnswer) : WorldAction

    /** A dish on Mel's menu. */
    data class SelectMeal(val itemId: String) : WorldAction

    /** Order the selected dish: eaten at the eatery when [eatHere], else into the bag. */
    data class OrderMeal(val eatHere: Boolean) : WorldAction

    /** Buy the cooperative sheet's quantity of bait. */
    data object BuyBait : WorldAction

    /** The cooperative counter's tab. */
    data class ChooseCoopTab(val tab: CoopTab) : WorldAction

    /** The bank window's tab (CTL-812). */
    data class ChooseBankTab(val tab: BankTab) : WorldAction

    /** The bank window's amount: a chip, or the minus and plus buttons (a loan size on the Loan tab). */
    data class SetBankAmount(val amount: Long) : WorldAction

    /** Put the bank sheet's amount into savings. */
    data object Deposit : WorldAction

    /** Take the bank sheet's amount out of savings. */
    data object Withdraw : WorldAction

    /** Borrow the bank sheet's loan size. */
    data object TakeLoan : WorldAction

    /** Buy this season's crop insurance at the bank window's Insure tab (CTL-847). */
    data object BuyCropInsurance : WorldAction

    /** Buy the livestock permit at the cooperative. */
    data object BuyLivestockPermit : WorldAction

    /** Buy one animal of [kind] (a chick or a piglet) at the cooperative. */
    data class BuyAnimal(val kind: AnimalKind) : WorldAction

    /** Buy the cooperative sheet's quantity of feed, in kg. */
    data object BuyFeed : WorldAction

    /** A tap on the butcher's coop or pen in reach: its animals sheet opens. */
    data class OpenAnimals(val place: AnimalPlace) : WorldAction

    /** Feed every animal not fed today (the context button at the coop or pen, and the animals sheet's button). */
    data object FeedAll : WorldAction

    /** Butcher the grown animal [animalId] from the coop's or pen's sheet (CTL-809): its meat goes into the bag. */
    data class ButcherAnimal(val animalId: Int) : WorldAction

    /** Sell the grown animal [animalId] live to the butcher shop, at the engine's live price (CTL-809). */
    data class SellAnimalLive(val animalId: Int) : WorldAction

    /** A food in the bag. */
    data class SelectFood(val itemId: String, val quality: Quality = Quality.NORMAL) : WorldAction

    /** The kitchen sheet's stepper: [batches] of [recipeId] (CTL-887). */
    data class SetCookBatches(val recipeId: String, val batches: Int) : WorldAction

    /** **Cook** on a recipe's row: cooks the batches the row shows (CTL-887). */
    data class CookRecipe(val recipeId: String) : WorldAction

    /** A cell on the chest's sheet: [fromChest] says which grid (CTL-888). */
    data class SelectStorage(val itemId: String, val quality: Quality, val fromChest: Boolean) : WorldAction

    /** The chest sheet's stepper (and All): the [amount] to move. */
    data class SetStorageAmount(val amount: Int) : WorldAction

    /** **Store** (a bag cell) or **Take** (a chest cell): moves the selected amount. */
    data object MoveStorage : WorldAction

    /** Eat the selected food from the bag. */
    data object EatFood : WorldAction

    /** Eat anyway (past the day's full meals), or not now. */
    data class ConfirmMeal(val eat: Boolean) : WorldAction

    /** Reel in on the timing bar (D-1101): the marker stopped at [score] (0..100; a miss is 0). */
    data class ReelIn(val score: Int) : WorldAction

    /** Auto on the timing bar: the cast lands at normal quality only. */
    data object AutoCast : WorldAction

    /** Cast again from the catch card, at the same spot. */
    data object CastAgain : WorldAction

    /** A tap on the catch card closes it. */
    data object CloseCatch : WorldAction

    /** Set one more crab trap in the river. */
    data object SetTrap : WorldAction

    /** Collect what the traps caught overnight. */
    data object CollectTraps : WorldAction

    /** Take the trip from the travel sheet: to the quarry or back, by jeep or on foot. */
    data class Travel(val walk: Boolean, val by: VehicleKind? = null) : WorldAction

    /**
     * Get on [kind] (or off with null) (CTL-1001, CTL-1002): the Vehicle tab's Ride / Get off -> Action.RideVehicle.
     */
    data class Ride(val kind: VehicleKind?) : WorldAction

    /** The bag's **Repair at the Hardware Store** on [kind]'s card (CTL-1006) -> Action.RepairVehicle. */
    data class RepairVehicle(val kind: VehicleKind) : WorldAction

    /** The bag's **Call a mechanic** on a broken [kind]'s card (CTL-1006) -> Action.CallMechanic. */
    data class CallMechanic(val kind: VehicleKind) : WorldAction

    /** The breakdown card's mechanic before 06:00 (CTL-1007): Wait([minutes]) until the mechanic answers, then call. */
    data class WaitForMechanic(val kind: VehicleKind, val minutes: Int) : WorldAction

    /** CTL-1021: **Ask a player** on the breakdown card -> Action.AskForMechanic. */
    data class AskForMechanic(val kind: VehicleKind) : WorldAction

    /** Buy the quarry pass at the Village Hall's desk. */
    data object BuyPass : WorldAction

    /** Take what fits out of quarry storage. */
    data object TakeStorage : WorldAction

    /** Have quarry storage delivered to the bag for the fee. */
    data object DeliverStorage : WorldAction

    /** Go down from the cave mouth's sheet, starting at [floor] (1, or an elevator floor reached). */
    data class EnterCave(val floor: Int) : WorldAction

    /** Climb back up out of the cave to the quarry. */
    data object LeaveCave : WorldAction

    /** The cave-in prompt: step back out of the cave, the rock stays. */
    data object StepBack : WorldAction

    /** The cave-in prompt: shore the floor up with a support beam. */
    data object ShoreUp : WorldAction

    /** The cave-in prompt: swing anyway (under Real danger it can hurt). */
    data object KeepSwinging : WorldAction

    /** The injury card: the Health Worker's treatment for the fee. */
    data object TreatInjury : WorldAction

    /** The injury card: rest a day instead. */
    data object RestADay : WorldAction

    /** Leave [oreId] with Ramon: as many bars as the ore, the coal and the cash allow, ready the next morning. */
    data class SmeltOre(val oreId: String) : WorldAction

    /** Sell all of [itemId] the bag holds to [buyer] (the Hardware Store, the junkshop or the Village Fund). */
    data class SellOre(val buyer: OreBuyer, val itemId: String) : WorldAction

    /** The Village Fund's tab. */
    data class ChooseFundTab(val tab: FundTab) : WorldAction

    /** The Donate tab's amount (CTL-933): −/+100, ₱500, ₱1,000, All missing; kept within cash and what is missing. */
    data class SetDonateAmount(val pesos: Long) : WorldAction

    /** **Donate · ₱N** (CTL-933): the chosen amount to the running town project ([Action.Donate]). */
    data object DonateMoney : WorldAction

    /** "Give 40 kg stone" (CTL-933): the row's kg of [itemId] to the running project ([Action.DonateGoods]). */
    data class DonateGoods(val itemId: String) : WorldAction

    /** The chief desk's **Projects** button (CTL-933): opens the project sheet. */
    data object OpenProjects : WorldAction

    /** The chief desk's **Fund board** button (CTL-935): opens the board and unlocks the phone's Village Fund row. */
    data object OpenFundBoard : WorldAction

    /** The chief desk's **Town board** button (CTL-996): opens the board. */
    data object OpenTownBoard : WorldAction

    /** Closes the town board (Back, Esc). */
    data object CloseTownBoard : WorldAction

    /** The town board's tab (Town, Legacy; CTL-997). */
    data class SelectTownBoardTab(val tab: TownBoardTab) : WorldAction

    /** A built legacy project's plaque on the Legacy tab (CTL-997). */
    data class OpenLegacyPlaque(val project: TownProject) : WorldAction

    /** The fair row's **Enter** (CTL-999): the entry sheet for [category] inside the board. */
    data class OpenFairEntry(val category: FairCategory) : WorldAction

    /** A row picked on the fair's entry sheet (CTL-999). */
    data class SelectFairEntry(val itemId: String, val quality: Quality) : WorldAction

    /** The entry sheet's **Enter** (CTL-999): sends EnterRegionalFair with the picked row (CTL-1029: or animal). */
    data object EnterFair : WorldAction

    /** An animal picked on the prize animal's picker (CTL-1029). */
    data class SelectFairAnimal(val animalId: Int) : WorldAction

    /** The best stall's **Enter** on the fair row (CTL-1029): sends EnterRegionalFairStall. */
    data object EnterFairStall : WorldAction

    /** The fair's results card's **OK** (CTL-999), or a tap, or the first step. */
    data object DismissFairResults : WorldAction

    /** The board's **Give to the Fund**: closes it and opens the Fund sheet on its Donate tab. */
    data object TownBoardGive : WorldAction

    /** The board's **Projects**: closes it and opens the projects sheet. */
    data object TownBoardProjects : WorldAction

    /** The level-up card's **OK** (or a first step): puts it away. */
    data object DismissTownLevelUp : WorldAction

    /** The level-up card's **See what opened**: shows the new jobs. */
    data object SeeWhatOpened : WorldAction

    /** The level-up card's **Open the Jobs Board**: puts the card away and opens the board. */
    data object OpenJobsFromLevelUp : WorldAction

    /** **Offices** at the chief desk (CTL-937): opens the sheet. */
    data object OpenOffices : WorldAction

    /** **Chief's desk** at the chief desk (CTL-939): opens the desk, for a player Chief. */
    data object OpenChiefDesk : WorldAction

    /** A rate's row on the desk: its page, the draft at next season's percent. */
    data class OpenDeskRate(val rate: Rate) : WorldAction

    /** The desk's Next project row: the project page. */
    data object OpenDeskProject : WorldAction

    /** **−10%** / **+10%** on a rate's page (view state only). */
    data class StepDeskRate(val up: Boolean) : WorldAction

    /** The **Can pay now** / **All** chips on the project page. */
    data class FilterDeskProjects(val canPayOnly: Boolean) : WorldAction

    /** A project picked on the project page. */
    data class SelectDeskProject(val project: TownProject) : WorldAction

    /** **Send to the council**: the engine's ProposeChange with the page's change. */
    data object SendToCouncil : WorldAction

    /** The desk's Fiesta budget row (CTL-948): its page, the draft at the budget now. */
    data object OpenDeskFiesta : WorldAction

    /** The desk's Treasurer row (CTL-948): its page. */
    data object OpenDeskTreasurer : WorldAction

    /** The desk's Franchise cap and Quarry quota rows (CTL-1027). */
    data object OpenDeskFranchise : WorldAction

    data object OpenDeskQuota : WorldAction

    /** The desk's **Project funds** row (CTL-961): the skim card. */
    data object OpenDeskSkim : WorldAction

    /** **Skim ₱N** on the skim card (CTL-961): the engine's SkimProject. **Keep it clean** is ChiefDeskBack. */
    data object SkimProject : WorldAction

    /** **−₱500** / **+₱500** on the fiesta budget's page (view state only; CTL-948). */
    data class StepDeskBudget(val up: Boolean) : WorldAction

    /** Someone picked on the Treasurer's page (CTL-948). */
    data class SelectDeskTreasurer(val holder: Holder) : WorldAction

    /** **Ask for a recall** on the Offices sheet (CTL-948): the engine's AskRecall. */
    data object AskRecall : WorldAction

    /** **Apply** on a post's row of the Offices sheet (CTL-968): the engine's ApplyForPost. */
    data class ApplyForPost(val post: Post) : WorldAction

    /** **Leave** on the post the player holds (CTL-968): asks first ([WorldUiState.leavePost]). */
    data class AskLeavePost(val post: Post) : WorldAction

    /** The Leave question's answer (CTL-968): **Leave** sends LeavePost, **Not now** closes the card. */
    data class ConfirmLeavePost(val leave: Boolean) : WorldAction

    /** **Back** on a rate's or the project page: the desk's rows. */
    data object ChiefDeskBack : WorldAction

    /** **Run for office** (CTL-937): the filing sheet. */
    data object OpenFiling : WorldAction

    /** A seat chip on the filing sheet. */
    data class SelectOfficeSeat(val seat: Seat) : WorldAction

    /** A promise row on the filing sheet; null is "No promise". */
    data class SelectPromise(val project: TownProject?) : WorldAction

    /** **File · Councilor**: sends the engine's FileForOffice. */
    data object SubmitFiling : WorldAction

    /** **Withdraw** your candidacy. */
    data object WithdrawCandidacy : WorldAction

    /** **Vote** on voting day: the ballot page. */
    data object OpenBallot : WorldAction

    /** A name tapped on the ballot: picked or unpicked in [seat]'s race (view state only). */
    data class PickCandidate(val seat: Seat, val holder: Holder) : WorldAction

    /** **Cast your vote**: sends the engine's CastVote. */
    data object SubmitBallot : WorldAction

    /** **Back** on the filing sheet or the ballot: the offices. */
    data object OfficesBack : WorldAction

    /** OK on the election's results card. */
    data object DismissElectionResults : WorldAction

    /** **Take office** on a win: the oath scene (nothing is sent). */
    data object TakeOffice : WorldAction

    /** The Bank app's Village Fund row (CTL-935): opens the board on the phone, once it was seen at the Hall. */
    data object OpenPhoneFundBoard : WorldAction

    /** A tab of the open Fund board (CTL-935). */
    data class SelectFundTab(val tab: FundBoardTab) : WorldAction

    /** A line of the open Fund board whose entries to list (CTL-935); null back to the lines. */
    data class SelectFundLine(val line: FundLine?) : WorldAction

    /** The Fund board's Back (CTL-935): a line's entries to the lines, then the phone's board to the Bank app. */
    data object FundBoardBack : WorldAction

    /** A tab of Ramon's forge (CTL-900): Smelt or Jewelry. */
    data class ChooseForgeTab(val tab: ForgeTab) : WorldAction

    /** **Buy** on the forge's Jewelry tab (CTL-900): Ramon's bracelet. */
    data object BuyBracelet : WorldAction

    /** **Make** on the forge's Jewelry tab (CTL-900): a bracelet from a quartz and thread. */
    data object MakeBracelet : WorldAction

    /** **Buy** on a ring row of the forge's Jewelry tab (CTL-904): Ramon's ready-made ring of [tier]. */
    data class BuyRing(val tier: RingTier) : WorldAction

    /** **Make** the simple ring (CTL-904): 1 silver bar, 1 amethyst and the fee. */
    data object MakeRing : WorldAction

    /** **Make** the wedding bands (CTL-904): 2 silver bars and the fee. */
    data object MakeBands : WorldAction

    /** **Craft** a piece of jewelry on the forge's Jewelry tab (CTL-970). */
    data class CraftJewelry(val itemId: String) : WorldAction

    /** **Order** the wedding bands from Ramon (CTL-904): in the bag tomorrow morning. */
    data object OrderBands : WorldAction

    /** The propose card's answer (CTL-904): **Propose** sends the ring, **Not now** keeps the picker. */
    data class ConfirmPropose(val propose: Boolean) : WorldAction

    /** **Break up** on the partner's People profile (CTL-904): the card asks first. */
    data class AskBreakUp(val villagerId: String) : WorldAction

    /** The break-up card's answer (CTL-904): **Break up** sends [Action.BreakUp], **Not now** closes the card. */
    data class ConfirmBreakUp(val breakUp: Boolean) : WorldAction

    /** **Chore** in the moved-in spouse's talk box (CTL-906): the chore sheet opens. */
    data object OpenChore : WorldAction

    /** Back in the chore sheet: the talk box again. */
    data object CloseChore : WorldAction

    /** A chore on the chore sheet (a blocked one is chosen too; Ask then says why). */
    data class ChooseChore(val chore: Chore) : WorldAction

    /** **Every day** (true) or **Just today** (false) on the chore sheet. */
    data class ChooseChoreEveryDay(val everyDay: Boolean) : WorldAction

    /** **Ask** on the chore sheet: sends [Action.SetChore]; the spouse's asked line shows in the talk box. */
    data object AskChore : WorldAction

    /** **Teach** in a child's or teen's talk box (CTL-919): the teach sheet opens. */
    data object OpenTeach : WorldAction

    /** Back in the teach sheet: the talk box again. */
    data object CloseTeach : WorldAction

    /** **Teach** on a row of the teach sheet: sends [Action.Teach]. */
    data class TeachSkill(val skill: Skill) : WorldAction

    /** **Work** in Nora's talk box (CTL-943): her pitch opens in the box. */
    data object OpenPitch : WorldAction

    /** **Not now** on the pitch: back to the usual box. */
    data object ClosePitch : WorldAction

    /** **Take the job** on the pitch: sends [Action.TakeReporterJob]. */
    data object TakeReporterJob : WorldAction

    /** **Story** in a reporter's Nora box: the story builder opens. */
    data object OpenStory : WorldAction

    /** Back in the story builder: Nora's box again. */
    data object CloseStory : WorldAction

    /** A lead's card on the story builder. */
    data class SelectLead(val leadId: String) : WorldAction

    /** **Facts only** (false) or **Bold headline** (true) on the story builder. */
    data class SetBold(val bold: Boolean) : WorldAction

    /** **Send to Nora** on the story builder: sends [Action.FileStory]. */
    data object SendStory : WorldAction

    /** **Quit job** on the story builder: sends [Action.QuitReporterJob]. */
    data object QuitReporterJob : WorldAction

    /** **Note it** in the witness's talk box: sends [Action.NoteEvidence] (WITNESS). */
    data object NoteWitness : WorldAction

    /** **Note it** on a project money line of the Hall's Fund board: sends [Action.NoteEvidence] (LEDGER). */
    data object NoteLedger : WorldAction

    /** A tab of the phone's Notebook (CTL-943). */
    data class SelectNotebookTab(val tab: NotebookTab) : WorldAction

    /** A food row on the pet's care sheet (CTL-908). */
    data class SelectPetFood(val itemId: String, val quality: Quality) : WorldAction

    /** **Feed and pet · 5 min** on the care sheet: sends [Action.CarePet] with the selected food (CTL-908). */
    data object CarePet : WorldAction

    /** Typing in the stray's name field (CTL-908). */
    data class SetStrayName(val name: String) : WorldAction

    /** **Name it** on the stray's card: sends [Action.AdoptStray]; a refused name shows under the field (CTL-908). */
    data object AdoptStray : WorldAction

    /**
     * **Not now** on the stray's card (CTL-908): the first time it keeps the offer and the card returns the next
     * morning, the next time sends [Action.DeclineStray].
     */
    data object PostponeStray : WorldAction

    /** **Family** at your bed (CTL-917): the start-family card opens (or the expecting line). */
    data object OpenFamily : WorldAction

    /** **Not now** or **Close** on the start-family card (CTL-917). */
    data object CloseFamily : WorldAction

    /** **Retire** (or **Retire as Luz**) on the Family card (CTL-974): the retire card, or the reason it's blocked. */
    data class OpenRetire(val childId: String) : WorldAction

    /** **Not now** on the retire card (CTL-974). */
    data object CloseRetire : WorldAction

    /** **Retire** on the retire card: sends [Action.Retire], then the look sheet (CTL-974). */
    data object ConfirmRetire : WorldAction

    /** `<` or `>` on a look row's style (CTL-974): [step] is 1 or -1. */
    data class StepLookStyle(val family: String, val step: Int) : WorldAction

    /** `<` or `>` on a look row's colour (CTL-974). */
    data class StepLookColour(val family: String, val step: Int) : WorldAction

    /** **Done** on the look sheet (and Back): saves the look to the slot, then the new generation card (CTL-974). */
    data object FinishLook : WorldAction

    /** **OK** on the new generation card (and Back) (CTL-974). */
    data object DismissNewGeneration : WorldAction

    /** **Have a baby** on the start-family card: sends [Action.StartFamily] (BABY). */
    data object HaveBaby : WorldAction

    /** **Adopt** on the start-family card: sends [Action.StartFamily] (ADOPT). */
    data object Adopt : WorldAction

    /** Typing in the arrival card's name field (CTL-917). */
    data class SetChildName(val name: String) : WorldAction

    /** **Rename** on the arrival card: sends [Action.RenameChild]; a refused name shows under the field. */
    data object RenameChild : WorldAction

    /** **Welcome, Luz** on the arrival card: puts it away (its answer is kept here, not saved). */
    data object WelcomeChild : WorldAction

    /** **Take Mochi home** in Grandma Pilar's talk box while the pet stays with her (CTL-908): [Action.BringPetHome]. */
    data object TakePetHome : WorldAction

    /** **Future** in a young adult's talk box (CTL-972): the talk ends and the choice card opens. */
    data object OpenFuture : WorldAction

    /** **Later** on the choice card (CTL-972): it goes for today; **Future** in the talk box asks again. */
    data object FutureLater : WorldAction

    /** **Help at home** on the choice card (CTL-972): sends [Action.ChooseFuture] (HELPER). */
    data object FutureHelp : WorldAction

    /** **Own life** on the choice card (CTL-972): asks first ("Luz moves out tonight..."). */
    data object FutureOwnLife : WorldAction

    /** **Move out** on the own-life confirm (CTL-972): sends [Action.ChooseFuture] (OWN_LIFE). */
    data object FutureConfirmOwnLife : WorldAction

    /** **Not yet** on the own-life confirm (CTL-972): back to the three choices. */
    data object FutureCancelOwnLife : WorldAction

    /** The pet treat's stepper on the cooperative's Bait tab (CTL-908). */
    data class SetTreatAmount(val amount: Long) : WorldAction

    /** **Buy** on the pet treat row of the cooperative's Bait tab: sends [Action.BuyPetTreat] (CTL-908). */
    data object BuyPetTreat : WorldAction

    /** A pantry good's stepper on the cooperative's Bait · Treats · Pantry tab (CTL-925). */
    data class SetPantryAmount(val itemId: String, val amount: Long) : WorldAction

    /** **Buy** on a pantry row of the cooperative: sends [Action.BuyPantry] with the row's amount (CTL-925). */
    data class BuyPantry(val itemId: String) : WorldAction

    /** **Separate** on the spouse's People profile (CTL-906): the separation card asks first. */
    data class AskSeparate(val villagerId: String) : WorldAction

    /** The separation card's answer (CTL-906): **Separate** sends [Action.Separate], **Not now** closes the card. */
    data class ConfirmSeparate(val separate: Boolean) : WorldAction

    /** **Date** in the partner's talk box (CTL-900): the date sheet opens. */
    data object OpenDate : WorldAction

    /** Back in the date sheet: the talk box again. */
    data object CloseDate : WorldAction

    /** A place on the date sheet. */
    data class ChooseDatePlace(val place: DatePlace) : WorldAction

    /** **Ask · Riverside at sunset** on the date sheet: the date scene starts; nothing is sent until it ends. */
    data object AskOnDate : WorldAction

    /** **Wedding** in the fiance(e)'s talk box (CTL-904): the wedding sheet opens on the set day, else the earliest. */
    data object OpenWedding : WorldAction

    /** Back in the wedding sheet: the talk box again. */
    data object CloseWedding : WorldAction

    /** A place chip on the wedding sheet. */
    data class ChooseWeddingPlace(val place: WeddingPlace) : WorldAction

    /** A day on the wedding sheet's grid: an allowed day is picked, a dimmed one shows why. */
    data class SelectWeddingDay(val day: Int) : WorldAction

    /** `<` / `>` on the wedding sheet's grid: [delta] seasons, from this season to three on. */
    data class PageWedding(val delta: Int) : WorldAction

    /** **Set · Rainy 12, plaza** on the wedding sheet: sends [Action.SetWeddingDay]. */
    data object SetWedding : WorldAction

    /** The ask-out card's answer (CTL-900): **Ask her out** sends the gift, **Not now** keeps the picker. */
    data class ConfirmAskOut(val ask: Boolean) : WorldAction

    /** The marketplace board's tab (CTL-823). */
    data class ChooseBoardTab(val tab: BoardTab) : WorldAction

    /** The Orders tab's filter chip: all, sell orders, buy orders. */
    data class ChooseBoardFilter(val filter: BoardFilter) : WorldAction

    /** An order card's stepper: how much of order [orderId] to buy or sell. */
    data class SetOrderAmount(val orderId: Int, val amount: Long) : WorldAction

    /** An order card's Buy or Sell: fills the stepper's amount of order [orderId]. */
    data class FillBoardOrder(val orderId: Int) : WorldAction

    /** The Post tab's I sell / I want (CTL-824): the good, amount and price start over. */
    data class ChoosePostSide(val side: OrderSide) : WorldAction

    /** The Post tab's good: the amount and price start over (the price at its midpoint). */
    data class SelectPostGood(val itemId: String) : WorldAction

    /** The Post tab's amount stepper. */
    data class SetPostAmount(val amount: Long) : WorldAction

    /** The Post tab's price stepper (a unit); the sheet keeps it inside the board's band. */
    data class SetPostPrice(val price: Long) : WorldAction

    /** How long the order stays up: 1, 3 or 7 days. */
    data class ChoosePostDays(val days: Int) : WorldAction

    /** **Post · fee ₱N**: posts the Post tab's order through the engine's PostOrder. */
    data object PostBoardOrder : WorldAction

    /** Take down on one of your orders: asks first ([WorldUiState.takeDown]). */
    data class TakeDownOrder(val orderId: Int) : WorldAction

    /** The answer to [WorldUiState.takeDown]: take the order down, or keep it up. */
    data class ConfirmTakeDown(val takeDown: Boolean) : WorldAction

    /** The Contracts tab's **Offer a contract** (open) and **Back to offers** (CTL-826). */
    data class OpenContractForm(val open: Boolean) : WorldAction

    /** An open offer's Sign stepper: [kgPerDay] of contract [contractId] (a part leaves the rest open). */
    data class SetContractPart(val contractId: Int, val kgPerDay: Long) : WorldAction

    /** **Sign** or **Sign part** on an open offer: the stepper's kg a night (the engine's AcceptContract). */
    data class SignContract(val contractId: Int) : WorldAction

    /** The Offer a contract form's choices; the form keeps them inside what it allows. */
    data class ChangeOffer(val form: OfferForm) : WorldAction

    /** **Offer contract**: the form's offer through the engine's OfferContract. */
    data object OfferBoardContract : WorldAction

    /** **Cancel** on one of the player's contracts: an offer comes down, a signed one ends before its first night. */
    data class CancelBoardContract(val contractId: Int) : WorldAction

    /** The screen started showing [WorldUiState.feedback]. */
    data object FeedbackShown : WorldAction

    /** The Decorate button or F (CTL-856): Decorate mode opens, inside your own house. */
    data object OpenDecorate : WorldAction

    /** A piece of [kind] in the furniture box tapped: it comes out in hand (a piece already in hand goes back). */
    data class TakeFromBox(val kind: FurnitureKind) : WorldAction

    /** A framed photo (CTL-955) in the box tapped: it comes out in hand; only the back wall's row is green. */
    data class TakeFrame(val frameId: String) : WorldAction

    /**
     * The pointer (finger or mouse) over room [tile] while a piece is in hand: the piece follows it, snapped to tiles.
     * Sent once a tile, never per frame.
     */
    data class HoverPiece(val tile: Tile) : WorldAction

    /** A tap or click on room [tile]: with nothing in hand the placed piece there is picked up; else Place there. */
    data class DecorateTap(val tile: Tile) : WorldAction

    /** **Flip** (R): the piece in hand mirrors left to right. */
    data object FlipPiece : WorldAction

    /** **Place** (a click): the piece in hand stands where it is, or a red spot toasts why not. */
    data object PlacePiece : WorldAction

    /** **Store** (right-click): the piece in hand goes back in the box; never the bed or the last chest. */
    data object StorePiece : WorldAction

    /** **Done** (Esc, Back): Decorate mode closes; a piece still in hand goes back where it was. */
    data object CloseDecorate : WorldAction

    data class Hold(val slot: Int) : WorldAction

    data object OpenBag : WorldAction

    /** The bag's tab: Food or Skills (CTL-811). */
    data class ChooseBagTab(val tab: BagTab) : WorldAction

    /** A skill row on the Skills tab: its detail opens; null closes it (Back). */
    data class OpenSkill(val skill: Skill?) : WorldAction

    data object OpenPhone : WorldAction

    /** A tile on the phone's home: the Village Daily and the Map open, the others say "Coming soon" (CTL-819). */
    data class OpenPhoneApp(val app: PhoneApp) : WorldAction

    /** A place tapped on the phone's Map (its name in the map's `places`), or null to clear it (CTL-820). */
    data class SelectMapPlace(val place: String?) : WorldAction

    /** The Map app's tab: the village or the region (CTL-1000). */
    data class SelectMapTab(val tab: MapTab) : WorldAction

    /** A place tapped on the region map, or null to clear it (CTL-1000). */
    data class SelectRegionPlace(val place: RegionPlace?) : WorldAction

    /** The Calendar's `<` ([delta] −1) and `>` (+1): another season, this one to three on (CTL-822). */
    data class PageCalendar(val delta: Int) : WorldAction

    /** A day tapped on the Calendar (its absolute day number): its detail (CTL-822). */
    data class SelectCalendarDay(val day: Int) : WorldAction

    /** A tab of the Market board app: Prices or Orders (CTL-825). */
    data class SelectMarketTab(val tab: PhoneMarketTab) : WorldAction

    /** A good tapped on the Market board's Prices (its large chart), or null to go back to the list (CTL-825). */
    data class SelectMarketGood(val itemId: String?) : WorldAction

    /**
     * A row of the phone's Village Guide (CTL-857): opens that play [day]'s tips and marks it read (a locked day does
     * nothing); null goes back to the guide's list.
     */
    data class OpenGuideDay(val day: Int?) : WorldAction

    /** Opens a sender's thread in the Messages app and marks it read (CTL-858). */
    data class OpenMessagesThread(val from: NoticeFrom) : WorldAction

    /** Back from an opened thread to the Messages list (CTL-858). */
    data object CloseMessagesThread : WorldAction

    /** **No** / **Yes** on the council vote card in Messages (CTL-940): CouncilVote on the open proposal. */
    data class VoteOnProposal(val yes: Boolean) : WorldAction

    /** **Keep** / **Recall** on the recall card in Messages (CTL-948): RecallVote. */
    data class VoteOnRecall(val keep: Boolean) : WorldAction

    /** A tab of the phone's People app (CTL-864). */
    data class SelectPeopleTab(val tab: PeopleTab) : WorldAction

    /** A met villager's profile in the People app (CTL-864), or null to go back to the list. */
    data class OpenPerson(val villagerId: String?) : WorldAction

    /** A tab of the phone's Collection app (CTL-946). */
    data class SelectBookTab(val set: CollectionSet) : WorldAction

    /** An entry of the Collection app's grid (found or not), or null to go back to the grid (CTL-946). */
    data class OpenBookEntry(val itemId: String?) : WorldAction

    /** A tap on the first-find card: the phone at the Collection app on that entry (CTL-946). */
    data object OpenFirstFind : WorldAction

    /** The set-complete card put away (CTL-946). */
    data object DismissSetComplete : WorldAction

    /** The Back button of a phone app: to the phone's home. */
    data object PhoneBackToHome : WorldAction

    /** A tap on the stamina bar: the exact number as a toast. */
    data object ShowStamina : WorldAction

    data class ChooseWake(val choice: WakeChoice) : WorldAction

    /** Sleep on the night summary: on to the morning card. */
    data object DismissNight : WorldAction

    /** The give-up sheet's **Title** (CTL-989): close the game without saving and leave. */
    data object LeaveToTitle : WorldAction

    /** The give-up sheet's **Try again** (CTL-989): reconnect. */
    data object TryAgain : WorldAction

    /** A tap on the morning card (the first step dismisses it too). */
    data object DismissMorning : WorldAction

    /** A snack picked on the food cart's sheet (CTL-890). */
    data class SelectSnack(val itemId: String) : WorldAction

    /** The food cart's stepper (CTL-890). */
    data class SetSnackAmount(val amount: Int) : WorldAction

    /** The food cart's **Buy**: the picked snack, the stepper's amount (CTL-890). */
    data object BuySnack : WorldAction

    /** A tab picked on the jeweler's sheet (CTL-929); the choice goes back to the tab's first good. */
    data class SelectJewelerTab(val tab: JewelerTab) : WorldAction

    /** A good picked on the jeweler's sheet (CTL-929). */
    data class SelectJewel(val itemId: String) : WorldAction

    /** The jeweler's stepper (CTL-929). */
    data class SetJewelAmount(val amount: Int) : WorldAction

    /** The jeweler's **Buy**: the picked good by the stepper's amount (CTL-929). */
    data object BuyJewel : WorldAction

    /** The Hall of Fame: the tab picked on its sheet (CTL-949). */
    data class SelectHallTab(val tab: HallTab) : WorldAction

    /** A plaque opened for who and when on the Hall of Fame; null goes back to the list (CTL-949). */
    data class SelectPlaque(val plaque: Plaque?) : WorldAction

    /** The Sick chip (CTL-960): opens the sick card. */
    data object OpenSickCard : WorldAction

    /** **Not now** on the sick card, or Back (CTL-960). */
    data object CloseSickCard : WorldAction

    /** The chief desk's **License test** button (CTL-1007): opens the intro card. */
    data object OpenLicenseTest : WorldAction

    /** **Take the test** (CTL-1007): the questions start (nothing is paid until the last answer). */
    data object StartLicenseTest : WorldAction

    /** The five [answers] in order (CTL-1007): [Action.TakeLicenseTest]; the result card follows. */
    data class SubmitLicenseTest(val answers: List<Int>) : WorldAction

    /** Closes the license card (Back, Esc, **Close**): nothing is sent. */
    data object CloseLicenseTest : WorldAction

    /** **Trades course** at the chief desk (CTL-1019): the card. */
    data object OpenTradesCourse : WorldAction

    data object CloseTradesCourse : WorldAction

    /** **Enrol** on the course card: [Action.EnrolCourse]. */
    data object EnrolTradesCourse : WorldAction

    /** One piece at the workbench (CTL-1019): [Action.BuildFurniture]; the sheet stays open. */
    data class BuildPiece(val kind: FurnitureKind) : WorldAction

    /** **Repair** on the workbench sheet (CTL-1019): [Action.RepairTool] at the bench. */
    data class RepairAtBench(val tool: Tool) : WorldAction

    /** The Hardware Store's stepper for a material (CTL-1019). */
    data class SetMaterialAmount(val itemId: String, val amount: Int) : WorldAction

    /** **Walk it home** on the breakdown card (CTL-1007): the card closes, the vehicle stays broken. */
    data object WalkItHome : WorldAction

    /** The chief desk's **Tricycle franchise** button (CTL-1009): opens the franchise card. */
    data object OpenFranchise : WorldAction

    /** **Not now** on the franchise card, or Back (CTL-1009). */
    data object CloseFranchise : WorldAction

    /** **Get it** on the franchise card (CTL-1009): Action.BuyFranchise; the card closes and a toast says what next. */
    data object BuyFranchise : WorldAction

    /** **Take her** on the passenger card (CTL-1009): the drive card for passenger [id]; nothing is sent yet. */
    data class TakePassenger(val id: String) : WorldAction

    /** **Pass** on the passenger card (CTL-1009): Action.PassRide; the passenger goes to the next in line or Raf. */
    data class PassPassenger(val id: String) : WorldAction

    /** **Drive** once its bar filled (CTL-1009): Action.TakeRide; the fare and XP toast. */
    data class DriveRide(val id: String) : WorldAction

    /** The chief desk's **Route franchise** button (CTL-1015): opens the route franchise card. */
    data object OpenRouteFranchise : WorldAction

    /** **Not now** on the route franchise card, or Back (CTL-1015). */
    data object CloseRouteFranchise : WorldAction

    /** **Get it** on the route franchise card (CTL-1015): Action.BuyRouteFranchise; the card closes, a toast follows. */
    data object BuyRouteFranchise : WorldAction

    /** The trip card's bar filled (CTL-1015): Action.DriveJeepneyTrip for the trip leaving at [hour]; the fares toast. */
    data class DriveJeepneyTrip(val hour: Int) : WorldAction

    /** **Hire a driver** on a tricycle's or jeepney's card (CTL-1015): Action.HireDriver([kind]). */
    data class HireDriver(val kind: VehicleKind) : WorldAction

    /** **Let go** on the card of the vehicle with a driver (CTL-1015): Action.FireDriver. */
    data object FireDriver : WorldAction

    /** **See the healer** on the sick card (CTL-960): TreatSickness; the card closes and "Feeling better." toasts. */
    data object TreatSickness : WorldAction

    /** The Scorched chip (CTL-966): opens the scorched kitchen's card. */
    data object OpenScorchedCard : WorldAction

    /** **Not now** on the Scorched card, or Back (CTL-966). */
    data object CloseScorchedCard : WorldAction

    /** The answer to [WorldUiState.rentStall] (CTL-927): rent the festival stall, or not now. */
    data class ConfirmRentStall(val rent: Boolean) : WorldAction

    /** A good picked on the festival stall sheet (CTL-927). */
    data class SelectFestivalGood(val itemId: String) : WorldAction

    /** The festival stall sheet's stepper (CTL-927). */
    data class SetFestivalQuantity(val quantity: Long) : WorldAction

    /** Cheap, Fair or Premium on the festival stall sheet (CTL-927). */
    data class ChooseFestivalTier(val tier: Tier) : WorldAction

    /** The festival stall sheet's **Stock** (CTL-927): the picked good, amount and tier. */
    data object StockFestivalStall : WorldAction

    /** **Take back** on a festival stall listing (CTL-927): every listing of [itemId] back to the bag. */
    data class TakeBackFestivalGood(val itemId: String) : WorldAction

    /** A bag row picked on the contest sheet (CTL-868). */
    data class SelectContestRow(val itemId: String, val quality: Quality) : WorldAction

    /** The judged contest's **Enter**: the picked row goes in. */
    data object EnterJudged : WorldAction

    /** The played contest's **Auto**: the engine's average score. */
    data object AutoContest : WorldAction

    /** The played contest's **Play**: opens the timing bar (D-902). */
    data object PlayContest : WorldAction

    /** Ten beats are in: the run's [score] waits on the "Your run" card. */
    data class ContestRunDone(val score: Int) : WorldAction

    /** The run card's **Enter score**. */
    data object EnterRunScore : WorldAction

    /** The run card's Cancel (or Back while playing): the game closes without entering. */
    data object CancelContestRun : WorldAction

    /** The results card's OK, or a tap on it (the first step puts it away too). */
    data object DismissContestResults : WorldAction

    /** The photo contest's results card's OK (CTL-955); the first step puts it away too. */
    data object DismissPhotoContestResults : WorldAction

    /** The contest sheet's tab (CTL-955): the Photo contest ([photo]) or the festival's own contest. */
    data class SelectContestTab(val photo: Boolean) : WorldAction

    /** A photo picked on the Photo contest tab. */
    data class SelectContestPhoto(val id: String) : WorldAction

    /** **Enter** on the Photo contest tab: the picked photo goes in (EnterPhoto). */
    data object EnterContestPhoto : WorldAction

    /** The Village Hall's **Look** at the winning photo (CTL-955); Close, Back and Esc are CloseSheet. */
    data object OpenHallPhoto : WorldAction

    /** The landfall card's OK, or a tap on it (the first step dismisses it too; D-206). */
    data object DismissLandfall : WorldAction

    /** Go to bed after midnight anyway, or not yet. */
    data class ConfirmLateSleep(val sleep: Boolean) : WorldAction

    /** Next (or Got it) on Grandma Pilar's tip: it is shown, the next one follows. */
    data object NextTip : WorldAction

    /** Skip tutorial on a tip: the confirm dialog asks first. */
    data object SkipTutorial : WorldAction

    /** Skip every tip from now on, or keep them. */
    data class ConfirmSkip(val skip: Boolean) : WorldAction

    /** The goal chip: the goals panel opens. */
    data object OpenGoals : WorldAction

    data object CloseGoals : WorldAction

    data object ToastShown : WorldAction

    /** Save and go back to the title (the load error's Back). */
    data object Quit : WorldAction

    /** Photo mode (CTL-953, D-1203): the Camera tile and P open it; nothing reaches the engine while it is open. */
    data object OpenPhotoMode : WorldAction

    data object ClosePhotoMode : WorldAction

    data class SelectPhotoTab(val tab: PhotoTab) : WorldAction

    /** Tab on desktop while photo mode is open. */
    data object CyclePhotoTab : WorldAction

    data class PickPose(val pose: PhotoPose) : WorldAction

    data class PickFilter(val filter: PhotoFilter) : WorldAction

    data class PickFrame(val frame: PhotoFrame) : WorldAction

    /** A sticker in the middle of the shot; refused past the most a photo takes. */
    data class AddSticker(val kind: PhotoSticker) : WorldAction

    /** A dragged sticker let go at ([x], [y]), fractions of the shot. */
    data class MoveSticker(val index: Int, val x: Float, val y: Float) : WorldAction

    data class ResizeSticker(val index: Int, val scale: Float) : WorldAction

    data class SelectSticker(val index: Int?) : WorldAction

    /** A sticker dragged onto the bin. */
    data class RemoveSticker(val index: Int) : WorldAction

    data object HidePhotoControls : WorldAction

    data object ShowPhotoControls : WorldAction

    /** The shutter: [shot] is the framed area in map px, [png] the picture (null when it couldn't be encoded). */
    class Shutter(val shot: PixelRect, val png: ByteArray?) : WorldAction

    /** The card's Take another. */
    data object TakeAnother : WorldAction

    /** The card's **Use as evidence** (CTL-961): the shot becomes the PHOTO piece of the scandal lead it proves. */
    data object UsePhotoAsEvidence : WorldAction

    /** The card's Album (and the thumbnail at the shutter's left): opens the album (CTL-954). */
    data object PhotoCardAlbum : WorldAction

    /** The album (CTL-954, D-1203, D-1204) over photo mode: opens it, closes it, and what goes on inside it. */
    data object OpenAlbum : WorldAction

    data object CloseAlbum : WorldAction

    /** The grid's Show older: another page of photos. */
    data object ShowOlderPhotos : WorldAction

    data class OpenAlbumPhoto(val id: String) : WorldAction

    data object CloseAlbumPhoto : WorldAction

    /** The Mark chips: a small "Cute Town Life" on saved and shared copies (a device setting). */
    data class SetPhotoMark(val on: Boolean) : WorldAction

    /** Frame it: shows the size choices, or goes back to the photo's buttons. */
    data class ShowFrameChoices(val show: Boolean) : WorldAction

    data class FrameAlbumPhoto(val size: FrameSize) : WorldAction

    data object SendAlbumPhotoToDaily : WorldAction

    data object EnterAlbumPhoto : WorldAction

    /** A long press or right-click on a photo, or the open photo's Delete: asks first. */
    data class AskDeletePhoto(val id: String) : WorldAction

    data class AnswerDeletePhoto(val delete: Boolean) : WorldAction

    /** Save or Share the open photo: the ViewModel sets [AlbumUi.request], the route runs it. */
    data class FileAlbumPhoto(val kind: PhotoFileKind) : WorldAction

    /** The route's answer to request [serial] ([desktop]: no share sheet, so "Saved." not "your phone's photos"). */
    class PhotoFileDone(val serial: Int, val result: PhotoSaveResult, val desktop: Boolean = false) : WorldAction

    /**
     * Esc (desktop) or the system Back (Android), D-802: the Controls list goes back, an open sheet or prompt closes,
     * the open menu resumes; with nothing open the pause menu opens. A haggle or cave-in waits for its answer.
     */
    data object Back : WorldAction

    /** A long press on the HUD clock: the pause menu opens (D-802). */
    data object OpenPause : WorldAction

    /** The menu's Resume. */
    data object Resume : WorldAction

    /** The menu's Controls, or F1 anywhere: the key list. */
    data object OpenControls : WorldAction

    /** The menu's Settings (CTL-815): the route opens the settings screen; the menu waits under it. */
    data object OpenSettings : WorldAction

    /** The route opened the settings screen. */
    data object SettingsOpened : WorldAction

    /** The menu's Save and quit: saves through the repository, then the title. */
    data object SaveAndQuit : WorldAction

    /** The menu's Quit to desktop (desktop only): saves first, then the app closes. */
    data object QuitToDesktop : WorldAction

    /** The menu's **Leave game** (CTL-990, servers, guests): the helpers sheet in the menu's place. */
    data object OpenLeaveGame : WorldAction

    /** Ticks or unticks a helper on the leave sheet. */
    data class ToggleHelper(val kind: HelperKind) : WorldAction

    /** The menu's **Players** (CTL-992, servers): the list in the menu's place. */
    data object OpenPlayers : WorldAction

    /** A tap on a player on the map, on their bubble or on their row in Players (CTL-992): their card. */
    data class OpenPlayerCard(val playerId: String) : WorldAction

    /** The card's close (or Back). */
    data object ClosePlayerCard : WorldAction

    /** The stepper of the card's order [orderId]. */
    data class SetCardOrderAmount(val orderId: Int, val amount: Long) : WorldAction

    /** Buy from / sell into the card's order [orderId] (the board's FillOrder). */
    data class FillCardOrder(val orderId: Int) : WorldAction

    /** The card's **Wave**: says the wave emote. */
    data object WaveAtPlayer : WorldAction

    /** The card's **Mute** / **Unmute** (this device only, kept per world). */
    data object ToggleMutePlayer : WorldAction

    /** The host's **Kick** / **Ban** on a card: asks first. */
    data class AskHostMove(val move: HostMove) : WorldAction

    /** The answer to the host's question: [confirm] does it. */
    data class AnswerHostMove(val confirm: Boolean) : WorldAction

    /** The menu's **Host screen** (the host): the route opens the hosting screen. */
    data object OpenHostScreen : WorldAction

    /** The route opened the hosting screen. */
    data object HostScreenOpened : WorldAction

    /** The leave sheet's **Leave**: hires the helpers ticked, goes away through the session, then the title. */
    data object ConfirmLeave : WorldAction

    /** While you were away's **Continue** (CTL-990). */
    data object CloseAwayCard : WorldAction

    /** The chat button or T (CTL-991): opens the tray, or closes it. */
    data object OpenChat : WorldAction

    /** The tray's close button, a tap on the dimmed world, or Back. */
    data object CloseChat : WorldAction

    /** A tray tile or chip (or desktop 1–5): sends [say] and closes the tray; **Selling…** opens its sheet instead. */
    data class Say(val say: ChatSay) : WorldAction

    /** Selling…: picks the good (item and quality) from the bag. */
    data class ChooseSellGood(val itemId: String, val quality: Quality) : WorldAction

    /** Selling…: the amount, kept between 1 and what the bag holds. */
    data class SetSellAmount(val quantity: Long) : WorldAction

    /** Selling…: the price a unit, kept in the board's band. */
    data class SetSellPrice(val price: Long) : WorldAction

    /** Selling…: **Also post it on the board** on or off. */
    data class SetSellAlsoPost(val alsoPost: Boolean) : WorldAction

    /** Selling…: **Say it**: says it, then posts the 1-day sell order when the toggle is on. */
    data object SaySelling : WorldAction

    /** Selling…: closes the sheet without saying anything. */
    data object CloseSelling : WorldAction

    /** The small log's tap: opens the chat log. */
    data object OpenChatLog : WorldAction

    data object CloseChatLog : WorldAction

    /** The chat log's **Find** on a Selling line ([lineId]): the board's Orders at that player's order. */
    data class FindChatOrder(val lineId: Long) : WorldAction
}

/**
 * Opens [slot] (again after process death), puts the player in the village and turns their walking into engine
 * time: one `Walk(1)` as they cross each [TILES_PER_WALK_MINUTE]th tile. Doors load the next map from [resources].
 * Sleep (the bed, or the house door from 18:00) ends the day: the repository runs the night and autosaves, the
 * night card shows its totals, and the player wakes at home.
 */
class WorldViewModel(
    private val slot: Int,
    private val game: GameRepository,
    private val resources: WorldResources,
    private val photos: PhotoRepository = NoPhotoFiles,
    /** This device's settings (CTL-954: the photo Mark); null stores nothing and keeps the Mark on. */
    private val settings: SettingsRepository? = null,
    /** Hosting (CTL-992: the host's Kick and Ban on a player's card); null hides them. */
    private val serverGames: ServerGames? = null,
) : ViewModel() {
    /** This device's settings now (CTL-992: muted players), the defaults without a repository. */
    private val deviceSettings: StateFlow<DeviceSettings> = settings?.settings ?: MutableStateFlow(DeviceSettings())

    private val local = MutableStateFlow(WorldUiState())
    private val maps = mutableMapOf<String, Pair<TiledMap, CollisionGrid>>()

    /** Each map as read from its file, and each (map, house step) as shown ([load]). */
    private val parsedMaps = mutableMapOf<String, TiledMap>()
    private val houseSteps = mutableMapOf<Pair<String, Int>, Pair<TiledMap, CollisionGrid>>()

    /** Your house as last furnished ([load]): the map and layout it was built for, and the map and its grid. */
    private var furnished: Pair<Triple<String, List<Placement>, Boolean>, Pair<TiledMap, CollisionGrid>>? = null

    /** The last ambient life built (CTL-879): it only changes with the hour, the day, the weather or the map. */
    private var ambientMemo: Pair<List<Any?>, AmbientLife?>? = null

    private fun ambientFor(
        map: TiledMap,
        seed: Int,
        day: Int,
        clock: Clock,
        weather: Weather,
        storm: StormStrength?,
        inCave: Boolean,
    ): AmbientLife? {
        val key = listOf(map, seed, day, clock.hour, clock.isAfterMidnight, weather, storm, inCave)
        ambientMemo?.takeIf { it.first == key }?.let { return it.second }
        val grid = maps[map.id]?.takeIf { it.first === map }?.second ?: CollisionGrid.of(map)
        return ambientLife(map, grid, seed, day, clock, weather, storm, inCave).also { ambientMemo = key to it }
    }

    private val pickerPlot = MutableStateFlow<Int?>(null)
    private val shop = MutableStateFlow<ShopVisit?>(null)
    private val stallVisit = MutableStateFlow<StallVisit?>(null)
    private val bagVisit = MutableStateFlow<BagVisit?>(null)
    private val paused = MutableStateFlow<Paused?>(null)

    /** The atlas's creator and looks, read when the first retirement needs them (CTL-974). */
    private var creatorData: CreatorData? = null

    /** The neighbour whose talk box is open, by player id (CTL-877). */
    private val neighbourTalking = MutableStateFlow<String?>(null)

    /** The village as the neighbours walk it, kept for the village map it was built from. */
    private var neighbourPlaces: NeighbourPlaces? = null

    /** The phone's screen, null while it is closed (CTL-819). */
    private val phoneScreen = MutableStateFlow<PhoneScreen?>(null)

    /** The first-find card's timer (CTL-946). */
    private var firstFindJob: kotlinx.coroutines.Job? = null

    /** The day whose Village Daily was opened (CTL-819): unread while it isn't today. Not saved. */
    private val paperRead = MutableStateFlow<Int?>(null)

    /** Decorate mode (CTL-856): open, and the piece in hand. Null while it is closed. */
    private val decorating = MutableStateFlow<Decorating?>(null)

    /** The Decorate view last built: for the layout and the piece in hand it was built for. */
    private var decorateCache: Pair<Pair<Furnishings, Held?>, DecorateUi>? = null

    /** The meal waiting for [WorldUiState.mealConfirm]'s answer. */
    private var pendingMeal: Action? = null
    private var tilesWalked = 0

    /** The kinds whose first ride has toasted (CTL-1006: one toast a kind; VM memory, not saved). */
    private val rideToasted = mutableSetOf<VehicleKind>()
    private var arrivals = 0
    private var feedbacks = 0
    private var casts = 0
    private var reactions = 0
    private var emotes = 0
    private var scenes = 0

    /** The talk box to come back to once the proposal scene is over (CTL-904). */
    private var proposalVisit: ShopVisit? = null
    private var shifts = 0

    /** Where the last catch was landed: Cast again casts there. */
    private var lastSpot: FishingSpot? = null

    /** The player as this day started (opened, or the morning after a night): the summary's XP and regulars. */
    private var dayStart: Player? = null

    /** The day the "bed by 02:00" toast was shown (D-206): once a day. */
    private var bedWarned = 0

    /** The day the festival's noon toast was shown (CTL-868): once a day. */
    private var festivalToasted = 0

    /** The day the typhoon eve's vehicle toast was shown (CTL-1007): once a day. */
    private var stormToasted = 0

    /** The rides the player drove by day (CTL-1009): the night summary's "Tricycle rides · 9"; the last days only. */
    private val ridesByDay = mutableMapOf<Int, Int>()

    /** The jeepney trips driven each day (CTL-1015), for the night's lines. */
    private val jeepneyByDay = mutableMapOf<Int, JeepneyDay>()

    /** CTL-1016: the hauls' pay delivered each day (the night's Deliveries line), and the boundaries between players. */
    private val haulPayByDay = mutableMapOf<Int, Long>()
    private val boundaryByDay = mutableMapOf<Int, List<BoundaryPart>>()

    /** The day the player was last seen in the terminal line (CTL-1009): leaving it that day toasts. */
    private var inLineOn = 0

    /** The festival dress the village and the cooperative were last built with ([load]); null: undressed. */
    private var dressed: FestivalDress? = null

    /** Each map's festival step as shown (map, house step, dress): built once. */
    private val dressedSteps = mutableMapOf<Triple<String, Int, FestivalDress?>, Pair<TiledMap, CollisionGrid>>()

    /** The mini-game's runs so far: each restarts the Compose state. */
    private var plays = 0

    /** True once the first-season gift was asked for (CTL-607): it is claimed once. */
    private var gifting = false

    /** The bars in Ramon's furnace as last seen today (D-1104): the morning card says they are in the bag. */
    private var furnace: Map<String, Long> = emptyMap()

    /** Last night's missed loan payment (CTL-827): the Bank app's red card on that morning. Not saved. */
    private var missedPayment: MissedPayment? = null

    /** The (day, tool) pairs whose worn-tool toast was shown: once a day per tool (D-401). */
    private val wornToasted = mutableSetOf<Pair<Int, Tool>>()

    val state: StateFlow<WorldUiState> = combine(
        game.game,
        local,
        pickerPlot,
        shop,
        combine(
            stallVisit,
            bagVisit,
            paused,
            phoneScreen,
            combine(paperRead, decorating, neighbourTalking, deviceSettings, ::Reads),
            ::Side,
        ),
    ) { running, ui, picker, visit, (atStall, bag, menu, phoneAt, readAndDecor) ->
        val (read, decor, talkingTo, device) = readAndDecor
        if (running == null || running.slot != slot) return@combine ui
        val player = running.player
        val world = running.state
        val hotbar = hotbarOf(world, player)
        val everyone = neighboursNow(running, ui.map)
        val drawn = everyone.filter { it.at != null }
        val folk = villagersNow(running, ui.map)
        val grid = ui.map?.let { m -> maps[m.id]?.takeIf { it.first === m }?.second ?: CollisionGrid.of(m) }
        val homePet = ui.map?.let { m -> grid?.let { player.homePet(m, it, world.date.day) } }
        val homeChildren = ui.map?.let { m ->
            grid?.let { player.homeChildren(m, it, world.date, homePet?.tile, world.tunables.family) }
        }
            .orEmpty()
        // The cards that wait for the night's cards and the morning card to go (CTL-908, CTL-917).
        val cardsAway = ui.map != null && ui.night == null && ui.contestResults == null &&
            ui.photoContestResults == null && ui.fairResults == null && ui.hearing == null &&
            ui.electionResults == null && ui.setComplete.isEmpty() && ui.townLevelUp == null && ui.landfall == null &&
            ui.morning == null && !player.mustChooseWake &&
            player.bedtime == null &&
            menu == null &&
            ui.heartScene == null && ui.caveIn == null && player.mining.floor == null
        val stray = if (cardsAway) strayCard(player, ui.strayView, world.date.day) else null
        val arrival = if (cardsAway && stray == null) {
            player.arrivalFor(ui.arrivalView, world.date) { player.cribBoxed(it, ui.arrivalView) }
        } else {
            null
        }
        // CTL-972: the young adult's choice, after the stray's and the arrival's cards.
        val future = if (cardsAway && stray == null && arrival == null) {
            player.futureChoiceFor(ui.futureView, world.date)
        } else {
            null
        }
        val reach = if (player.mining.floor != null && ui.map != null) {
            world.caveVerb(player)
        } else if (ui.map != null && ui.tile != null) {
            target(running, ui.map, ui.tile, ui.facing, hotbar[ui.held].tool, drawn, folk, homePet, homeChildren)
        } else {
            null
        }
        // CTL-933 / CTL-935: Projects and the Fund board sit above the desk's context button while nothing else is open.
        val atChiefDesk = cardsAway && stray == null && arrival == null && future == null && ui.lateSleep == null &&
            ui.shift == null && visit == null && decor == null && !ui.projectsOpen && ui.fundBoardView == null &&
            !ui.townBoardOpen && ui.licenseView == null && !ui.franchiseOpen && !ui.routeFranchiseOpen &&
            !ui.tradesOpen && ui.officesView == null && ui.chiefDeskView == null && ui.quarrySheet == null &&
            reach?.interactable?.kind == CHIEF_DESK
        val server = running.server
        val sleeping = if (server != null && ui.night == null && !player.mustChooseWake &&
            (player.bedtime != null || ui.sleepHeld)
        ) {
            SleepingUi(sleepingRows(running), ui.timer)
        } else {
            null
        }
        val others = otherPlayersOn(running, ui.map)
        // CTL-992: the players this device muted in this world; their bubbles and lines stay hidden here.
        val muted = server?.let { device.mutedIn(it.worldId) }.orEmpty()
        // Chat (CTL-991): the button while up on a server, no night card or choice in the way.
        val canChat =
            server != null && sleeping == null && ui.night == null && ui.wake == null && !player.mustChooseWake
        ui.copy(
            otherPlayers = others,
            chat = chatUi(running, ui.chatView, canChat, others, muted),
            playerCard = ui.playerCardView?.takeIf { server != null }
                ?.let { playerCard(running, it, muted, serverGames != null) },
            sleeping = sleeping,
            timerChip = ui.timer.takeIf { server != null && sleeping == null && player.bedtime == null },
            connectionLost = (server?.connection as? Connection.Lost)?.let { connectionLostLine(it.attempt) },
            cantReach = server?.takeIf { it.connection == Connection.GaveUp }?.let { CantReachUi(it.hostName) },
            photo = ui.photo?.let { photo -> photo.copy(album = photo.album?.resolved(world, player)) },
            homePet = homePet,
            homeChildren = homeChildren,
            // CTL-955: the framed photos on your house's wall, none anywhere else.
            homeFrames = if (ui.map?.id == player.furniture.room.map) player.furniture.hungFrames() else emptyList(),
            petCare = ui.petCareView?.let { world.petCareSheet(player, it) },
            stray = stray,
            childArrival = arrival,
            futureChoice = future,
            startFamily = if (cardsAway && ui.startFamilyOpen) world.startFamilyUi(player) else null,
            retire = ui.retireView.childId?.takeIf { cardsAway }?.let { world.retireCardUi(player, it) },
            lookSheet = ui.retireView.look?.let { edit -> lookSheetUi(player, creatorData?.creator.orEmpty(), edit) },
            newGeneration = if (ui.retireView.newGeneration) newGenerationUi(player, running.look) else null,
            sickCard = if (cardsAway && ui.sickOpen) world.sickCard(player) else null,
            scorchedCard = if (cardsAway && ui.scorchedOpen) world.scorchedCard(player) else null,
            projectsButton = atChiefDesk,
            fundBoardButton = atChiefDesk,
            townBoardButton = atChiefDesk,
            chiefDeskLabel = chiefDeskTitle(world.townLevel),
            townBoard = if (ui.townBoardOpen) world.townBoard(player, running.villageName, ui.townBoardView) else null,
            // CTL-955: Look at the winning photo, at the records shelf, while one hangs (Fund stays the context button).
            hallPhotoButton = cardsAway && stray == null && arrival == null && future == null && ui.lateSleep == null &&
                ui.shift == null && visit == null && decor == null && ui.photo == null && ui.orePlace == null &&
                !ui.hallPhotoOpen && world.hallPhoto != null && reach?.interactable?.kind == FUND,
            hallPhotoCard = if (ui.hallPhotoOpen) world.hallPhotoCard(player) else null,
            officesButton = atChiefDesk,
            chiefDeskButton = atChiefDesk && world.isPlayerChief(player),
            licenseButton = atChiefDesk && world.licenseTestOffered(player) != null,
            licenseProfessional = world.licenseTestOffered(player) == true,
            licenseTest = ui.licenseView?.let { world.licenseTestUi(player, it) },
            tradesButton = atChiefDesk && !player.isTradesCertified,
            tradesCourse = if (ui.tradesOpen) world.tradesCourseUi(player) else null,
            workbench = if (ui.workbenchOpen) world.workbenchUi(player) else null,
            franchiseButton = atChiefDesk && player.franchise == null,
            franchiseCard = if (ui.franchiseOpen) world.franchiseCard(player) else null,
            routeFranchiseButton = atChiefDesk && world.routeFranchiseOffered(player),
            routeFranchiseCard = if (ui.routeFranchiseOpen) world.routeFranchiseCard(player) else null,
            jeepneyTrip = ui.jeepneyTripHour?.let { world.jeepneyTripCard(it) },
            // CTL-1009: the first passenger offered to you, once the cards are away and nothing else is open.
            passengerCard = if (cardsAway && stray == null && arrival == null && future == null &&
                ui.lateSleep == null && ui.shift == null && visit == null && decor == null && ui.pause == null
            ) {
                world.passengerCard(player, ui.driving)
            } else {
                null
            },
            breakdown = if (cardsAway && stray == null && arrival == null && future == null) {
                world.breakdownCard(player, ui.brokeDownKinds, server != null)
            } else {
                null
            },
            chiefDesk = ui.chiefDeskView?.let { world.chiefDesk(player, it) },
            fundBoard = ui.fundBoardView?.let { world.fundBoard(player, it) },
            offices = ui.officesView?.let { world.officesSheet(player, it) },
            familyButton =
                cardsAway && !ui.startFamilyOpen && ui.retireView == RetireView() && stray == null && arrival == null &&
                    future == null &&
                    ui.lateSleep == null && ui.shift == null && visit == null && decor == null &&
                    player.familyButtonShown(ui.map, reach, world.date),
            loading = ui.map == null && ui.error == null,
            hud = hudOf(running),
            hotbar = hotbar,
            plots = ui.map?.let { plotsOn(it, player) }.orEmpty(),
            inReach = reach,
            seedPicker = picker?.takeIf { player.plots.getOrNull(it) == Plot.Empty }
                ?.let { seedPicker(running.state, player, it) },
            wake = if (player.mustChooseWake) wakeOf(running) else null,
            clerks = ui.map?.let { world.clerksOn(it, player.clock, folk) }.orEmpty(),
            neighbours = drawn,
            neighbourTalk = talkingTo?.let { id -> everyone.firstOrNull { it.playerId == id } }
                ?.let { world.neighbourTalkUi(it) },
            talk = visit?.takeIf { it.talking }
                ?.let {
                    world.talkUi(
                        player,
                        it.villagerId,
                        it.counter,
                        it.reaction,
                        it.done,
                        it.spent,
                        it.askLine,
                        pitching = it.pitch,
                        newGeneration = it.newGeneration,
                    )
                },
            storyBuilder = visit?.takeIf { it.talking }?.story?.let { world.storyBuilder(player, it) },
            dateSheet = visit?.takeIf { it.talking }?.let { v ->
                v.date?.let { world.dateSheet(player, v.villagerId, it.place) }
            },
            weddingSheet = visit?.takeIf { it.talking }?.let { v ->
                v.wedding?.let { world.weddingSheet(player, it) }
            },
            choreSheet = visit?.takeIf { it.talking }?.let { v ->
                v.chore?.let { world.choreSheet(player, v.villagerId, it.chore, it.everyDay) }
            },
            teachSheet = visit?.takeIf { it.talking && it.teach }?.let { world.teachSheet(player, it.villagerId) },
            askOut = visit?.takeIf { it.talking && it.asking }?.let { world.askOutUi(it.villagerId) },
            propose = visit?.takeIf { it.talking && it.proposing }?.let { world.proposeUi(it.villagerId) },
            gift = visit?.takeIf { it.talking }?.let { v ->
                v.gift?.let { world.giftPicker(player, v.villagerId, it.tab, it.selected) }
            },
            market = visit?.takeIf { !it.talking && it.counter == Counter.WHOLESALE_MARKET }
                ?.let { world.marketSheet(player, it.marketTab, it.selected, it.quantity) },
            store = visit?.takeIf { !it.talking && it.counter == Counter.HARDWARE_STORE }
                ?.let { world.storeSheet(player, it.storeTab, it.endingLease, it.leaseBoundary, ui.materialAmounts) },
            stall = atStall?.let { world.stallSheet(player, it.selected, it.quantity, it.tier) },
            haggle = player.haggle?.let { world.haggleUi(player, it) },
            eatery = visit?.takeIf { !it.talking && it.counter == Counter.EATERY }
                ?.let { world.eaterySheet(player, it.selected) },
            coop = visit?.takeIf { !it.talking && it.counter == Counter.COOP_ANIMALS }
                ?.let { world.coopSheet(player, it.coopTab, it.quantity, it.treatQuantity, it.pantryQuantities) },
            bank = visit?.takeIf { !it.talking && it.counter == Counter.COOP_BANK }
                ?.let { world.bankSheet(player, it.bankTab, it.quantity) },
            phone = when (phoneAt) {
                PhoneScreen.Home -> PhoneSheet.Home(
                    world.phoneHome(
                        player,
                        unread = read != world.date.day,
                        guideUnread = running.guideUnread(),
                        bookUnread = player.bookUnread(running.tutorial.bookSeenDay, ui.bookFresh),
                        cameraPhoto = ui.cameraPhoto?.takeIf { p -> player.album.any { it.id == p.id } },
                    ),
                )

                PhoneScreen.Paper -> PhoneSheet.Paper(
                    world.villageDaily().copy(readerPhoto = world.readerPhotoUi(player, ui.photoFiles)),
                )

                is PhoneScreen.Map -> maps[VILLAGE]?.let { (village, grid) ->
                    val you = youOnVillage(village, ui.map, ui.tile)
                    val region = if (phoneAt.tab == MapTab.Region) {
                        world.regionMap(
                            player,
                            regionOf(ui.map?.id),
                            phoneAt.region,
                            running.server?.spots.orEmpty().mapValues { it.value.map },
                        )
                    } else {
                        null
                    }
                    PhoneSheet.MapApp(
                        world.phoneMap(player, village, grid, you, phoneAt.selected) { place ->
                            villagePlaces()?.placeTile(place)
                        }.let { map ->
                            // CTL-1016: the haul's from and to places are marked like a taken fix's spot.
                            val hauls = world.haulMarks(player, village) { villagePlaces()?.placeTile(it) }
                            // CTL-1020: and the place of a taken repair request.
                            val repairs = world.repairMarks(player, village) { villagePlaces()?.placeTile(it) }
                            map.copy(tab = phoneAt.tab, region = region, fixMarks = map.fixMarks + hauls + repairs)
                        },
                    )
                }

                is PhoneScreen.Calendar ->
                    PhoneSheet.CalendarApp(world.phoneCalendar(player, phoneAt.page, phoneAt.selected))

                is PhoneScreen.Market ->
                    PhoneSheet.MarketApp(world.phoneMarket(player, phoneAt.tab, phoneAt.selected))

                PhoneScreen.Bank ->
                    PhoneSheet.BankApp(world.phoneBank(player, missedPayment, running.tutorial.fundBoardSeen))

                // CTL-943: the phone's copy of the board is read only, with no Note it.
                is PhoneScreen.FundBoard -> PhoneSheet.FundBoardApp(
                    world.fundBoard(player, phoneAt.view).let { it.copy(open = it.open?.copy(noteIt = null)) },
                )

                is PhoneScreen.Notebook ->
                    world.phoneNotebook(player, phoneAt.tab)?.let { PhoneSheet.NotebookApp(it) }

                is PhoneScreen.Guide -> PhoneSheet.GuideApp(phoneGuide(running, phoneAt.open))

                is PhoneScreen.Collection -> PhoneSheet.CollectionApp(world.phoneBook(player, phoneAt.view))

                is PhoneScreen.Messages ->
                    PhoneSheet.MessagesApp(
                        phoneMessages(
                            player,
                            phoneAt.open,
                            world.councilVoteCard(player),
                            world.recallCard(player),
                        ) { id -> world.players.firstOrNull { it.id == id }?.name },
                    )

                is PhoneScreen.People -> PhoneSheet.PeopleApp(world.phonePeople(player, phoneAt.tab, phoneAt.open))

                null -> null
            },
            // CTL-940: a council vote card not voted yet glows the phone too.
            phoneGlow = read != world.date.day || world.councilVoteWaiting(player) || world.recallVoteWaiting(player),
            bag = bag?.let { world.bagSheet(player, it.selected, it.quality).copy(tab = it.tab) },
            skills = bag?.takeIf { it.tab == BagTab.Skills }?.let { world.skillsPanel(player, it.skill) },
            vehicle = bag?.takeIf { it.tab == BagTab.Vehicle }
                ?.let { world.vehiclePanel(player, indoors = ui.map?.id !in OUTDOOR_MAPS) },
            look = running.look,
            // A tip waits for the night cards and the pass-out choice to go (D-604 comes first).
            tip = if (ui.map == null || ui.night != null || ui.contestResults != null ||
                ui.photoContestResults != null || ui.fairResults != null || ui.electionResults != null ||
                ui.hearing != null ||
                ui.setComplete.isNotEmpty() || ui.townLevelUp != null || ui.landfall != null || ui.morning != null ||
                player.mustChooseWake
            ) {
                null
            } else {
                tipFor(running)
            },
            // CTL-946: the first-find card never shows over a night card.
            firstFind = ui.firstFind?.takeIf {
                ui.night == null && ui.contestResults == null && ui.photoContestResults == null &&
                    ui.fairResults == null && ui.electionResults == null && ui.hearing == null &&
                    ui.setComplete.isEmpty() && ui.townLevelUp == null && ui.landfall == null && ui.morning == null
            },
            goals = goalsFor(running),
            today = todayFor(running),
            traps = if (ui.trapsOpen) world.trapsSheet(player) else null,
            quarry = if (ui.map?.id == QUARRY_MAP) world.quarryChips(player) else null,
            rocks = ui.map?.takeIf { it.id == QUARRY_MAP }?.let { rockSprites(it, player) }.orEmpty(),
            travel = world.travelSheet(player).takeIf { ui.quarrySheet == QuarrySheet.Travel },
            pass = world.passSheet(player).takeIf { ui.quarrySheet == QuarrySheet.Pass },
            cart = world.cartSheet(player).takeIf { ui.quarrySheet == QuarrySheet.Cart },
            cave = world.caveUi(player),
            caveMouth = world.caveMouthSheet(player).takeIf { ui.quarrySheet == QuarrySheet.Cave },
            caveIn = world.caveInUi(player),
            smelt = world.smeltSheet(player, ui.forgeTab).takeIf { ui.orePlace == OrePlace.Blacksmith },
            cook = ui.cookBatches?.let { world.cookSheet(player, it) },
            storage = ui.storageView?.let { world.storageSheet(player, it) },
            foodCart = ui.foodCartView?.let { world.foodCartSheet(player, it) },
            festivalStall = ui.festivalStallView?.let { world.festivalStallSheet(player, it) },
            festivalVendors = ui.map?.let { world.festivalVendors(it) }.orEmpty(),
            jeweler = ui.jewelerView?.let { world.jewelerSheet(player, it) },
            hallOfFame = ui.hallOfFameView?.let { world.hallOfFameSheet(player, it) },
            jewelerAt = ui.map?.let { jewelerFeet(it) },
            junkshop = world.junkshopSheet(player).takeIf { ui.orePlace == OrePlace.Junkshop },
            fund = world.fundSheet(player, ui.fundTab, ui.donateAmount).takeIf { ui.orePlace == OrePlace.Fund },
            projects = world.projectSheet(player).takeIf { ui.projectsOpen },
            jobs = if (ui.jobsOpen) {
                world.jobsBoard(player).copy(
                    tab = ui.jobsTab,
                    requests = world.requestsView(player, ui.requestFilter, ui.deliveriesFit),
                )
            } else {
                null
            },
            requestMarks = world.requestMarks(player),
            fixSpots = world.fixSpotsShown(),
            board = ui.boardView?.let { world.boardSheet(player, it) },
            contest = ui.contestView?.let { view ->
                world.contestSheet(player.id, view.chosen, view.play)
                    ?.withPhotoTab(world, player.id, view, ui.photoFiles)
            },
            pause = menu?.let {
                PauseMenu(
                    saved = savedLine(running.saved),
                    controls = it.controls,
                    controlsFromMenu = it.fromMenu,
                    saving = it.saving,
                    // CTL-990: a guest leaves with helpers; the host has Stop hosting on the hosting screen.
                    leaveGame = server != null && !server.youAreHost,
                    leave = it.leave?.let { choice -> world.leaveSheet(player, running.villageName, choice) },
                    playersButton = server != null,
                    players = if (it.players && server != null) {
                        playersUi(running, ui.map?.id, ui.tile, maps[VILLAGE]?.first, everyone, muted)
                    } else {
                        null
                    },
                )
            },
            awayCard = server?.awayNights?.let { awayCard(it, world) },
            animals = ui.animalsPlace?.takeIf { player.role == Role.BUTCHER }?.let { world.animalsSheet(player, it) },
            decorate = decor?.let { decorateView(player.furniture, it.held) },
            canDecorate = decor == null && ui.map?.id == player.furniture.room.map && ui.night == null &&
                ui.wake == null && ui.landfall == null && ui.shift == null && ui.talk == null && talkingTo == null &&
                visit == null && ui.cookBatches == null && !ui.workbenchOpen && ui.storageView == null &&
                ui.foodCartView == null &&
                ui.festivalStallView == null && ui.jewelerView == null && ui.hallOfFameView == null &&
                ui.petCareView == null && !ui.startFamilyOpen &&
                atStall == null && bag == null && phoneAt == null && picker == null && menu == null &&
                ui.takeDown == null && ui.mealConfirm == null && !ui.skipConfirm && !ui.goalsOpen,
            fx = ui.map?.let {
                weatherFx(
                    mapId = it.id,
                    rain = world.weather == Weather.RAIN,
                    storm = world.stormToday?.strength,
                    day = world.date.day,
                    inCave = player.mining.floor != null,
                )
            },
            ambient = ui.map?.let {
                ambientFor(
                    it,
                    world.worldSeed,
                    world.date.day,
                    player.clock,
                    world.weather,
                    world.stormToday?.strength,
                    player.mining.floor != null,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorldUiState())

    init {
        viewModelScope.launch {
            when (val result = game.open(slot)) {
                is OpenResult.Opened -> {
                    if (result.recovered) {
                        toast(
                            "Your last save was damaged; the one before it loaded.",
                            ToastType.Warning,
                        )
                    }
                    dayStart = game.game.value?.player
                    arrive(VILLAGE, VILLAGE_START)
                }

                OpenResult.Empty -> local.update { it.copy(loading = false, error = "Slot $slot is empty.") }

                is OpenResult.Failed -> local.update { it.copy(loading = false, error = result.reason) }
            }
        }
        viewModelScope.launch {
            game.nights.collect { night ->
                // The night is sent once; the morning it left may be published just before or just after.
                val morning = game.game.first { it != null && it.state.date > night.night } ?: return@collect
                val start = dayStart ?: morning.player
                val bars = furnace
                val eggs = morning.player.tally.eggsCollected - start.tally.eggsCollected
                // A missed loan payment (CTL-812): the score fell, or the loan now carries a miss it didn't.
                val due = night.players.firstOrNull { p -> p.playerId == morning.player.id }?.loanPayment ?: 0L
                val missed = morning.player.creditScore < start.creditScore ||
                    (morning.player.loan?.missedAny == true && start.loan?.missedAny != true)
                furnace = emptyMap()
                missedPayment = if (missed && due > 0) {
                    MissedPayment(morning.state.date.day, due, start.creditScore)
                } else {
                    null
                }
                dayStart = morning.player
                decorating.value = null
                local.update {
                    it.copy(
                        shift = null,
                        sleepHeld = false,
                        night = nightSheet(
                            night,
                            start,
                            morning,
                            ridesByDay[night.night.day] ?: 0,
                            jeepneyByDay[night.night.day],
                            haulPayByDay[night.night.day] ?: 0L,
                            boundaryByDay[night.night.day].orEmpty(),
                        ),
                        // One card per landfall: the night that brought it is sent once (CTL-813).
                        landfall = night.landfall?.let { storm ->
                            landfallCard(
                                storm,
                                morning,
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                    ?.vehicleDamage.orEmpty(),
                            )
                        },
                        // The vehicles that broke down overnight (CTL-1007): the card follows the morning card.
                        brokeDownKinds = night.players.firstOrNull { p -> p.playerId == morning.player.id }
                            ?.vehiclesBroke.orEmpty(),
                        // The festival's results (CTL-868), when the player was in the ranking.
                        contestResults = night.contest?.let { contestResultsCard(it, morning.player.id) },
                        // The photo contest's results (CTL-955), after the main contest's.
                        photoContestResults = night.photoContest?.let {
                            photoContestResultsCard(it, morning.player.id)
                        },
                        // The regional fair's results (CTL-999), for every human, after the contests' results.
                        fairResults = night.fair?.takeIf { morning.player.human }?.let { fair ->
                            val plaque = night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                ?.plaques.orEmpty().contains(Plaque.REGIONAL_FAIR)
                            morning.state.fairResultsCard(fair, morning.player, morning.villageName, plaque)
                        },
                        contestView = null,
                        // The election's results (CTL-937), for a human in a world that held one.
                        electionResults = night.election?.takeIf { morning.player.human }
                            ?.let { electionResultsCard(morning.state, it, morning.player) },
                        // The sets completed on the day that ended (CTL-946), after the results, before the landfall.
                        setComplete = morning.player.setsComplete
                            .filterValues { day -> day == night.night.day }.keys
                            .map { set -> setCompleteUi(set, morning.state.tunables.collection) },
                        // The level reached on the night that ended (CTL-996), after the set-complete cards.
                        townLevelUp = night.townLevelUp?.takeIf { morning.player.human }
                            ?.let { level -> morning.state.townLevelUpCard(level, morning.player) },
                        // The hearing of your own scandal (CTL-961): the scene starts when the cards before it are away.
                        hearing = hearingFor(night.hearing, morning.player),
                        officesView = null,
                        chiefDeskView = null,
                        // The morning a scandal story runs (CTL-961): the hearing is tonight.
                        hearingToast = if (morning.player.human && morning.state.scandalStoryRunsToday()) {
                            ToastMessage(HEARING_TONIGHT, ToastType.Info)
                        } else {
                            null
                        },
                        // A building closed overnight for want of upkeep (CTL-1031): a warning once the cards are away.
                        closureToast = morning.state.closureToastLine(night)?.takeIf { morning.player.human }
                            ?.let { ToastMessage(it, ToastType.Warning) },
                        // The council's vote (CTL-939): its toast waits for the cards to go.
                        // CTL-948: a recall's result the same way, when no council vote took the slot.
                        councilToast = night.councilVote?.takeIf { morning.player.human }?.let { vote ->
                            ToastMessage(
                                councilResultToast(vote, night.night, morning.state.treasurerOf(vote.change)),
                                if (vote.passed) ToastType.Positive else ToastType.Info,
                            )
                        } ?: night.recall?.takeIf { morning.player.human }?.let { result ->
                            ToastMessage(morning.state.recallResultToast(result), ToastType.Info)
                        },
                        morning = morningCard(night, morning).withBars(bars).withEggs(eggs)
                            .withMissedPayment(if (missed) due else 0, morning.player.creditScore)
                            // An upgrade bought yesterday: the builders finished overnight (CTL-828, D-804).
                            .withHouseBuilt(morning.player.houseLevel > start.houseLevel)
                            // The house grew and some pieces didn't fit: they went back in the box (CTL-856).
                            .withFurnitureBoxed(
                                night.players.any { p -> p.playerId == morning.player.id && p.furnitureBoxed },
                            )
                            // A request taken and not done by its day: the requester found it elsewhere (CTL-866).
                            .withExpiredRequests(morning.player, morning.state.date.day)
                            // What the pet found, or that it stays with Grandma Pilar (CTL-908).
                            .withPet(morning.player, morning.state.date)
                            // The spouse's chore at 06:00 (CTL-906): what they did, or what lacked.
                            .withChore(morning.player, morning.state.date)
                            // The night's theft, cold and kitchen fire, before the chore's line (CTL-960, CTL-966).
                            .withIncidents(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }?.theft,
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }?.sick,
                                morning.state.tunables.drama,
                                fire = night.players.any { p -> p.playerId == morning.player.id && p.fire },
                                // The Town reached last night: the police patrol now (CTL-1033), once, with the card.
                                police = night.townLevelUp == TownLevel.TOWN && morning.player.human,
                            )
                            // The spouse married yesterday moved in overnight (CTL-904, D-1303).
                            .withMovedIn(
                                morning.player.spouse?.villagerId?.takeIf {
                                    night.players.any { p -> p.playerId == morning.player.id && p.spouseMovedIn }
                                },
                            )
                            // A stray waits at the door (CTL-908): the first line, the card follows the morning card.
                            .withStray(morning.player)
                            // The child who came home, and any stage change: first of all (CTL-917).
                            .withFamily(morning.player, morning.state.date)
                            // A moved-out child's letter on a season's first morning (CTL-972).
                            .withLetters(morning.player, morning.state.date)
                            // A story of yours runs in today's paper (CTL-943).
                            .withStory(morning.state, morning.player)
                            // A town project finished last night (CTL-933): first of all.
                            .withProjectFinished(morning.state, night.projectFinished)
                            // A plaque earned last night: the Hall of Fame's line, first of all (CTL-949).
                            .withPlaques(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                    ?.let { p ->
                                        // The Tycoon's rank line names its plaque (CTL-994).
                                        if (p.rankUp == Rank.VILLAGE_TYCOON) p.plaques - Plaque.TYCOON else p.plaques
                                    }.orEmpty(),
                            )
                            // A rank by net worth reached last night (CTL-994): first of all.
                            .withRankUp(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }?.rankUp,
                                morning.state.tunables,
                            )
                            // The Saturday paper printed your photo (CTL-955).
                            .withReaderPhoto(night.readerPhoto, morning.player.id)
                            // A framed photo came into the furniture box (CTL-955).
                            .withFrameArrived(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                    ?.framesArrived.orEmpty().isNotEmpty(),
                            )
                            // A vehicle broke down overnight (CTL-1007): the first line of all.
                            .withBreakdowns(
                                morning.player,
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                    ?.vehiclesBroke.orEmpty(),
                            )
                            // A Town vehicle came from the City overnight (CTL-1015).
                            .withVehicleArrived(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }?.vehicleArrived,
                            ),
                        arrivalView = it.arrivalView.copy(
                            cribBoxed = it.arrivalView.cribBoxed + listOfNotNull(
                                night.players.firstOrNull { p -> p.playerId == morning.player.id }
                                    ?.let { p -> p.childArrived?.let { id -> id to p.cribBoxed } },
                            ),
                        ),
                    )
                }
                arrive(homeMap(morning.player), WAKE_SPAWN)
            }
        }
        viewModelScope.launch {
            // The council's result (CTL-939) shows once the night summary, the results and the morning card are away.
            local.collect { ui ->
                if (ui.hearing != null && ui.heartScene == null && ui.night == null && ui.contestResults == null &&
                    ui.photoContestResults == null && ui.fairResults == null && ui.electionResults == null &&
                    ui.setComplete.isEmpty() && ui.townLevelUp == null
                ) {
                    startHearing(ui.hearing)
                    return@collect
                }
                val cardsAway = ui.night == null && ui.contestResults == null && ui.photoContestResults == null &&
                    ui.fairResults == null && ui.electionResults == null && ui.hearing == null &&
                    ui.heartScene == null && ui.setComplete.isEmpty() && ui.townLevelUp == null &&
                    ui.landfall == null && ui.morning == null
                if (!cardsAway) return@collect
                val message = ui.councilToast
                if (message != null) {
                    local.update { it.copy(councilToast = null, toast = message) }
                    return@collect
                }
                // CTL-961: "Hearing tonight at the Hall." comes after the council's toast was shown and gone.
                val later = ui.hearingToast
                if (later != null) {
                    if (ui.toast == null) local.update { it.copy(hearingToast = null, toast = later) }
                    return@collect
                }
                // CTL-1031: the closure's warning after those.
                val closure = ui.closureToast ?: return@collect
                if (ui.toast == null) local.update { it.copy(closureToast = null, toast = closure) }
            }
        }
        viewModelScope.launch {
            // Every first-season goal met: Grandma Pilar's gift, once (CTL-607).
            game.game.collect { running ->
                val player = running?.player ?: return@collect
                val goals = player.goalProgress(running.state.tunables.goals)
                if (player.goalGiftClaimed || goals.isEmpty() || !goals.all { it.complete } || gifting) return@collect
                if (!player.inFirstSeason(running.state.date)) return@collect
                // Not while asleep or before the wake choice: the engine refuses then; the next state tries again.
                if (player.bedtime != null || player.mustChooseWake) return@collect
                gifting = true
                val gift = giftLabel(FirstSeasonGoals.giftFor(player, running.state.tunables.goals))
                if (game.act(Action.ClaimGoalGift)?.accepted == true) {
                    toast("Grandma Pilar: all three goals done! Here's $gift for you.", ToastType.Positive)
                } else {
                    gifting = false
                }
            }
        }
        viewModelScope.launch {
            // A finished goal of Today pays at once, one claim a state (CTL-880). The collector is sequential, so a
            // claim never overlaps another; the next goal is picked up from the state the claim made.
            game.game.collect { running ->
                val player = running?.player ?: return@collect
                if (player.role == null || player.isNeighbor) return@collect
                // Not while asleep, before the wake choice or over a cave-in warning: the engine refuses then.
                if (player.bedtime != null || player.mustChooseWake || player.mining.warning) return@collect
                val daily = running.state.dailyGoalsOf(player.id)
                val index = daily.goals.indexOfFirst { it.complete && !it.claimed }
                if (index < 0) return@collect
                if (game.act(Action.ClaimDailyGoal(index))?.accepted == true) {
                    val bonus = game.game.value?.state?.dailyGoalsOf(player.id)?.bonusClaimed == true &&
                        !daily.bonusClaimed
                    toast(dailyClaimToast(daily.goals[index], running.state.tunables.daily, bonus), ToastType.Positive)
                }
            }
        }
        viewModelScope.launch {
            // What Ramon smelts tonight, kept for the morning card (the night empties the furnace into the bag).
            game.game.collect { running ->
                running?.player?.mining?.smelting?.takeIf { it.isNotEmpty() }?.let { furnace = it }
            }
        }
        viewModelScope.launch {
            // Every new entry of the book (CTL-946), whatever put it there: the toast, the card, the tile's NEW.
            var known: Set<String>? = null
            game.game.collect { running ->
                val player = running?.player ?: return@collect
                val before = known
                known = player.book.keys
                booked(before, player, running.state.tunables)
            }
        }
        noonCollectors()
        sharedDayCollector()
        viewModelScope.launch {
            // At 01:30, once a day: bed by 02:00 or you pass out (D-206).
            game.game.collect { running ->
                val day = running?.state?.date?.day ?: return@collect
                if (running.player.clock >= BED_WARNING && bedWarned != day) {
                    bedWarned = day
                    toast("Bed by 02:00 or you pass out", ToastType.Warning)
                }
            }
        }
    }

    /**
     * The shared day (CTL-989): on a server, the join and leave toasts and the 2-minute warning from the diff of two
     * consecutive states (never the first), the host's timer as first seen, the memory that you went to bed, and the
     * host stopping the game under you.
     */
    private fun sharedDayCollector() {
        viewModelScope.launch {
            var before: RunningGame? = null
            var ended = false
            game.game.collect { running ->
                val server = running?.server
                if (running == null || running.slot != slot || server == null) {
                    before = null
                    local.update { ui ->
                        if (ui.timer != null || ui.sleepHeld) ui.copy(timer = null, sleepHeld = false) else ui
                    }
                    return@collect
                }
                val previous = before
                before = running
                val ends = server.timerEndsAt
                local.update { ui ->
                    ui.copy(
                        timer = when {
                            ends == null -> null
                            ui.timer?.endsAt == ends -> ui.timer
                            else -> TimerUi(ends, TIMER_WARNING_MILLIS, TimeSource.Monotonic.markNow())
                        },
                        sleepHeld = ui.sleepHeld || running.player.bedtime != null,
                    )
                }
                if (previous?.server != null) {
                    val (joined, left) = presenceChanges(previous, running)
                    joined.forEach { toast(joinedToast(it)) }
                    left.forEach { toast(leftToast(it)) }
                    if (previous.server?.timerEndsAt == null && ends != null && running.player.bedtime == null) {
                        toast(OTHERS_ASLEEP_TOAST, ToastType.Warning)
                    }
                }
                val connection = server.connection
                if (connection is Connection.HostStopped && !ended) {
                    ended = true
                    game.close()
                    local.update { it.copy(left = true, hostStopped = connection.hostName) }
                }
            }
        }
    }

    private fun noonCollectors() {
        viewModelScope.launch {
            // From 12:00 on a festival day, once: the festival has started (or the typhoon cancelled its contest).
            game.game.collect { running ->
                val state = running?.state ?: return@collect
                val festival = Calendar.festivalOn(state.date) ?: return@collect
                if (running.player.clock < state.tunables.contest.opens || festivalToasted == state.date.day) {
                    return@collect
                }
                festivalToasted = state.date.day
                if (state.contestCancelled()) {
                    toast(CONTEST_CANCELLED_TOAST, ToastType.Warning)
                } else {
                    toast(festivalStartedToast(festival), ToastType.Info)
                }
            }
        }
        viewModelScope.launch {
            // CTL-1009: the rides driven each day (for the night's lines), and a toast on leaving the terminal line.
            game.game.collect { running ->
                val state = running?.state ?: return@collect
                val day = state.date.day
                ridesByDay[day] = state.terminal.done.count { it.value == running.playerId }
                ridesByDay.keys.removeAll { it < day - 2 }
                // CTL-1015: the jeepney trips driven today (the night's driver adds his after the day has turned).
                jeepneyByDay[day] = state.jeepneyDay(running.player)
                jeepneyByDay.keys.removeAll { it < day - 2 }
                // CTL-1016: tonight's boundaries by player, from the leases as they stand in the evening.
                boundaryByDay[day] = state.boundaryParts(running.player)
                boundaryByDay.keys.removeAll { it < day - 2 }
                val inLine = running.playerId in state.terminal.line
                if (!inLine && inLineOn == day && running.player.bedtime == null) toast(LEFT_LINE, ToastType.Info)
                inLineOn = if (inLine) day else 0
                if (!inLine && local.value.driving != null) local.update { it.copy(driving = null) }
            }
        }
        viewModelScope.launch {
            // From 18:00 on a typhoon's eve, once: park the vehicle at home (CTL-1007; the notice came this morning).
            game.game.collect { running ->
                val state = running?.state ?: return@collect
                val player = running.player
                if (player.clock < STORM_EVENING_TOAST || stormToasted == state.date.day) return@collect
                val notice = player.inbox.lastOrNull { it.kind == NoticeKind.VEHICLE_STORM && it.day == state.date.day }
                    ?: return@collect
                stormToasted = state.date.day
                toast(player.stormNoticeText(notice), ToastType.Warning)
            }
        }
        viewModelScope.launch {
            // The plaza (and the cooperative) change as the clock passes 12:00 and back the next morning.
            game.game.collect { running ->
                running ?: return@collect
                val dress = dressNow(running)
                val shown = local.value.map ?: return@collect
                if (dress == dressed || parsedMaps[shown.id]?.hasFestival != true) return@collect
                val loaded = load(shown.id) ?: return@collect
                local.update { ui -> if (ui.map?.id == loaded.first.id) ui.copy(map = loaded.first) else ui }
            }
        }
        viewModelScope.launch {
            // Your house's kitchen counter is tinted while scorched (CTL-966): redrawn when a fire or a repair changes it.
            game.game.collect { running ->
                running ?: return@collect
                val shown = local.value.map ?: return@collect
                val built = furnished?.first ?: return@collect
                if (built.first != shown.id || built.third == (running.player.scorched != null)) return@collect
                val loaded = load(shown.id) ?: return@collect
                local.update { ui -> if (ui.map?.id == loaded.first.id) ui.copy(map = loaded.first) else ui }
            }
        }
    }

    /** The dress for the player's clock and the date now. */
    private fun dressNow(running: RunningGame): FestivalDress? {
        val state = running.state
        val clock = running.player.clock
        val food = state.tunables.festivalFood
        // The food cart (CTL-890) stands from its opening to its closing on a day the carts run.
        val carts = state.foodCartsToday() && clock >= food.opens && clock < food.closes
        return festivalDress(state.date, clock, state.tunables.contest.opens, carts)
    }

    fun onAction(action: WorldAction) {
        // A dropped connection holds the world (CTL-989): only the pause menu's actions and the sheet's go through.
        if (game.game.value?.disconnected() == true && !action.whileDisconnected()) return
        // Sleeping… (CTL-989) holds it too: only the phone, Back and the bookkeeping.
        if (state.value.sleeping != null && phoneScreen.value == null && !action.whileSleeping()) return
        // While you were away (CTL-990) comes before the world: only Continue and the bookkeeping go through.
        if (state.value.awayCard != null && !action.whileAwayCard()) return
        // A pending cave-in holds the clock and everything else: only its three answers go through (D-1103).
        if (state.value.caveIn != null && !action.answersCaveIn()) return
        // The pause menu holds the world: walking and acting wait until it closes (D-802).
        if (paused.value != null && !action.whilePaused()) return
        // A heart scene holds the world too (CTL-896): only its own actions and the screen's bookkeeping go through.
        if (local.value.heartScene != null && !action.inHeartScene()) return
        // Photo mode holds the world too (CTL-953): the clock stops, so only its own actions go through.
        if (local.value.photo != null && !action.inPhotoMode()) return
        when (action) {
            is WorldAction.Moved -> moved(action.tile)

            is WorldAction.Bumped -> doorAt(action.tile)?.let(::goThrough)

            WorldAction.Use -> state.value.inReach?.let(::use)

            is WorldAction.UseAt -> useAt(action.tile)

            is WorldAction.PlantSeed -> plantSeed(action.cropId)

            WorldAction.CloseSheet -> {
                phoneScreen.value = null
                pickerPlot.value = null
                shop.value = null
                neighbourTalking.value = null
                stallVisit.value = null
                bagVisit.value = null
                // A cast not yet reeled in is called off: nothing was sent, the clock never moved.
                local.update {
                    it.copy(
                        casting = null,
                        catchCard = null,
                        trapsOpen = false,
                        quarrySheet = null,
                        orePlace = null,
                        projectsOpen = false,
                        fundBoardView = null,
                        townBoardOpen = false,
                        officesView = null,
                        chiefDeskView = null,
                        cookBatches = null,
                        workbenchOpen = false,
                        storageView = null,
                        foodCartView = null,
                        festivalStallView = null,
                        jewelerView = null,
                        hallOfFameView = null,
                        hallPhotoOpen = false,
                        petCareView = null,
                        startFamilyOpen = false,
                        sickOpen = false,
                        scorchedOpen = false,
                        animalsPlace = null,
                        jobsOpen = false,
                        boardView = null,
                        contestView = null,
                        takeDown = null,
                    )
                }
            }

            WorldAction.OpenNeighbourOrders -> if (neighbourTalking.value != null) {
                neighbourTalking.value = null
                phoneScreen.value = PhoneScreen.Market(PhoneMarketTab.Orders, null)
            }

            WorldAction.ShowNeighbourOffer ->
                toast("Their contract offer is on the Village Hall board.", ToastType.Info)

            is WorldAction.WorkJob -> workJob(action.job)

            is WorldAction.ChooseJobsTab -> local.update { it.copy(jobsTab = action.tab) }

            is WorldAction.ChooseRequestFilter -> local.update { it.copy(requestFilter = action.filter) }

            is WorldAction.StepLeaseBoundary -> game.game.value?.state?.let { world ->
                shop.update { visit ->
                    visit?.copy(
                        leaseBoundary = world.steppedBoundary(world.leaseBoundary(visit.leaseBoundary), action.up),
                    )
                }
            }

            is WorldAction.ChooseDeliveriesFit -> local.update { it.copy(deliveriesFit = action.fits) }

            is WorldAction.TakeRequest -> requestAct(Action.TakeRequest(action.requestId)) { before ->
                val card = before.state.requestsView(before.player).open.firstOrNull {
                    it.requestId == action.requestId
                }
                card?.let { "Taken: ${it.title} for ${it.name}." } ?: "Request taken."
            }

            is WorldAction.DropRequest -> requestAct(Action.DropRequest(action.requestId)) {
                "Dropped. It's back on the board."
            }

            is WorldAction.GiveRequest -> giveRequest(action.requestId)

            WorldAction.DismissShift -> local.update { it.copy(shift = null) }

            is WorldAction.ReelIn -> reelIn(action.score)

            WorldAction.AutoCast -> castNow(CastTiming.Auto)

            WorldAction.CastAgain -> castAgain()

            WorldAction.CloseCatch -> local.update { it.copy(catchCard = null) }

            WorldAction.SetTrap -> shopAct(Action.SetTrap) { _, after ->
                val f = after.player.fishing
                "Trap set: ${f.trapsSet} of ${f.traps} in the river. Check them tomorrow morning."
            }

            is WorldAction.Travel -> travel(action.walk, action.by)

            is WorldAction.Ride -> ride(action.kind)

            is WorldAction.RepairVehicle -> shopAct(Action.RepairVehicle(action.kind)) { before, after ->
                "${vehicleName(action.kind)} repaired for ${pesos(before.player.cash - after.player.cash)}."
            }

            is WorldAction.CallMechanic -> shopAct(Action.CallMechanic(action.kind)) { before, after ->
                mechanicDoneToast(action.kind, before.player.cash - after.player.cash)
            }

            is WorldAction.AskForMechanic -> shopAct(Action.AskForMechanic(action.kind)) { _, _ ->
                MECHANIC_ASKED_TOAST
            }

            is WorldAction.WaitForMechanic -> viewModelScope.launch {
                val waited = game.act(Action.Wait(action.minutes)) ?: return@launch
                waited.rejection?.let {
                    toast(it.message(), ToastType.Warning)
                    return@launch
                }
                onAction(WorldAction.CallMechanic(action.kind))
            }

            is WorldAction.EnterCave -> caveAct(Action.EnterCave(action.floor), closeSheet = true)

            WorldAction.LeaveCave -> caveAct(Action.LeaveCave)

            WorldAction.StepBack -> caveAct(Action.StepBack)

            WorldAction.ShoreUp -> viewModelScope.launch {
                val floor = game.game.value?.player?.mining?.floor
                if (caveActNow(Action.ShoreUp)) toast("Shored up. Floor $floor is safe today.", ToastType.Positive)
            }

            WorldAction.KeepSwinging -> keepSwinging()

            WorldAction.TreatInjury -> treatInjury()

            WorldAction.RestADay -> local.update { it.copy(injury = null) }

            WorldAction.BuyPass -> shopAct(Action.BuyQuarryPass) { before, after ->
                "Quarry pass bought for ${pesos(before.player.cash - after.player.cash)}. It is yours for good."
            }

            WorldAction.TakeStorage -> shopAct(Action.CollectQuarryStorage) { before, after ->
                "Took ${kgOf(after.player.carriedGrams - before.player.carriedGrams)} kg out of storage."
            }

            WorldAction.DeliverStorage -> shopAct(Action.DeliverQuarryStorage) { before, after ->
                "Storage delivered to your bag for ${pesos(before.player.cash - after.player.cash)}."
            }

            WorldAction.CollectTraps -> shopAct(Action.CollectTraps) { before, after ->
                val crab = after.player.inventory.count(ItemIds.CRAB) - before.player.inventory.count(ItemIds.CRAB)
                if (crab > 0) "The traps held $crab kg of crab." else "The traps held a little crab: it's in the creel."
            }

            is WorldAction.SmeltOre -> smeltOre(action.oreId)

            is WorldAction.SellOre -> sellOre(action.buyer, action.itemId)

            is WorldAction.ChooseFundTab -> local.update { it.copy(fundTab = action.tab) }

            is WorldAction.SetDonateAmount -> local.update { it.copy(donateAmount = action.pesos.coerceAtLeast(0)) }

            WorldAction.DonateMoney -> donateMoney()

            is WorldAction.DonateGoods -> donateGoods(action.itemId)

            WorldAction.OpenProjects -> if (state.value.projectsButton) local.update { it.copy(projectsOpen = true) }

            WorldAction.OpenFundBoard -> openFundBoard()

            WorldAction.OpenTownBoard -> if (state.value.townBoardButton) {
                local.update { it.copy(townBoardOpen = true, townBoardView = TownBoardView()) }
            }

            WorldAction.CloseTownBoard -> local.update {
                // An open plaque goes back to the list first (CTL-997), the fair's entry sheet too (CTL-999).
                if (it.townBoardOpen && it.townBoardView.fairEntry != null) {
                    it.copy(
                        townBoardView = it.townBoardView.copy(fairEntry = null, fairChoice = null, fairAnimal = null),
                    )
                } else if (it.townBoardOpen && it.townBoardView.plaque != null) {
                    it.copy(townBoardView = it.townBoardView.copy(plaque = null))
                } else {
                    it.copy(townBoardOpen = false, townBoardView = TownBoardView())
                }
            }

            is WorldAction.SelectTownBoardTab -> if (local.value.townBoardOpen) {
                local.update { it.copy(townBoardView = TownBoardView(tab = action.tab)) }
            }

            is WorldAction.OpenLegacyPlaque -> if (local.value.townBoardOpen) {
                local.update { it.copy(townBoardView = TownBoardView(TownBoardTab.Legacy, action.project)) }
            }

            is WorldAction.OpenFairEntry -> if (local.value.townBoardOpen) {
                local.update {
                    it.copy(townBoardView = TownBoardView(TownBoardTab.Fair, fairEntry = action.category))
                }
            }

            is WorldAction.SelectFairEntry -> if (local.value.townBoardView.fairEntry != null) {
                local.update {
                    val choice = ContestChoice(action.itemId, action.quality)
                    it.copy(townBoardView = it.townBoardView.copy(fairChoice = choice))
                }
            }

            WorldAction.EnterFair -> state.value.townBoard?.fairEntry?.let(::enterFair)

            is WorldAction.SelectFairAnimal -> if (local.value.townBoardView.fairEntry == FairCategory.ANIMAL) {
                local.update { it.copy(townBoardView = it.townBoardView.copy(fairAnimal = action.animalId)) }
            }

            WorldAction.EnterFairStall ->
                state.value.townBoard?.fair?.categories
                    ?.firstOrNull { it.category == FairCategory.STALL }
                    ?.takeIf { it.canEnter }
                    ?.let { enterFairStall() }

            WorldAction.DismissFairResults -> local.update { it.copy(fairResults = null) }

            WorldAction.TownBoardGive -> if (local.value.townBoardOpen) {
                local.update {
                    it.copy(
                        townBoardOpen = false,
                        orePlace = OrePlace.Fund,
                        fundTab = FundTab.Donate,
                        donateAmount = null,
                    )
                }
            }

            WorldAction.TownBoardProjects -> if (local.value.townBoardOpen) {
                local.update { it.copy(townBoardOpen = false, projectsOpen = true) }
            }

            WorldAction.DismissTownLevelUp -> local.update { it.copy(townLevelUp = null) }

            WorldAction.SeeWhatOpened -> local.update { ui ->
                ui.copy(townLevelUp = ui.townLevelUp?.takeIf { it.hasJobs }?.copy(showing = true) ?: ui.townLevelUp)
            }

            WorldAction.OpenJobsFromLevelUp -> local.update {
                it.copy(townLevelUp = null, jobsOpen = true, jobsTab = JobsTab.Jobs)
            }

            WorldAction.OpenOffices -> if (state.value.officesButton) {
                local.update { it.copy(officesView = OfficesView()) }
            }

            WorldAction.OpenChiefDesk -> if (state.value.chiefDeskButton) {
                local.update { it.copy(chiefDeskView = ChiefDeskView()) }
            }

            WorldAction.OpenLicenseTest -> if (state.value.licenseButton) {
                local.update { it.copy(licenseView = LicenseView(professional = state.value.licenseProfessional)) }
            }

            WorldAction.StartLicenseTest -> startLicenseTest()

            is WorldAction.SubmitLicenseTest -> submitLicenseTest(action.answers)

            WorldAction.CloseLicenseTest -> local.update { it.copy(licenseView = null) }

            WorldAction.OpenTradesCourse -> if (state.value.tradesButton) {
                local.update { it.copy(tradesOpen = true) }
            }

            WorldAction.CloseTradesCourse -> local.update { it.copy(tradesOpen = false) }

            WorldAction.EnrolTradesCourse -> enrolTradesCourse()

            is WorldAction.BuildPiece -> buildPiece(action.kind)

            is WorldAction.RepairAtBench -> repairAtBench(action.tool)

            is WorldAction.SetMaterialAmount -> local.update {
                it.copy(materialAmounts = it.materialAmounts + (action.itemId to action.amount))
            }

            WorldAction.OpenFranchise -> if (state.value.franchiseButton) {
                local.update { it.copy(franchiseOpen = true) }
            }

            WorldAction.CloseFranchise -> local.update { it.copy(franchiseOpen = false) }

            WorldAction.BuyFranchise -> buyFranchise()

            is WorldAction.TakePassenger -> if (state.value.passengerCard?.passengerId == action.id) {
                local.update { it.copy(driving = action.id) }
            }

            is WorldAction.PassPassenger -> passPassenger(action.id)

            is WorldAction.DriveRide -> driveRide(action.id)

            WorldAction.OpenRouteFranchise -> if (state.value.routeFranchiseButton) {
                local.update { it.copy(routeFranchiseOpen = true) }
            }

            WorldAction.CloseRouteFranchise -> local.update { it.copy(routeFranchiseOpen = false) }

            WorldAction.BuyRouteFranchise -> buyRouteFranchise()

            is WorldAction.DriveJeepneyTrip -> driveJeepneyTrip(action.hour)

            is WorldAction.HireDriver -> shopAct(Action.HireDriver(action.kind)) { _, _ ->
                driverHiredToast(action.kind)
            }

            WorldAction.FireDriver -> {
                val kind = game.game.value?.player?.driver?.kind
                if (kind != null) shopAct(Action.FireDriver) { _, _ -> driverGoneToast(kind) }
            }

            WorldAction.WalkItHome -> state.value.breakdown?.kind?.let { kind ->
                local.update { it.copy(brokeDownKinds = it.brokeDownKinds - kind) }
            }

            is WorldAction.OpenDeskRate -> deskViewed {
                it.copy(page = DeskPage.Rate, rate = action.rate, percent = null)
            }

            WorldAction.OpenDeskProject -> deskViewed { it.copy(page = DeskPage.Project) }

            is WorldAction.StepDeskRate -> stepDeskRate(action.up)

            is WorldAction.FilterDeskProjects -> deskViewed { it.copy(canPayOnly = action.canPayOnly) }

            is WorldAction.SelectDeskProject -> deskViewed { it.copy(project = action.project) }

            WorldAction.SendToCouncil -> sendToCouncil()

            WorldAction.ChiefDeskBack -> deskViewed { ChiefDeskView(canPayOnly = it.canPayOnly) }

            WorldAction.OpenDeskFiesta -> deskViewed { it.copy(page = DeskPage.Fiesta, budget = null) }

            WorldAction.OpenDeskTreasurer -> deskViewed { it.copy(page = DeskPage.Treasurer, treasurer = null) }

            WorldAction.OpenDeskSkim -> deskViewed { it.copy(page = DeskPage.Skim) }

            WorldAction.OpenDeskFranchise -> deskViewed { it.copy(page = DeskPage.Franchise) }

            WorldAction.OpenDeskQuota -> deskViewed { it.copy(page = DeskPage.Quota) }

            WorldAction.SkimProject -> skimProject()

            is WorldAction.StepDeskBudget -> stepDeskBudget(action.up)

            is WorldAction.SelectDeskTreasurer -> deskViewed { it.copy(treasurer = action.holder) }

            WorldAction.AskRecall -> askRecall()

            is WorldAction.ApplyForPost -> applyForPost(action.post)

            is WorldAction.AskLeavePost -> if (game.game.value?.player?.post == action.post) {
                local.update { it.copy(leavePost = LeavePostUi(action.post)) }
            }

            is WorldAction.ConfirmLeavePost -> confirmLeavePost(action.leave)

            WorldAction.OpenFiling -> officesViewed { it.copy(page = OfficesPage.Filing) }

            is WorldAction.SelectOfficeSeat -> officesViewed { it.copy(seat = action.seat) }

            is WorldAction.SelectPromise -> officesViewed { it.copy(promise = action.project) }

            WorldAction.SubmitFiling -> submitFiling()

            WorldAction.WithdrawCandidacy -> withdrawCandidacy()

            WorldAction.OpenBallot ->
                officesViewed { it.copy(page = OfficesPage.Ballot, chief = null, council = emptyList()) }

            is WorldAction.PickCandidate -> pickCandidate(action.seat, action.holder)

            WorldAction.SubmitBallot -> submitBallot()

            WorldAction.OfficesBack -> officesViewed { it.copy(page = OfficesPage.Home) }

            WorldAction.DismissElectionResults -> local.update { it.copy(electionResults = null) }

            WorldAction.TakeOffice -> takeOffice()

            WorldAction.OpenPhoneFundBoard -> if (phoneScreen.value == PhoneScreen.Bank &&
                game.game.value?.tutorial?.fundBoardSeen == true
            ) {
                phoneScreen.value = PhoneScreen.FundBoard(FundBoardView())
            }

            is WorldAction.SelectFundTab -> fundBoardViewed { FundBoardView(tab = action.tab) }

            is WorldAction.SelectFundLine -> fundBoardViewed { it.copy(line = action.line) }

            WorldAction.FundBoardBack -> fundBoardBack()

            is WorldAction.ChooseForgeTab -> local.update { it.copy(forgeTab = action.tab) }

            WorldAction.BuyBracelet -> buyBracelet()

            WorldAction.MakeBracelet -> makeBracelet()

            is WorldAction.BuyRing -> forgeRow(
                if (action.tier == RingTier.SIMPLE) JewelryItem.SimpleRing else JewelryItem.FineRing,
                Action.BuyRing(action.tier),
            ) { "Bought a ${itemName(action.tier.itemId).lowercase()}" }

            WorldAction.MakeRing -> forgeRow(JewelryItem.MakeRing, Action.MakeRing) { "Made a simple ring" }

            WorldAction.MakeBands -> forgeRow(JewelryItem.MakeBands, Action.MakeBands) { "Made the wedding bands" }

            WorldAction.OrderBands -> forgeRow(JewelryItem.OrderBands, Action.OrderBands) {
                "Ordered the wedding bands: ready tomorrow morning"
            }

            is WorldAction.CraftJewelry -> craftJewelry(action.itemId)

            is WorldAction.ConfirmPropose -> {
                shop.update { it?.copy(proposing = false) }
                if (action.propose) giveGift(asked = true)
            }

            is WorldAction.AskBreakUp -> {
                val player = game.game.value?.player
                if (player != null && player.canBreakUpWith(action.villagerId)) {
                    local.update { it.copy(breakUp = breakUpUi(action.villagerId)) }
                }
            }

            is WorldAction.ConfirmBreakUp -> confirmBreakUp(action.breakUp)

            WorldAction.OpenChore -> shop.update { visit ->
                val player = game.game.value?.player
                if (visit != null && player != null && visit.talking && visit.gift == null &&
                    (player.canAskChoreOf(visit.villagerId) || canAskTeenOf(visit.villagerId))
                ) {
                    visit.copy(chore = ChoreVisit(), askLine = null)
                } else {
                    visit
                }
            }

            WorldAction.CloseChore -> shop.update { it?.copy(chore = null) }

            is WorldAction.ChooseChore -> shop.update { visit ->
                visit?.copy(chore = visit.chore?.copy(chore = action.chore))
            }

            is WorldAction.ChooseChoreEveryDay -> shop.update { visit ->
                visit?.copy(chore = visit.chore?.copy(everyDay = action.everyDay))
            }

            WorldAction.AskChore -> askChore()

            WorldAction.OpenTeach -> shop.update { visit ->
                val running = game.game.value
                if (visit != null && visit.talking && visit.gift == null && running != null &&
                    running.state.teachSheet(running.player, visit.villagerId) != null
                ) {
                    visit.copy(teach = true, askLine = null)
                } else {
                    visit
                }
            }

            WorldAction.CloseTeach -> shop.update { it?.copy(teach = false) }

            WorldAction.OpenPitch -> shop.update { visit ->
                val player = game.game.value?.player
                if (visit != null && visit.talking && visit.gift == null && visit.villagerId == NORA &&
                    player?.reporter == null
                ) {
                    visit.copy(pitch = true, askLine = null)
                } else {
                    visit
                }
            }

            WorldAction.ClosePitch -> shop.update { it?.copy(pitch = false) }

            WorldAction.TakeReporterJob -> takeReporterJob()

            WorldAction.OpenStory -> shop.update { visit ->
                val player = game.game.value?.player
                if (visit != null && visit.talking && visit.gift == null && visit.villagerId == NORA &&
                    player?.reporter != null
                ) {
                    visit.copy(story = StoryVisit(), askLine = null)
                } else {
                    visit
                }
            }

            WorldAction.CloseStory -> shop.update { it?.copy(story = null) }

            is WorldAction.SelectLead -> shop.update { visit ->
                visit?.copy(story = visit.story?.copy(selected = action.leadId))
            }

            is WorldAction.SetBold -> shop.update { visit ->
                visit?.copy(story = visit.story?.copy(bold = action.bold))
            }

            WorldAction.SendStory -> sendStory()

            WorldAction.QuitReporterJob -> quitReporterJob()

            WorldAction.NoteWitness -> noteWitness()

            WorldAction.NoteLedger -> noteLedger()

            is WorldAction.SelectNotebookTab -> (phoneScreen.value as? PhoneScreen.Notebook)?.let {
                phoneScreen.value = it.copy(tab = action.tab)
            }

            is WorldAction.TeachSkill -> teachSkill(action.skill)

            is WorldAction.SelectPetFood -> local.update { ui ->
                ui.copy(petCareView = ui.petCareView?.copy(selected = action.itemId to action.quality))
            }

            WorldAction.CarePet -> carePet()

            is WorldAction.SetStrayName -> local.update {
                it.copy(strayView = it.strayView.copy(name = action.name, error = null))
            }

            WorldAction.AdoptStray -> adoptStray()

            WorldAction.PostponeStray -> postponeStray()

            WorldAction.TakePetHome -> takePetHome()

            WorldAction.OpenFamily -> if (state.value.familyButton) local.update { it.copy(startFamilyOpen = true) }

            WorldAction.CloseFamily -> local.update { it.copy(startFamilyOpen = false) }

            is WorldAction.OpenRetire -> openRetire(action.childId)

            WorldAction.CloseRetire -> local.update { it.copy(retireView = RetireView()) }

            WorldAction.ConfirmRetire -> confirmRetire()

            is WorldAction.StepLookStyle -> stepLook { creator, choices ->
                stepCreatorStyle(creator, choices, action.family, action.step)
            }

            is WorldAction.StepLookColour -> stepLook { creator, choices ->
                stepCreatorColour(creator, choices, action.family, action.step)
            }

            WorldAction.FinishLook -> finishLook()

            WorldAction.DismissNewGeneration -> local.update { it.copy(retireView = RetireView()) }

            WorldAction.OpenSickCard -> if (game.game.value?.player?.sick != null) {
                local.update { it.copy(sickOpen = true) }
            }

            WorldAction.CloseSickCard -> local.update { it.copy(sickOpen = false) }

            WorldAction.TreatSickness -> treatSickness()

            WorldAction.OpenScorchedCard -> if (game.game.value?.player?.scorched != null) {
                local.update { it.copy(scorchedOpen = true) }
            }

            WorldAction.CloseScorchedCard -> local.update { it.copy(scorchedOpen = false) }

            WorldAction.HaveBaby -> startFamily(Birth.BABY)

            WorldAction.Adopt -> startFamily(Birth.ADOPT)

            is WorldAction.SetChildName -> local.update {
                it.copy(arrivalView = it.arrivalView.copy(name = action.name, error = null))
            }

            WorldAction.RenameChild -> renameChild()

            WorldAction.WelcomeChild -> state.value.childArrival?.let { card ->
                local.update {
                    it.copy(
                        arrivalView = it.arrivalView.copy(
                            answered = it.arrivalView.answered + card.childId,
                            name = null,
                            error = null,
                        ),
                    )
                }
            }

            WorldAction.OpenFuture -> openFuture()

            WorldAction.FutureLater -> state.value.futureChoice?.let { card ->
                local.update {
                    it.copy(futureView = FutureView(later = it.futureView.later + card.childId))
                }
            }

            WorldAction.FutureHelp -> chooseFuture(Future.HELPER)

            WorldAction.FutureOwnLife -> local.update { it.copy(futureView = it.futureView.copy(confirming = true)) }

            WorldAction.FutureConfirmOwnLife -> chooseFuture(Future.OWN_LIFE)

            WorldAction.FutureCancelOwnLife -> local.update {
                it.copy(futureView = it.futureView.copy(confirming = false))
            }

            is WorldAction.SetTreatAmount -> shop.update { it?.copy(treatQuantity = action.amount.coerceAtLeast(1)) }

            WorldAction.BuyPetTreat -> buyPetTreat()

            is WorldAction.SetPantryAmount -> shop.update {
                it?.copy(pantryQuantities = it.pantryQuantities + (action.itemId to action.amount.coerceAtLeast(1)))
            }

            is WorldAction.BuyPantry -> buyPantry(action.itemId)

            is WorldAction.AskSeparate -> {
                val player = game.game.value?.player
                if (player != null && player.spouse?.villagerId == action.villagerId) {
                    local.update { it.copy(separate = separateUi(action.villagerId)) }
                }
            }

            is WorldAction.ConfirmSeparate -> confirmSeparate(action.separate)

            WorldAction.OpenDate -> shop.update { visit ->
                visit?.takeIf { it.talking && it.gift == null && it.dating(game.game.value) }
                    ?.copy(date = DateVisit(), askLine = null) ?: visit
            }

            WorldAction.CloseDate -> shop.update { it?.copy(date = null) }

            is WorldAction.ChooseDatePlace -> shop.update { visit ->
                visit?.copy(date = visit.date?.copy(place = action.place))
            }

            WorldAction.AskOnDate -> startDateScene()

            WorldAction.OpenWedding -> shop.update { visit ->
                val running = game.game.value
                val open = running?.state?.openWeddingVisit(running.player)
                if (visit != null && open != null && visit.talking && visit.gift == null &&
                    running.player.engaged?.villagerId == visit.villagerId
                ) {
                    visit.copy(wedding = open, askLine = null)
                } else {
                    visit
                }
            }

            WorldAction.CloseWedding -> shop.update { it?.copy(wedding = null) }

            is WorldAction.ChooseWeddingPlace -> shop.update { visit ->
                visit?.copy(wedding = visit.wedding?.copy(place = action.place))
            }

            is WorldAction.SelectWeddingDay -> selectWeddingDay(action.day)

            is WorldAction.PageWedding -> shop.update { visit ->
                visit?.copy(
                    wedding = visit.wedding?.let {
                        it.copy(page = (it.page + action.delta).coerceIn(0, CALENDAR_LAST_PAGE))
                    },
                )
            }

            WorldAction.SetWedding -> setWedding()

            is WorldAction.ConfirmAskOut -> if (action.ask) {
                shop.update { it?.copy(asking = false) }
                giveGift(asked = true)
            } else {
                shop.update { it?.copy(asking = false) }
            }

            is WorldAction.ChooseBoardTab -> local.update { ui ->
                ui.copy(boardView = ui.boardView?.copy(tab = action.tab))
            }

            is WorldAction.ChooseBoardFilter -> local.update { ui ->
                ui.copy(boardView = ui.boardView?.copy(filter = action.filter))
            }

            is WorldAction.SetOrderAmount -> local.update { ui ->
                ui.copy(
                    boardView = ui.boardView?.let { it.copy(amounts = it.amounts + (action.orderId to action.amount)) },
                )
            }

            is WorldAction.FillBoardOrder -> fillBoardOrder(action.orderId)

            is WorldAction.ChoosePostSide -> post { PostForm(side = action.side, days = it.days) }

            is WorldAction.SelectPostGood -> post { it.copy(itemId = action.itemId, quantity = null, price = null) }

            is WorldAction.SetPostAmount -> post { it.copy(quantity = action.amount) }

            is WorldAction.SetPostPrice -> post { it.copy(price = action.price) }

            is WorldAction.ChoosePostDays -> post { it.copy(days = action.days) }

            WorldAction.PostBoardOrder -> postBoardOrder()

            is WorldAction.TakeDownOrder -> {
                val running = game.game.value
                val order = running?.state?.board?.firstOrNull {
                    it.id == action.orderId &&
                        it.playerId == running.player.id
                }
                if (order != null) local.update { it.copy(takeDown = running.state.takeDownUi(order)) }
            }

            is WorldAction.ConfirmTakeDown -> {
                val ask = state.value.takeDown
                local.update { it.copy(takeDown = null) }
                if (action.takeDown && ask != null) takeDownOrder(ask.orderId)
            }

            is WorldAction.OpenContractForm -> contracts { it.copy(offering = action.open) }

            is WorldAction.SetContractPart -> contracts {
                it.copy(parts = it.parts + (action.contractId to action.kgPerDay))
            }

            is WorldAction.SignContract -> signContract(action.contractId)

            is WorldAction.ChangeOffer -> contracts { it.copy(form = action.form) }

            WorldAction.OfferBoardContract -> offerBoardContract()

            is WorldAction.CancelBoardContract -> cancelBoardContract(action.contractId)

            WorldAction.Shop -> shop.update { visit ->
                visit?.takeIf { it.counter != null }?.copy(talking = false)
                    ?: visit
            }

            WorldAction.OpenGift -> shop.update { visit ->
                visit?.takeIf { it.talking && it.reaction == null }?.copy(gift = GiftVisit(), askLine = null) ?: visit
            }

            WorldAction.CloseGift -> shop.update { it?.copy(gift = null) }

            WorldAction.StartHeartScene -> startHeartScene()

            is WorldAction.FinishHeartScene -> finishHeartScene(action.replies)

            WorldAction.LeaveHeartScene -> local.update { ui ->
                ui.copy(heartScene = ui.heartScene?.copy(leaving = true))
            }

            is WorldAction.ConfirmLeaveScene -> {
                val scene = local.value.heartScene
                if (action.leave && scene?.hearing != null) {
                    // The hearing was held in the night: leaving it only skips the scene (CTL-961).
                    finishHearing(scene.hearing)
                } else if (action.leave && scene?.oath != null) {
                    // The term starts anyway: leaving the oath only skips it (CTL-937).
                    finishOath(scene.oath)
                } else if (action.leave && scene?.proposal != null) {
                    // The ring is already given: leaving the scene doesn't undo the engagement (CTL-904).
                    finishProposal(scene)
                } else {
                    local.update { ui ->
                        ui.copy(heartScene = if (action.leave) null else ui.heartScene?.copy(leaving = false))
                    }
                }
            }

            is WorldAction.ChooseGiftTab -> shop.update { it?.copy(gift = GiftVisit(tab = action.tab)) }

            is WorldAction.SelectGift -> shop.update { visit ->
                visit?.copy(gift = visit.gift?.copy(selected = action.itemId to action.quality))
            }

            WorldAction.GiveSelectedGift -> giveGift(asked = false)

            is WorldAction.ChooseMarketTab -> shop.update {
                it?.copy(marketTab = action.tab, selected = null, quantity = null)
            }

            is WorldAction.SelectGood -> shop.update { it?.copy(selected = action.itemId, quantity = null) }

            is WorldAction.SetQuantity -> shop.update { it?.copy(quantity = action.quantity.coerceAtLeast(1)) }

            WorldAction.Trade -> trade()

            is WorldAction.ChooseStoreTab -> shop.update { it?.copy(storeTab = action.tab) }

            is WorldAction.BuyAtStore -> buyAtStore(action.item)

            is WorldAction.ConfirmEndLease -> {
                val ask = state.value.store?.endLease
                shop.update { it?.copy(endingLease = false) }
                if (action.end && ask != null) {
                    shopAct(Action.EndLease) { _, _ -> leaseEndedToast(ask.kind) }
                }
            }

            is WorldAction.SelectStallGood -> stallVisit.update { it?.copy(selected = action.itemId, quantity = null) }

            is WorldAction.SetStallQuantity -> stallVisit.update {
                it?.copy(quantity = action.quantity.coerceAtLeast(1))
            }

            is WorldAction.ChooseTier -> stallVisit.update { it?.copy(tier = action.tier) }

            WorldAction.StockStall -> stockStall()

            WorldAction.TendStall -> tendStall()

            is WorldAction.AnswerHaggle -> answerHaggle(action.answer)

            is WorldAction.SelectMeal -> shop.update { it?.copy(selected = action.itemId) }

            is WorldAction.OrderMeal -> orderMeal(action.eatHere)

            WorldAction.BuyBait -> buyBait()

            is WorldAction.ChooseCoopTab -> shop.update { it?.copy(coopTab = action.tab, quantity = null) }

            is WorldAction.ChooseBankTab -> shop.update { it?.copy(bankTab = action.tab, quantity = null) }

            is WorldAction.SetBankAmount -> shop.update { it?.copy(quantity = action.amount.coerceAtLeast(1)) }

            WorldAction.Deposit -> state.value.bank?.money?.let {
                shopAct(Action.Deposit(it.amount), ::bankRefusal) { before, after ->
                    shop.update { v -> v?.copy(quantity = null) }
                    "Deposited ${pesos(
                        before.player.cash - after.player.cash,
                    )}. Savings: ${pesos(after.player.savings)}."
                }
            }

            WorldAction.Withdraw -> state.value.bank?.money?.let {
                shopAct(Action.Withdraw(it.amount), ::bankRefusal) { before, after ->
                    shop.update { v -> v?.copy(quantity = null) }
                    "Withdrew ${pesos(after.player.cash - before.player.cash)}. Cash: ${pesos(after.player.cash)}."
                }
            }

            WorldAction.TakeLoan -> state.value.bank?.loan?.let { part ->
                // With a loan running there is no offer on screen; the engine still says why a second one is refused.
                val amount = part.offer?.amount ?: game.game.value?.player?.loan?.principal ?: return
                shopAct(Action.TakeLoan(amount), ::bankRefusal) { _, after ->
                    shop.update { v -> v?.copy(quantity = null) }
                    "Borrowed ${pesos(amount)}. ${pesos(after.player.loan?.dailyPayment ?: 0)} comes out each night."
                }
            }

            WorldAction.BuyCropInsurance -> shopAct(Action.BuyCropInsurance) { before, after ->
                "Insured for ${after.state.date.season.label}. Paid ${pesos(before.player.cash - after.player.cash)}."
            }

            WorldAction.BuyLivestockPermit -> shopAct(Action.BuyPermit) { before, after ->
                "Bought the livestock permit for ${pesos(before.player.cash - after.player.cash)}."
            }

            is WorldAction.BuyAnimal -> buyAnimal(action.kind)

            WorldAction.BuyFeed -> buyFeed()

            is WorldAction.OpenAnimals -> openAnimals(action.place)

            WorldAction.FeedAll -> feedAll()

            is WorldAction.ButcherAnimal -> butcherAnimal(action.animalId)

            is WorldAction.SellAnimalLive -> sellAnimalLive(action.animalId)

            is WorldAction.SelectFood ->
                bagVisit.update { it?.copy(selected = action.itemId, quality = action.quality) }

            is WorldAction.SetCookBatches -> local.update { ui ->
                ui.copy(cookBatches = ui.cookBatches?.plus(action.recipeId to action.batches))
            }

            is WorldAction.CookRecipe -> cookRecipe(action.recipeId)

            is WorldAction.SelectSnack -> local.update { ui ->
                ui.copy(foodCartView = ui.foodCartView?.copy(itemId = action.itemId))
            }

            is WorldAction.SetSnackAmount -> local.update { ui ->
                ui.copy(foodCartView = ui.foodCartView?.copy(amount = action.amount.coerceAtLeast(1)))
            }

            WorldAction.BuySnack -> buySnack()

            is WorldAction.SelectJewelerTab -> local.update { ui ->
                ui.copy(jewelerView = JewelerView(tab = action.tab))
            }

            is WorldAction.SelectJewel -> local.update { ui ->
                ui.copy(jewelerView = ui.jewelerView?.copy(itemId = action.itemId, amount = 1))
            }

            is WorldAction.SetJewelAmount -> local.update { ui ->
                ui.copy(jewelerView = ui.jewelerView?.copy(amount = action.amount.coerceAtLeast(1)))
            }

            WorldAction.BuyJewel -> buyJewel()

            is WorldAction.SelectHallTab -> local.update { ui ->
                ui.copy(hallOfFameView = ui.hallOfFameView?.copy(tab = action.tab, plaque = null))
            }

            is WorldAction.SelectPlaque -> local.update { ui ->
                ui.copy(hallOfFameView = ui.hallOfFameView?.copy(plaque = action.plaque))
            }

            is WorldAction.ConfirmRentStall -> {
                val ask = state.value.rentStall
                local.update { it.copy(rentStall = null) }
                if (action.rent && ask != null) rentFestivalStall(ask.slot)
            }

            is WorldAction.SelectFestivalGood -> local.update { ui ->
                ui.copy(festivalStallView = ui.festivalStallView?.copy(selected = action.itemId, quantity = null))
            }

            is WorldAction.SetFestivalQuantity -> local.update { ui ->
                ui.copy(festivalStallView = ui.festivalStallView?.copy(quantity = action.quantity.coerceAtLeast(1)))
            }

            is WorldAction.ChooseFestivalTier -> local.update { ui ->
                ui.copy(festivalStallView = ui.festivalStallView?.copy(tier = action.tier))
            }

            WorldAction.StockFestivalStall -> stockFestivalStall()

            is WorldAction.TakeBackFestivalGood -> takeBackFestivalGood(action.itemId)

            is WorldAction.SelectStorage -> local.update { ui ->
                ui.copy(storageView = ui.storageView?.copy(action.itemId, action.quality, action.fromChest, amount = 1))
            }

            is WorldAction.SetStorageAmount -> local.update { ui ->
                ui.copy(storageView = ui.storageView?.copy(amount = action.amount))
            }

            WorldAction.MoveStorage -> moveStorage()

            is WorldAction.ChooseBagTab -> bagVisit.update { it?.copy(tab = action.tab, skill = null) }

            is WorldAction.OpenSkill -> bagVisit.update { it?.copy(skill = action.skill) }

            WorldAction.EatFood -> state.value.bag?.takeIf { it.eatShown }?.let { bag ->
                bag.selected?.let { askThenEat(Action.Eat(it, bag.selectedQuality), it, bag.selectedQuality) }
            }

            is WorldAction.ConfirmMeal -> {
                val meal = pendingMeal
                pendingMeal = null
                local.update { it.copy(mealConfirm = null) }
                if (action.eat && meal != null) eat(meal)
            }

            WorldAction.FeedbackShown -> local.update { it.copy(feedback = null) }

            is WorldAction.Hold -> local.update { it.copy(held = action.slot) }

            WorldAction.OpenBag -> bagVisit.value = BagVisit()

            WorldAction.OpenPhone -> openPhone()

            is WorldAction.OpenPhoneApp -> if (state.value.phone != null) {
                when (action.app) {
                    PhoneApp.VillageDaily -> {
                        paperRead.value = game.game.value?.state?.date?.day
                        // Saturday's reader photo, when it is yours (CTL-955).
                        game.game.value?.let { running ->
                            running.state.readerPhotoUi(running.player)?.takeIf { it.yours }
                                ?.let { loadPhotoFiles(listOf(it.photoId)) }
                        }
                        phoneScreen.value = PhoneScreen.Paper
                    }

                    PhoneApp.Map -> viewModelScope.launch {
                        if (load(VILLAGE) != null) {
                            phoneScreen.value = PhoneScreen.Map(selected = null)
                        } else {
                            toast("The map doesn't load.", ToastType.Warning)
                        }
                    }

                    PhoneApp.Calendar -> game.game.value?.state?.date?.day?.let { today ->
                        phoneScreen.value = PhoneScreen.Calendar(page = 0, selected = today)
                    }

                    PhoneApp.MarketBoard -> phoneScreen.value = PhoneScreen.Market(PhoneMarketTab.Prices, null)

                    PhoneApp.Bank -> phoneScreen.value = PhoneScreen.Bank

                    PhoneApp.VillageGuide -> phoneScreen.value = PhoneScreen.Guide(open = null)

                    PhoneApp.Messages -> phoneScreen.value = PhoneScreen.Messages(open = null)

                    PhoneApp.People -> phoneScreen.value = PhoneScreen.People(PeopleTab.All, open = null)

                    PhoneApp.Collection -> openBook(BookView())

                    // CTL-953: the Camera closes the phone and opens photo mode.
                    PhoneApp.Camera -> openPhotoMode(fromPhone = true)

                    // CTL-943: the Notebook is a reporter's; the rest see the tile muted.
                    PhoneApp.Notebook -> if (game.game.value?.player?.reporter != null) {
                        phoneScreen.value = PhoneScreen.Notebook(NotebookTab.Open)
                    } else {
                        toast(PHONE_COMING_SOON, ToastType.Info)
                    }
                }
            }

            is WorldAction.SelectMarketTab -> if (phoneScreen.value is PhoneScreen.Market) {
                phoneScreen.value = PhoneScreen.Market(action.tab, selected = null)
            }

            is WorldAction.SelectMarketGood -> (phoneScreen.value as? PhoneScreen.Market)?.let {
                phoneScreen.value = it.copy(selected = action.itemId)
            }

            is WorldAction.PageCalendar -> (phoneScreen.value as? PhoneScreen.Calendar)?.let { at ->
                val today = game.game.value?.state?.date ?: return@let
                val page = (at.page + action.delta).coerceIn(0, CALENDAR_LAST_PAGE)
                if (page != at.page) {
                    // This season opens on today; another on its first day.
                    val selected = if (page == 0) today.day else calendarPageStart(today, page)
                    phoneScreen.value = PhoneScreen.Calendar(page, selected)
                }
            }

            is WorldAction.SelectCalendarDay -> (phoneScreen.value as? PhoneScreen.Calendar)?.let {
                phoneScreen.value = it.copy(selected = action.day)
            }

            is WorldAction.SelectMapPlace -> (phoneScreen.value as? PhoneScreen.Map)?.let {
                phoneScreen.value = it.copy(selected = action.place)
            }

            is WorldAction.SelectMapTab -> (phoneScreen.value as? PhoneScreen.Map)?.let {
                phoneScreen.value = it.copy(tab = action.tab)
            }

            is WorldAction.SelectRegionPlace -> (phoneScreen.value as? PhoneScreen.Map)?.let {
                phoneScreen.value = it.copy(region = action.place)
            }

            WorldAction.PhoneBackToHome -> if (phoneScreen.value != null) phoneScreen.value = PhoneScreen.Home

            is WorldAction.OpenGuideDay -> openGuideDay(action.day)

            is WorldAction.OpenMessagesThread -> openMessagesThread(action.from)

            is WorldAction.VoteOnProposal -> voteOnProposal(action.yes)

            is WorldAction.VoteOnRecall -> voteOnRecall(action.keep)

            is WorldAction.SelectPeopleTab -> if (phoneScreen.value is PhoneScreen.People) {
                phoneScreen.value = PhoneScreen.People(action.tab, open = null)
            }

            is WorldAction.OpenPerson -> (phoneScreen.value as? PhoneScreen.People)?.let {
                phoneScreen.value = it.copy(open = action.villagerId)
            }

            WorldAction.CloseMessagesThread -> if (phoneScreen.value is PhoneScreen.Messages) {
                phoneScreen.value = PhoneScreen.Messages(open = null)
            }

            WorldAction.ShowStamina -> state.value.hud?.let { toast("Stamina ${it.stamina} / ${it.maxStamina}") }

            is WorldAction.ChooseWake -> viewModelScope.launch { game.act(Action.ChooseWake(action.choice)) }

            WorldAction.DismissNight -> local.update { it.copy(night = null) }

            WorldAction.DismissMorning -> local.update { it.copy(morning = null) }

            WorldAction.DismissLandfall -> local.update { it.copy(landfall = null) }

            WorldAction.DismissContestResults -> local.update { it.copy(contestResults = null) }

            WorldAction.DismissPhotoContestResults -> local.update { it.copy(photoContestResults = null) }

            is WorldAction.SelectContestTab -> {
                local.update { ui -> ui.copy(contestView = ui.contestView?.copy(photoTab = action.photo)) }
                if (action.photo) loadContestPhotos()
            }

            is WorldAction.SelectContestPhoto -> local.update { ui ->
                ui.copy(contestView = ui.contestView?.copy(chosenPhoto = action.id))
            }

            WorldAction.EnterContestPhoto -> state.value.contest?.photo?.choice?.let(::enterContestPhoto)

            WorldAction.OpenHallPhoto -> openHallPhoto()

            WorldAction.DismissSetComplete -> local.update { it.copy(setComplete = it.setComplete.drop(1)) }

            is WorldAction.SelectBookTab -> (phoneScreen.value as? PhoneScreen.Collection)?.let {
                phoneScreen.value = PhoneScreen.Collection(BookView(action.set))
            }

            is WorldAction.OpenBookEntry -> (phoneScreen.value as? PhoneScreen.Collection)?.let { at ->
                val id = action.itemId
                if (id == null) {
                    phoneScreen.value = at.copy(view = at.view.copy(open = null))
                } else if (id in collectionEntries(at.view.set)) {
                    phoneScreen.value = at.copy(view = at.view.copy(open = id))
                }
            }

            WorldAction.OpenFirstFind -> openFirstFind()

            is WorldAction.SelectContestRow -> local.update { ui ->
                ui.copy(contestView = ui.contestView?.copy(chosen = ContestChoice(action.itemId, action.quality)))
            }

            WorldAction.EnterJudged -> state.value.contest?.choice?.let {
                enterContest(Action.EnterContest(itemId = it.itemId, quality = it.quality))
            }

            WorldAction.AutoContest -> enterContest(Action.EnterContest(score = null))

            WorldAction.PlayContest -> playContest()

            is WorldAction.ContestRunDone -> local.update { ui ->
                val view = ui.contestView ?: return@update ui
                val play = view.play ?: return@update ui
                if (play.runScore != null) return@update ui
                ui.copy(contestView = view.copy(play = play.copy(runScore = action.score.coerceAtLeast(0))))
            }

            WorldAction.EnterRunScore -> state.value.contestView?.play?.runScore?.let {
                enterContest(Action.EnterContest(score = it))
            }

            WorldAction.CancelContestRun -> local.update { ui ->
                ui.copy(contestView = ui.contestView?.copy(play = null))
            }

            is WorldAction.ConfirmLateSleep -> {
                local.update { it.copy(lateSleep = null) }
                if (action.sleep) viewModelScope.launch { game.act(Action.Sleep) }
            }

            WorldAction.NextTip -> {
                val running = game.game.value ?: return
                val tip = state.value.tip ?: return
                viewModelScope.launch {
                    game.updateTutorial(running.tutorial.copy(seen = running.tutorial.seen + tip.step.id))
                }
            }

            WorldAction.SkipTutorial -> local.update { it.copy(skipConfirm = true) }

            is WorldAction.ConfirmSkip -> {
                local.update { it.copy(skipConfirm = false) }
                val running = game.game.value ?: return
                if (action.skip) viewModelScope.launch { game.updateTutorial(running.tutorial.copy(skipped = true)) }
            }

            WorldAction.OpenGoals -> local.update { it.copy(goalsOpen = true) }

            WorldAction.CloseGoals -> local.update { it.copy(goalsOpen = false) }

            WorldAction.ToastShown -> local.update { it.copy(toast = null) }

            WorldAction.Quit, WorldAction.LeaveToTitle -> viewModelScope.launch {
                game.close()
                local.update { it.copy(left = true) }
            }

            WorldAction.TryAgain -> viewModelScope.launch { game.reconnect() }

            WorldAction.OpenPhotoMode -> openPhotoMode(fromPhone = false)

            WorldAction.ClosePhotoMode -> local.update { it.copy(photo = null) }

            is WorldAction.SelectPhotoTab -> selectPhotoTab(action.tab)

            WorldAction.UsePhotoAsEvidence -> usePhotoAsEvidence()

            WorldAction.CyclePhotoTab ->
                local.value.photo?.let {
                    selectPhotoTab(PhotoTab.entries[(it.tab.ordinal + 1) % PhotoTab.entries.size])
                }

            is WorldAction.PickPose -> photoUpdate { it.copy(pose = action.pose) }

            is WorldAction.PickFilter -> photoUpdate { ui ->
                if (ui.filters.any { it.value == action.filter }) ui.copy(filter = action.filter) else ui
            }

            is WorldAction.PickFrame -> photoUpdate { ui ->
                if (ui.frames.any { it.value == action.frame }) ui.copy(frame = action.frame) else ui
            }

            is WorldAction.AddSticker -> addSticker(action.kind)

            is WorldAction.MoveSticker -> photoUpdate { ui ->
                ui.withSticker(action.index) { it.copy(x = action.x.coerceIn(0f, 1f), y = action.y.coerceIn(0f, 1f)) }
            }

            is WorldAction.ResizeSticker -> photoUpdate { ui ->
                ui.withSticker(action.index) {
                    it.copy(scale = action.scale.coerceIn(STICKER_MIN_SCALE, STICKER_MAX_SCALE))
                }
            }

            is WorldAction.SelectSticker -> photoUpdate { ui ->
                ui.copy(selected = action.index?.takeIf { it in ui.stickers.indices })
            }

            is WorldAction.RemoveSticker -> photoUpdate { ui ->
                if (action.index !in ui.stickers.indices) {
                    ui
                } else {
                    ui.copy(stickers = ui.stickers.filterIndexed { i, _ -> i != action.index }, selected = null)
                }
            }

            WorldAction.HidePhotoControls -> photoUpdate { it.copy(controlsHidden = true) }

            WorldAction.ShowPhotoControls -> photoUpdate { it.copy(controlsHidden = false) }

            is WorldAction.Shutter -> shutter(action.shot, action.png)

            WorldAction.TakeAnother -> photoUpdate { it.copy(card = null) }

            WorldAction.PhotoCardAlbum, WorldAction.OpenAlbum -> openAlbum()

            WorldAction.CloseAlbum -> closeAlbum()

            WorldAction.ShowOlderPhotos -> {
                albumUpdate { it.copy(shown = it.shown + ALBUM_PAGE) }
                loadAlbumFiles()
            }

            is WorldAction.OpenAlbumPhoto -> {
                albumUpdate { it.copy(openId = action.id, framing = false) }
                loadAlbumFiles()
            }

            WorldAction.CloseAlbumPhoto -> albumUpdate { it.copy(openId = null, framing = false) }

            is WorldAction.SetPhotoMark -> {
                albumUpdate { it.copy(mark = action.on) }
                settings?.let { repo -> viewModelScope.launch { repo.update { s -> s.copy(photoMark = action.on) } } }
            }

            is WorldAction.ShowFrameChoices -> albumUpdate { it.copy(framing = action.show && it.openId != null) }

            is WorldAction.FrameAlbumPhoto -> albumAct(FRAMED_OVERNIGHT) { Action.FramePhoto(it, action.size) }

            WorldAction.SendAlbumPhotoToDaily -> albumAct(SENT_TO_DAILY) { Action.SendToDaily(it) }

            WorldAction.EnterAlbumPhoto -> albumAct(PHOTO_ENTERED) { Action.EnterPhoto(it) }

            is WorldAction.AskDeletePhoto -> albumUpdate { album ->
                if (game.game.value?.player?.photo(action.id) != null) album.copy(deleting = action.id) else album
            }

            is WorldAction.AnswerDeletePhoto -> answerDelete(action.delete)

            is WorldAction.FileAlbumPhoto -> fileAlbumPhoto(action.kind)

            is WorldAction.PhotoFileDone -> photoFileDone(action)

            WorldAction.Back -> back()

            WorldAction.OpenDecorate -> if (state.value.canDecorate) {
                // The morning card is put away, as the first step would (D-604).
                local.update { it.copy(morning = null) }
                decorating.value = Decorating()
                // The box shows each frame's photo small (CTL-955).
                game.game.value?.player?.furniture?.let { f -> loadPhotoFiles(f.framed.map { it.photoId }) }
            }

            is WorldAction.TakeFromBox -> takeFromBox(action.kind)

            is WorldAction.TakeFrame -> takeFrame(action.frameId)

            is WorldAction.HoverPiece -> hover(action.tile)

            is WorldAction.DecorateTap -> decorateTap(action.tile)

            WorldAction.FlipPiece -> decorating.update { d ->
                d?.held?.let { d.copy(held = it.copy(flipped = !it.flipped)) } ?: d
            }

            WorldAction.PlacePiece -> placePiece()

            WorldAction.StorePiece -> storePiece()

            WorldAction.CloseDecorate -> closeDecorate()

            WorldAction.OpenPause -> if (canPause()) paused.value = Paused()

            WorldAction.Resume -> paused.value = null

            WorldAction.OpenControls -> when {
                paused.value != null -> paused.update { it?.copy(controls = true, fromMenu = true) }
                canPause() -> paused.value = Paused(controls = true, fromMenu = false)
            }

            WorldAction.OpenSettings -> if (paused.value?.saving == false) local.update { it.copy(openSettings = true) }

            WorldAction.SettingsOpened -> local.update { it.copy(openSettings = false) }

            WorldAction.SaveAndQuit -> saveAndQuit(exit = false)

            WorldAction.QuitToDesktop -> saveAndQuit(exit = true)

            WorldAction.OpenLeaveGame -> {
                val running = game.game.value
                val server = running?.server
                if (running != null && server != null && !server.youAreHost && paused.value?.saving == false) {
                    paused.update { it?.copy(leave = LeaveChoice.startFor(running.player)) }
                }
            }

            is WorldAction.ToggleHelper -> paused.update { menu ->
                val choice = menu?.leave?.takeIf { !it.leaving } ?: return@update menu
                menu.copy(leave = choice.toggled(action.kind))
            }

            WorldAction.ConfirmLeave -> leaveGame()

            WorldAction.OpenPlayers -> if (game.game.value?.server != null && paused.value?.saving == false) {
                paused.update { it?.copy(players = true, leave = null) }
            }

            is WorldAction.OpenPlayerCard -> openPlayerCard(action.playerId)

            WorldAction.ClosePlayerCard -> local.update { it.copy(playerCardView = null) }

            is WorldAction.SetCardOrderAmount -> cardView {
                it.copy(
                    amounts =
                        it.amounts + (action.orderId to action.amount),
                )
            }

            is WorldAction.FillCardOrder -> fillCardOrder(action.orderId)

            WorldAction.WaveAtPlayer -> waveAtPlayer()

            WorldAction.ToggleMutePlayer -> toggleMute()

            is WorldAction.AskHostMove -> if (state.value.playerCard?.hostTools == true) {
                cardView { it.copy(confirm = action.move) }
            }

            is WorldAction.AnswerHostMove -> answerHostMove(action.confirm)

            WorldAction.OpenHostScreen -> if (game.game.value?.server?.youAreHost == true) {
                local.update { it.copy(openHostScreen = true) }
            }

            WorldAction.HostScreenOpened -> {
                paused.value = null
                local.update { it.copy(openHostScreen = false, playerCardView = null) }
            }

            WorldAction.CloseAwayCard -> viewModelScope.launch { game.awayNightsSeen() }

            WorldAction.OpenChat -> openChat()

            WorldAction.CloseChat -> chatView { ChatView() }

            is WorldAction.Say -> sayFromTray(action.say)

            is WorldAction.ChooseSellGood -> selling {
                SellingForm(action.itemId, action.quality, alsoPost = it.alsoPost)
            }

            is WorldAction.SetSellAmount -> selling { it.copy(quantity = action.quantity) }

            is WorldAction.SetSellPrice -> selling { it.copy(price = action.price) }

            is WorldAction.SetSellAlsoPost -> selling { it.copy(alsoPost = action.alsoPost) }

            WorldAction.SaySelling -> saySelling()

            WorldAction.CloseSelling -> chatView { ChatView() }

            WorldAction.OpenChatLog -> if (state.value.chat.active) chatView { ChatView(log = true) }

            WorldAction.CloseChatLog -> chatView { ChatView() }

            is WorldAction.FindChatOrder -> findChatOrder(action.lineId)
        }
    }

    private fun chatView(change: (ChatView) -> ChatView) = local.update { it.copy(chatView = change(it.chatView)) }

    private fun cardView(change: (PlayerCardView) -> PlayerCardView) =
        local.update { ui -> ui.copy(playerCardView = ui.playerCardView?.let(change)) }

    /**
     * A player's card (CTL-992): on a server, from the map or a bubble while nothing else is open (the chat's rule), or
     * from Players in the pause menu.
     */
    private fun openPlayerCard(playerId: String) {
        val running = game.game.value ?: return
        if (running.server == null || running.state.players.none { it.id == playerId }) return
        val fromPlayers = paused.value?.players == true
        val ui = state.value
        if (!fromPlayers && (!ui.chat.button || ui.sheetOpen || ui.haggle != null || ui.chat.tray != null)) return
        local.update { it.copy(playerCardView = PlayerCardView(playerId, fromPlayers = fromPlayers)) }
    }

    /** The card's order [orderId] filled as the board's cards are ([fillBoardOrder]); a refusal toasts the reason. */
    private fun fillCardOrder(orderId: Int) {
        val card = state.value.playerCard?.orders?.firstOrNull { it.orderId == orderId } ?: return
        if (!card.enabled) {
            card.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val amount = card.amount
        val what = amountOf(card.itemId, amount)
        shopAct(Action.FillOrder(orderId, amount), ::boardRefusal) { before, after ->
            cardView { it.copy(amounts = it.amounts - orderId) }
            if (card.side == OrderSide.SELL) {
                "Bought $what from ${card.who} for ${pesos(before.player.cash - after.player.cash)}."
            } else {
                "Sold $what to ${card.who} for ${pesos(after.player.cash - before.player.cash)}."
            }
        }
    }

    /** The card's **Wave**: the wave emote said (the limiter's toast when too soon). */
    private fun waveAtPlayer() {
        val card = state.value.playerCard?.takeIf { it.canWave } ?: return
        viewModelScope.launch {
            val refusal = game.say(ChatSaid(ChatSay.WAVE)).refusalLine()
            if (refusal != null) toast(refusal, ToastType.Warning) else toast(wavedToast(card.name), ToastType.Positive)
        }
    }

    /** The card's **Mute** / **Unmute**: kept in settings.json for this world (nothing without a settings store). */
    private fun toggleMute() {
        val card = state.value.playerCard?.takeIf { it.canMute } ?: return
        val worldId = game.game.value?.server?.worldId ?: return
        val repo = settings ?: return
        val mute = !card.muted
        viewModelScope.launch {
            repo.update { it.withMuted(worldId, card.playerId, mute) }
            toast(if (mute) mutedToast(card.name) else unmutedToast(card.name), ToastType.Info)
        }
    }

    /** The host's answer: Kick sends the device away, Ban bans and kicks it (ServerGames); the card closes. */
    private fun answerHostMove(confirm: Boolean) {
        val card = state.value.playerCard ?: return
        val move = card.confirm?.move ?: return
        if (!confirm) {
            cardView { it.copy(confirm = null) }
            return
        }
        val deviceId = game.game.value?.state?.players?.firstOrNull { it.id == card.playerId }?.deviceId ?: return
        val host = serverGames ?: return
        local.update { it.copy(playerCardView = null) }
        viewModelScope.launch {
            when (move) {
                HostMove.KICK -> {
                    host.kick(deviceId)
                    toast(kickedToast(card.name), ToastType.Info)
                }

                HostMove.BAN -> {
                    val refusal = host.ban(deviceId)
                    if (refusal == null) {
                        toast(bannedToast(card.name), ToastType.Info)
                    } else {
                        toast(cantBanToast(card.name), ToastType.Warning)
                    }
                }
            }
        }
    }

    private fun selling(change: (SellingForm) -> SellingForm) = chatView { view ->
        view.selling?.let { view.copy(selling = change(it)) } ?: view
    }

    /** The chat button or T (CTL-991): the tray opens, or closes when it is open. Never over a sheet, card or choice. */
    private fun openChat() {
        val ui = state.value
        if (ui.chat.tray != null) {
            chatView { ChatView() }
        } else if (ui.chat.button && !ui.sheetOpen && ui.haggle == null && ui.caveIn == null && ui.pause == null) {
            chatView { ChatView(tray = true) }
        }
    }

    /** What a refused [ChatSent] says in a toast (null: it was sent). */
    private fun ChatSent.refusalLine(): String? = when (this) {
        ChatSent.Sent -> null
        is ChatSent.TooSoon -> CHAT_TOO_SOON_TOAST
        ChatSent.NotConnected -> CHAT_NOT_CONNECTED_TOAST
        ChatSent.Invalid -> CHAT_INVALID_TOAST
    }

    /** A tray tile or chip: sends it and closes the tray; refused it stays and toasts; **Selling…** opens its sheet. */
    private fun sayFromTray(say: ChatSay) {
        if (state.value.chat.tray == null) return
        if (say == ChatSay.SELLING) {
            chatView { ChatView(selling = SellingForm()) }
            return
        }
        viewModelScope.launch {
            val refusal = game.say(ChatSaid(say)).refusalLine()
            if (refusal != null) toast(refusal, ToastType.Warning) else chatView { ChatView() }
        }
    }

    /**
     * Selling…'s **Say it** (CTL-991): says the good, quality and price; once it is sent the sheet closes and, with
     * **Also post it on the board**, the 1-day sell order goes through the engine (a refusal toasts as the board's
     * Post tab does). A refused line (the limiter) posts nothing and keeps the sheet.
     */
    private fun saySelling() {
        val sheet = state.value.chat.selling ?: return
        val itemId = sheet.itemId
        val quality = sheet.quality
        if (itemId == null || quality == null || !sheet.enabled) {
            (sheet.why ?: sheet.empty)?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val refusal = game.say(ChatSaid(ChatSay.SELLING, itemId, quality, sheet.price)).refusalLine()
            if (refusal != null) {
                toast(refusal, ToastType.Warning)
                return@launch
            }
            chatView { ChatView() }
            if (sheet.alsoPost) {
                val post = Action.PostOrder(itemId, sheet.quantity, sheet.price, days = 1, side = OrderSide.SELL)
                shopAct(post, ::boardRefusal) { _, _ ->
                    "Posted: Selling ${amountOf(itemId, sheet.quantity)} at ${pesos(sheet.price)}/${sheet.unit} " +
                        "today only. Fee ${pesos(sheet.feePesos)}."
                }
            }
        }
    }

    /**
     * The chat log's **Find** (CTL-991): the board's Orders, Selling, at the speaker's newest open sell order of that
     * good (the order first and marked); with none open a toast says so and the log stays.
     */
    private fun findChatOrder(lineId: Long) {
        val running = game.game.value ?: return
        val line = running.server?.chat?.firstOrNull { it.id == lineId } ?: return
        val itemId = line.said?.item ?: return
        val order = running.state.board
            .filter { it.playerId == line.playerId && it.side == OrderSide.SELL && it.itemId == itemId }
            .filter { it.quantity > 0 }
            .maxByOrNull { it.id }
        if (order == null) {
            toast(noChatOrderToast(line.name, itemId), ToastType.Warning)
            return
        }
        local.update {
            it.copy(
                chatView = ChatView(),
                boardView = BoardView(tab = BoardTab.Orders, filter = BoardFilter.Selling, focus = order.id),
            )
        }
    }

    /** Esc or Back (D-802): the innermost thing open goes first; with nothing open, the pause menu. */
    private fun back() {
        val ui = state.value
        val menu = paused.value
        when {
            // CTL-992: the card's question, then the card (back to Players when it came from there).
            ui.playerCard?.confirm != null -> cardView { it.copy(confirm = null) }

            ui.playerCardView != null -> local.update { it.copy(playerCardView = null) }

            menu?.saving == true || menu?.leave?.leaving == true -> Unit

            menu?.leave != null || menu?.players == true -> paused.value = Paused()

            menu != null -> paused.value = if (menu.controls && menu.fromMenu) Paused() else null

            // Photo mode closes by steps (CTL-953): the card, a selected sticker, then the mode.
            ui.photo != null -> photoUpdate { photo ->
                val album = photo.album
                when {
                    album != null -> when {
                        album.deleting != null -> photo.copy(album = album.copy(deleting = null))
                        album.framing -> photo.copy(album = album.copy(framing = false))
                        album.openId != null -> photo.copy(album = album.copy(openId = null))
                        else -> photo.copy(album = null, tab = photo.tab.outOfAlbum())
                    }

                    photo.card != null -> photo.copy(card = null)

                    photo.selected != null -> photo.copy(selected = null)

                    else -> null
                }
            }

            // A heart scene asks before it is left (CTL-896); Back again keeps watching.
            ui.heartScene != null ->
                onAction(
                    if (ui.heartScene.leaving) WorldAction.ConfirmLeaveScene(false) else WorldAction.LeaveHeartScene,
                )

            // Decorate mode closes (as Done) before the menu opens (CTL-856).
            decorating.value != null -> closeDecorate()

            // A haggler or a cave-in waits for its answer (the cave-in's are the only actions let through above).
            ui.haggle != null || ui.caveIn != null -> Unit

            // The night cards and the pass-out choice have their own buttons.
            ui.wake != null || ui.night != null || ui.injury != null -> Unit

            // CTL-974: the retire flow's cards: Not now, Done (the look is kept) and OK.
            ui.newGeneration != null -> onAction(WorldAction.DismissNewGeneration)

            ui.lookSheet != null -> onAction(WorldAction.FinishLook)

            ui.retire != null -> onAction(WorldAction.CloseRetire)

            // The stray's and the arrival's cards have their own buttons (CTL-908, CTL-917): Back doesn't answer them.
            ui.stray != null || ui.childArrival != null -> Unit

            // CTL-972: the own-life confirm goes back to the choices; the choice itself has its own buttons.
            ui.futureChoice?.confirming == true -> onAction(WorldAction.FutureCancelOwnLife)

            ui.futureChoice != null -> Unit

            // The start-family card closes first (CTL-917).
            ui.startFamily != null -> onAction(WorldAction.CloseFamily)

            ui.licenseTest != null -> onAction(WorldAction.CloseLicenseTest)

            ui.tradesCourse != null -> onAction(WorldAction.CloseTradesCourse)

            ui.franchiseCard != null -> onAction(WorldAction.CloseFranchise)

            ui.routeFranchiseCard != null -> onAction(WorldAction.CloseRouteFranchise)

            // CTL-1015: Back on the trip card stays home (nothing was sent).
            ui.jeepneyTrip != null -> local.update { it.copy(jeepneyTripHour = null) }

            // CTL-1009: Back on the drive card goes back to the passenger; on the passenger card it passes.
            ui.passengerCard?.drive != null -> local.update { it.copy(driving = null) }

            ui.passengerCard != null -> onAction(WorldAction.PassPassenger(ui.passengerCard.passengerId))

            ui.breakdown != null -> onAction(WorldAction.WalkItHome)

            ui.sickCard != null -> onAction(WorldAction.CloseSickCard)

            ui.scorchedCard != null -> onAction(WorldAction.CloseScorchedCard)

            ui.lateSleep != null -> onAction(WorldAction.ConfirmLateSleep(sleep = false))

            ui.mealConfirm != null -> onAction(WorldAction.ConfirmMeal(eat = false))

            ui.skipConfirm -> onAction(WorldAction.ConfirmSkip(skip = false))

            ui.takeDown != null -> onAction(WorldAction.ConfirmTakeDown(takeDown = false))

            ui.store?.endLease != null -> onAction(WorldAction.ConfirmEndLease(end = false))

            ui.rentStall != null -> onAction(WorldAction.ConfirmRentStall(rent = false))

            ui.shift != null -> onAction(WorldAction.DismissShift)

            // The mini-game closes first (CTL-868), then the sheet under it.
            ui.contest?.play != null -> onAction(WorldAction.CancelContestRun)

            ui.goalsOpen -> onAction(WorldAction.CloseGoals)

            // A good's large chart goes back to the Prices list first (CTL-825), then the app to the home.
            ui.phone is PhoneSheet.MarketApp && ui.phone.market.selected != null ->
                onAction(WorldAction.SelectMarketGood(null))

            // An opened guide day goes back to the guide's list first (CTL-857), then the app to the home.
            ui.phone is PhoneSheet.GuideApp && ui.phone.guide.open != null -> onAction(WorldAction.OpenGuideDay(null))

            // An opened entry goes back to the grid first (CTL-946), then the app to the home.
            ui.phone is PhoneSheet.CollectionApp && ui.phone.book.entry != null -> onAction(
                WorldAction.OpenBookEntry(null),
            )

            // An opened thread goes back to the Messages list first (CTL-858), then the app to the home.
            ui.phone is PhoneSheet.MessagesApp && ui.phone.messages.open != null ->
                onAction(WorldAction.CloseMessagesThread)

            // An opened profile goes back to the People list first (CTL-864), then the app to the home.
            ui.phone is PhoneSheet.PeopleApp && ui.phone.people.isOpen -> onAction(WorldAction.OpenPerson(null))

            // The Fund board goes back from a line to the lines (CTL-935), then the phone's to the Bank app.
            ui.phone is PhoneSheet.FundBoardApp -> onAction(WorldAction.FundBoardBack)

            ui.phone != null && ui.phone !is PhoneSheet.Home -> onAction(WorldAction.PhoneBackToHome)

            // The ask-out card is answered first (CTL-900), then the date sheet and the picker go back to the talk box.
            ui.askOut != null -> onAction(WorldAction.ConfirmAskOut(ask = false))

            ui.propose != null -> onAction(WorldAction.ConfirmPropose(propose = false))

            ui.breakUp != null -> onAction(WorldAction.ConfirmBreakUp(breakUp = false))

            ui.leavePost != null -> onAction(WorldAction.ConfirmLeavePost(leave = false))

            ui.separate != null -> onAction(WorldAction.ConfirmSeparate(separate = false))

            ui.teachSheet != null -> onAction(WorldAction.CloseTeach)

            ui.storyBuilder != null -> onAction(WorldAction.CloseStory)

            ui.talk?.pitch != null -> onAction(WorldAction.ClosePitch)

            ui.choreSheet != null -> onAction(WorldAction.CloseChore)

            ui.dateSheet != null -> onAction(WorldAction.CloseDate)

            ui.weddingSheet != null -> onAction(WorldAction.CloseWedding)

            // The gift picker goes back to the talk box first (CTL-863).
            ui.gift != null -> onAction(WorldAction.CloseGift)

            ui.fundBoard?.open != null -> onAction(WorldAction.FundBoardBack)

            ui.townBoard != null -> onAction(WorldAction.CloseTownBoard)

            // An opened plaque goes back to the Hall of Fame's list first (CTL-949).
            ui.hallOfFame?.open != null -> onAction(WorldAction.SelectPlaque(null))

            // A rate's page and the project page go back to the desk's rows first (CTL-939).
            ui.chiefDesk != null && ui.chiefDesk.page != DeskPage.Home -> onAction(WorldAction.ChiefDeskBack)

            // The filing sheet and the ballot go back to the offices first (CTL-937).
            ui.offices != null && ui.offices.page != OfficesPage.Home -> onAction(WorldAction.OfficesBack)

            // CTL-991: Selling…, the chat log, then the tray.
            ui.chat.selling != null -> onAction(WorldAction.CloseSelling)

            ui.chat.log != null -> onAction(WorldAction.CloseChatLog)

            ui.chat.tray != null -> onAction(WorldAction.CloseChat)

            ui.sheetOpen -> onAction(WorldAction.CloseSheet)

            else -> paused.value = Paused()
        }
    }

    /** The menu doesn't open over a haggle, a cave-in, the pass-out choice or the night summary (D-802). */
    private fun canPause(): Boolean {
        val ui = state.value
        return ui.hud != null && ui.awayCard == null && ui.haggle == null && ui.caveIn == null && ui.wake == null &&
            ui.night == null &&
            ui.lateSleep == null && ui.heartScene == null && ui.photo == null && !ui.left
    }

    /**
     * The leave sheet's Leave (CTL-990, D-1003): the helpers ticked are hired, the player goes away through the session
     * ([Action.SetAway] for this device), and the game closes to the title. A refusal or a lost connection keeps the
     * game and says so.
     */
    private fun leaveGame() {
        val menu = paused.value ?: return
        val choice = menu.leave ?: return
        if (choice.leaving) return
        val running = game.game.value ?: return
        val device = running.player.deviceId ?: return
        paused.value = menu.copy(leave = choice.copy(leaving = true))
        viewModelScope.launch {
            val h = choice.helpers
            val hired = game.act(Action.HireHelpers(h.farmhand, h.animalKeeper, h.stallKeeper))
            val away = if (hired?.accepted == true) game.act(Action.SetAway(device, true)) else null
            if (away?.accepted != true) {
                paused.update { it?.copy(leave = it.leave?.copy(leaving = false)) }
                toast(LEAVE_FAILED, ToastType.Warning)
                return@launch
            }
            game.close()
            paused.value = null
            local.update { it.copy(left = true) }
        }
    }

    /** Save and quit, or Quit to desktop: saved first; a save that fails keeps the game running and says so. */
    private fun saveAndQuit(exit: Boolean) {
        val menu = paused.value ?: return
        if (menu.saving) return
        paused.value = menu.copy(saving = true)
        viewModelScope.launch {
            if (!game.save()) {
                paused.update { it?.copy(saving = false) }
                toast("Couldn't save. Your game is still running.", ToastType.Warning)
                return@launch
            }
            game.close()
            paused.value = null
            local.update { it.copy(left = true, exit = exit) }
        }
    }

    /** Gets on [kind] or off (CTL-1001): outdoors only; the first ride toasts the crossing time (VM memory). */
    private fun ride(kind: VehicleKind?) {
        val on = kind != null
        if (on && local.value.map?.id !in OUTDOOR_MAPS) {
            toast(RIDE_OUTDOORS, ToastType.Warning)
            return
        }
        viewModelScope.launch {
            val running = game.game.value ?: return@launch
            val outcome = game.act(Action.RideVehicle(kind)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            if (on && rideToasted.add(kind!!)) {
                toast(firstRideToast(running.state.tunables, kind!!), ToastType.Positive)
            }
        }
    }

    private fun moved(tile: Tile) {
        val from = local.value.tile
        if (tile == from) return
        // The first step puts the landfall card away (D-206), else the morning card (D-604).
        local.update { ui ->
            val facing = from?.let { Facing.of(it, tile) } ?: ui.facing
            if (ui.contestResults != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, contestResults = null)
            } else if (ui.photoContestResults != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, photoContestResults = null)
            } else if (ui.fairResults != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, fairResults = null)
            } else if (ui.electionResults != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, electionResults = null)
            } else if (ui.setComplete.isNotEmpty() && ui.night == null) {
                ui.copy(tile = tile, facing = facing, setComplete = emptyList())
            } else if (ui.townLevelUp != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, townLevelUp = null)
            } else if (ui.landfall != null && ui.night == null) {
                ui.copy(tile = tile, facing = facing, landfall = null)
            } else {
                ui.copy(tile = tile, facing = facing, morning = null)
            }
        }
        // CTL-1001: a bicycle that isn't worn crosses more tiles for each minute walked (tilesPerWalk).
        tilesWalked++
        game.game.value?.let { running ->
            if (tilesWalked >= tilesPerWalk(running.player, running.state.tunables, running.state.wetToday)) {
                tilesWalked = 0
                viewModelScope.launch { game.act(Action.Walk(1)) }
            }
        }
        // The host hears where you are (CTL-989); offline nothing is sent.
        local.value.map?.let { shown -> viewModelScope.launch { game.moved(shown.id, tile.x, tile.y) } }
        doorAt(tile)?.let(::goThrough)
    }

    /**
     * Every AI neighbour at the player's clock on [map] (CTL-877): where it is, drawn or not. Empty until the village is
     * loaded.
     */
    private fun neighboursNow(running: RunningGame, map: TiledMap?): List<NeighbourUi> {
        map ?: return emptyList()
        val (village, villageGrid) = maps[VILLAGE] ?: return emptyList()
        val grid = maps[map.id]?.second ?: return emptyList()
        val places = neighbourPlaces?.takeIf { it.village === village }
            ?: NeighbourPlaces(village, villageGrid).also { neighbourPlaces = it }
        return neighboursAt(running.state, running.neighborSteps, places, map, grid, running.player.clock)
    }

    /**
     * The scheduled villagers at the player's clock on [map] (CTL-878): where each is, drawn or not. Empty until the
     * village is loaded.
     */
    private fun villagersNow(running: RunningGame, map: TiledMap?): List<VillagerUi> {
        map ?: return emptyList()
        val (village, villageGrid) = maps[VILLAGE] ?: return emptyList()
        val grid = maps[map.id]?.second ?: return emptyList()
        val places = neighbourPlaces?.takeIf { it.village === village }
            ?: NeighbourPlaces(village, villageGrid).also { neighbourPlaces = it }
        val spouse = running.player.spouse?.takeIf { it.movedIn }?.villagerId
        return villagersAt(running.state, places, map, grid, running.player.clock, spouse)
    }

    /** The village as the neighbours walk it, for the village map (null before it is loaded). */
    private fun villagePlaces(): NeighbourPlaces? {
        val (village, villageGrid) = maps[VILLAGE] ?: return null
        return neighbourPlaces?.takeIf { it.village === village }
            ?: NeighbourPlaces(village, villageGrid).also { neighbourPlaces = it }
    }

    /** The search tile of each lost thing on the board (CTL-960), on the village map only. */
    private fun searchTiles(world: GameState, map: TiledMap): Map<String, Tile> {
        if (map.id != VILLAGE) return emptyMap()
        val places = villagePlaces()?.takeIf { it.village === map } ?: return emptyMap()
        return world.findPlaces().mapNotNull { place -> places.placeTile(place)?.let { place to it } }.toMap()
    }

    /** The river's clean-up tile while it is polluted (CTL-1027), on the village map only. */
    private fun cleanUpTiles(world: GameState, map: TiledMap): Map<String, Tile> {
        if (map.id != VILLAGE || !world.polluted()) return emptyMap()
        val places = villagePlaces()?.takeIf { it.village === map } ?: return emptyMap()
        return places.placeTile(CLEAN_UP_PLACE)?.let { mapOf(CLEAN_UP_PLACE to it) }.orEmpty()
    }

    /** The spot tile of each place where the player took a repair request (CTL-1020), on the village map only. */
    private fun repairTiles(world: GameState, player: Player, map: TiledMap): Map<String, Tile> {
        if (map.id != VILLAGE) return emptyMap()
        val places = villagePlaces()?.takeIf { it.village === map } ?: return emptyMap()
        return world.repairPlaces(player).mapNotNull { place -> places.placeTile(place)?.let { place to it } }.toMap()
    }

    /**
     * The tile of [world]'s haul stop for the player (CTL-1016) on [map]: a village place's search tile, or the quarry
     * map's arrive spawn for a quarry load.
     */
    private fun haulTiles(world: GameState, map: TiledMap): Map<String, Tile> {
        val running = game.game.value ?: return emptyMap()
        val place = world.haulStop(running.player) ?: return emptyMap()
        val tile = when {
            place == HAUL_QUARRY -> quarryHaulTile(map).takeIf { map.id == QUARRY_MAP }
            map.id != VILLAGE -> null
            else -> villagePlaces()?.takeIf { it.village === map }?.placeTile(place)
        }
        return tile?.let { mapOf(place to it) }.orEmpty()
    }

    /** What the context button offers: a thing or door in reach first (D-603's order), else a plot. */
    private fun target(
        running: RunningGame,
        map: TiledMap,
        tile: Tile,
        facing: Facing,
        held: Tool?,
        neighbours: List<NeighbourUi>,
        villagers: List<VillagerUi>,
        homePet: HomePetUi?,
        homeChildren: List<HomeChildUi>,
    ): InReach? {
        val player = running.player
        val people = map.villagerThings(running.state.clerksOn(map, player.clock, villagers)) +
            map.neighbourThings(neighbours) + map.petThings(homePet) + map.childThings(homeChildren) +
            map.searchThings(searchTiles(running.state, map)) +
            map.repairThings(repairTiles(running.state, player, map))
        val fixShown = running.state.fixSpotsShown()
        val hidden = { thing: Interactable ->
            thing.minedOut(player) || thing.fixSpot?.let { it !in fixShown } == true ||
                (thing.kind == PET && homePet == null)
        }
        // CTL-904: on the wedding day at its place the Wedding verb wins over everything in reach for its two hours.
        running.state.weddingVerb(player, map, tile)?.let { return it }
        // CTL-1016: on or beside the haul's tile, Load / Deliver wins over whatever else stands at the place.
        map.haulThings(haulTiles(running.state, map)).firstOrNull { it.beside(map, tile) }?.let { thing ->
            running.state.haulVerb(player, thing.haulSpot.orEmpty())?.let { return it.copy(interactable = thing) }
        }
        // CTL-1027: on or beside the river's clean-up tile, Clean up wins over the river's fishing spot.
        map.cleanUpThings(cleanUpTiles(running.state, map)).firstOrNull { it.beside(map, tile) }?.let { spot ->
            val nearest = inReach(map, tile, player.clock, hidden, people)
            if (nearest == null || nearest.interactable?.fishingSpot != null) {
                return running.state.cleanUpVerb(player).copy(interactable = spot)
            }
        }
        inReach(map, tile, player.clock, hidden, people)?.let { near ->
            if (near.verb == Verb.Stall && player.stall == null) {
                return near.copy(blocked = Blocked("No stall", "You don't lease a stall. The Village Hall rents them."))
            }
            // A fishing spot: the water tile in front is the target, the engine says whether a cast may start.
            val thing = near.interactable
            thing?.fishingSpot?.let { spot ->
                return running.state.fishVerb(player, spot).copy(interactable = map.waterTile(thing, tile, facing))
            }
            if (near.verb == Verb.Traps) return running.state.trapsVerb(player).copy(interactable = thing)
            when (near.verb) {
                // CTL-1009: on a tricycle with a franchise the stop is the terminal (Join line, then Wait).
                // CTL-1015: on the jeepney with the route franchise it is the trip's stop (Drive 9:00 trip).
                // CTL-1021: a player's broken vehicle you took to fix waits at the village stop: Repair first.
                Verb.Travel -> return (
                    running.state.repairVerb(player, TERMINAL_PLACE).takeUnless { player.mining.atQuarry }
                        ?: running.state.jeepneyVerb(player)
                        ?: running.state.terminalVerb(player)
                        ?: running.state.stopVerb(player)
                    )
                    .copy(interactable = thing)

                Verb.Break -> return running.state.rockVerb(player).copy(interactable = thing)

                Verb.Cart -> return running.state.cartVerb(player).copy(interactable = thing)

                // CTL-1019: from 18:00 to 18:30 on the Trades course the desk's button is the evening class.
                Verb.Pass -> return (running.state.classVerb(player) ?: passDeskVerb()).copy(interactable = thing)

                Verb.Build -> return running.state.buildVerb(player).copy(interactable = thing)

                Verb.Cave -> return running.state.caveMouthVerb(player).copy(interactable = thing)

                // CTL-878: the forge and the junkshop work only while Ramon and Joel are at them.
                Verb.Smelt -> return running.state.forgeVerb(player).awayFrom(villagers, "ramon", Haunt.FORGE)
                    .copy(interactable = thing)

                Verb.Sell -> return running.state.junkshopVerb(player).awayFrom(villagers, "joel", Haunt.JUNKSHOP)
                    .copy(interactable = thing)

                Verb.FeedAll -> return running.state.feedAllVerb(player).copy(interactable = thing)

                Verb.Cook -> return running.state.cookVerb(player).copy(interactable = thing)

                // CTL-908: the pet's tile (or its bed) opens the care sheet; Disabled once it was cared for today.
                Verb.Pet -> return running.state.petVerb(player).copy(interactable = thing)

                Verb.Fix -> thing?.fixSpot?.let { spot ->
                    return running.state.fixVerb(player, spot).copy(interactable = thing)
                }

                // CTL-960: the search spot of a lost thing.
                Verb.Search -> thing?.searchPlace?.let { place ->
                    return running.state.findVerb(player, place).copy(interactable = thing)
                }

                // CTL-1020: the place of a repair request you took.
                Verb.Repair -> thing?.repairPlace?.let { place ->
                    running.state.repairVerb(player, place)?.let { return it.copy(interactable = thing) }
                }

                // CTL-927: a festival stall slot is Rent (free), Stall (yours) or Disabled with why.
                Verb.Rent -> thing?.festivalSlot?.let { slot ->
                    return running.state.festivalStallVerb(player, slot).copy(interactable = thing)
                }

                else -> Unit
            }
            // A counter is Closed outside its owner's hours (D-702).
            val counter = near.interactable?.counter ?: return near
            // An open counter's owner is there to talk to (the box offers Shop); a closed one stays Closed.
            val closed = running.state.closedWith(counter, player.clock, villagers)
            return if (closed == null) near.copy(verb = Verb.Talk) else near.copy(blocked = closed)
        }
        return plotInReach(map, tile, facing, player.plots.size)?.let { thing ->
            plotVerb(running.state, player, checkNotNull(thing.plotIndex), held).copy(interactable = thing)
        }
    }

    private fun use(target: InReach) {
        target.blocked?.let {
            toast(it.detail, ToastType.Warning)
            return
        }
        val plot = target.plot
        when (target.verb) {
            Verb.Sleep -> sleep()

            Verb.Enter -> target.door?.let(::goThrough)

            Verb.Shop, Verb.Talk -> target.interactable?.let { thing ->
                if (thing.kind == CONTEST) {
                    openContest()
                    return@let
                }
                val counter = thing.counter
                val who = counter?.let { shopkeeper(it).villagerId } ?: thing.villagerId ?: thing.childId
                if (who != null) startTalk(who, counter) else thing.neighbourId?.let(::startNeighbourTalk)
            }

            Verb.Stall -> if (target.interactable?.kind == FESTIVAL_STALL) {
                local.update { it.copy(festivalStallView = FestivalStallView()) }
            } else {
                stallVisit.value = StallVisit()
            }

            Verb.Rent -> target.interactable?.festivalSlot?.let { slot ->
                val running = game.game.value ?: return@let
                local.update { it.copy(rentStall = running.state.rentStallUi(slot)) }
            }

            Verb.Plant -> pickerPlot.value = plot

            Verb.Water -> if (plot != null) farm(target, Action.Water(plot))

            Verb.Harvest -> if (plot != null) farm(target, Action.Harvest(plot))

            Verb.PickEarly -> if (plot != null) farm(target, Action.EarlyHarvest(plot))

            Verb.Fish -> target.interactable?.fishingSpot?.let(::startCast)

            Verb.Traps -> local.update { it.copy(trapsOpen = true) }

            Verb.Travel -> local.update { it.copy(quarrySheet = QuarrySheet.Travel) }

            Verb.Pass -> local.update { it.copy(quarrySheet = QuarrySheet.Pass) }

            Verb.Cart -> local.update { it.copy(quarrySheet = QuarrySheet.Cart) }

            Verb.Break -> if (game.game.value?.player?.mining?.floor != null) caveSwing() else swing(target)

            Verb.Cave -> local.update { it.copy(quarrySheet = QuarrySheet.Cave) }

            Verb.Down -> caveAct(Action.DescendLadder, ladder = true)

            Verb.Smelt -> local.update { it.copy(orePlace = OrePlace.Blacksmith, forgeTab = ForgeTab.Smelt) }

            Verb.Sell -> local.update { it.copy(orePlace = OrePlace.Junkshop) }

            Verb.Fund -> local.update { it.copy(orePlace = OrePlace.Fund, fundTab = FundTab.Sell, donateAmount = null) }

            Verb.FeedAll -> feedAll()

            Verb.Jobs -> local.update { it.copy(jobsOpen = true, jobsTab = JobsTab.Jobs) }

            Verb.Board -> local.update { it.copy(boardView = BoardView()) }

            Verb.Cook -> local.update { it.copy(cookBatches = emptyMap()) }

            Verb.Build -> local.update { it.copy(workbenchOpen = true) }

            Verb.Class -> attendClass()

            Verb.Open -> local.update { it.copy(storageView = StorageView()) }

            Verb.Pet -> local.update { it.copy(petCareView = PetCareView()) }

            Verb.Snacks -> openFoodCart()

            Verb.Jeweler -> openJeweler()

            Verb.Read -> local.update { it.copy(hallOfFameView = HallOfFameView()) }

            Verb.Fix -> fixSpot(target)

            Verb.Search -> searchSpot(target)

            Verb.CleanUp -> cleanUpSpot(target)

            Verb.Repair -> repairSpot(target)

            Verb.Load -> haulAt(target)

            Verb.Deliver -> haulAt(target)

            Verb.Wedding -> startWedding()

            Verb.JoinLine -> joinLine()

            Verb.WaitRider -> waitRider()

            Verb.DriveTrip -> game.game.value?.let { running ->
                running.state.tunables.jeepneyTripAt(running.player.clock)?.let { hour ->
                    local.update { it.copy(jeepneyTripHour = hour) }
                }
            }

            else -> toast("${target.verb.label}: coming soon")
        }
    }

    /**
     * Starts a cast at [spot] (D-1101): the screen plays the wait, the bite and the timing bar; nothing reaches the
     * engine (nor moves the clock) until Reel in or Auto. A cast uses bait while the bag holds some.
     */
    private fun startCast(spot: FishingSpot) {
        val running = game.game.value ?: return
        val casting = CastingUi(
            spot = spot,
            place = spot.label(),
            bait = running.player.holdsBait,
            baitHeld = running.player.inventory.count(ItemIds.BAIT),
            perfectScore = running.state.tunables.fishing.perfectScore,
            serial = ++casts,
        )
        local.update { it.copy(casting = casting, catchCard = null) }
    }

    /** Reel in: the bar's [score] goes to the engine as the cast's timing (a perfect one at the engine's threshold). */
    private fun reelIn(score: Int) = castNow(CastTiming.Score(score.coerceIn(0, 100)))

    /**
     * Sends the cast under way with [timing]; a refusal toasts the engine's reason. A bite shows the catch card
     * (D-1101), no bite a toast with its XP; the floats and any level-up follow as for farming.
     */
    private fun castNow(timing: CastTiming) {
        val casting = local.value.casting ?: return
        local.update { it.copy(casting = null) }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.Cast(casting.spot, timing, casting.bait)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            val perfect = timing is CastTiming.Score && timing.value >= casting.perfectScore
            val card = after.state.catchCard(before.player, after.player, perfect)
            if (card == null) {
                toast(nothingBit(before.player, after.player))
            } else {
                lastSpot = casting.spot
                local.update { it.copy(catchCard = card) }
            }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
        }
    }

    /**
     * The trip from the travel sheet (D-1102): to the quarry or back, by jeep or on foot. The clock moves by the
     * engine; the map changes with it. A refusal toasts the engine's reason and the player stays where they are.
     */
    private fun travel(walk: Boolean, by: VehicleKind? = null) {
        val leaving = game.game.value?.player?.mining?.atQuarry ?: return
        local.update { it.copy(quarrySheet = null) }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val trip = if (leaving) Action.LeaveQuarry(walk, by) else Action.GoToQuarry(walk, by)
            val outcome = game.act(trip) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out on the road ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            if (leaving) arrive(VILLAGE, STOP_SPAWN) else arrive(QUARRY_MAP, QUARRY_SPAWN)
        }
    }

    /**
     * One swing at the rock in reach (D-1102): the engine rolls the good and the kilos; the floats show them
     * ("+4 Stone", "+3 Mining XP"). What didn't fit the carry went to the mine cart: a Warning toast says so.
     */
    private fun swing(target: InReach) {
        val tile = target.interactable?.let { thing -> local.value.map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y)) }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.MineNode) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != before.state.date) return@launch
            local.update {
                it.copy(
                    feedback = Feedback(
                        ++feedbacks,
                        floatsOf(before.player, after.player),
                        tile?.let { t ->
                            Fx(SWING_FX, t)
                        },
                    ),
                )
            }
            val sent = after.player.mining.storage.values.sum() - before.player.mining.storage.values.sum()
            if (sent > 0) {
                val limit = after.state.tunables.carryGrams(after.player) / 1_000
                toast("Bag full: $limit of $limit kg. $sent kg went to the mine cart.", ToastType.Warning)
            }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
        }
    }

    /** The engine's answer to a cave action, or false after toasting its refusal (or when the day ended). */
    private suspend fun caveActNow(action: Action): Boolean {
        val before = game.game.value ?: return false
        val outcome = game.act(action) ?: return false
        outcome.rejection?.let {
            toast(it.message(), ToastType.Warning)
            return false
        }
        val after = game.game.value ?: return false
        if (after.state.date != before.state.date) return false
        local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
        return true
    }

    /** A cave move (enter, leave, step back, down): the engine moves the clock; a ladder down says its floor. */
    private fun caveAct(action: Action, closeSheet: Boolean = false, ladder: Boolean = false) {
        if (closeSheet) local.update { it.copy(quarrySheet = null) }
        viewModelScope.launch {
            if (caveActNow(action) && ladder) {
                game.game.value?.player?.mining?.floor?.let { toast("Floor $it", ToastType.Positive) }
            }
        }
    }

    /**
     * One swing at the floor's next rock (D-1103): the engine rolls the find, the ladder and a cave-in. A broken rock
     * that showed the ladder toasts it; a warning comes up as the prompt (state), the clock waiting.
     */
    private fun caveSwing() {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            if (!caveActNow(Action.MineRock)) return@launch
            val after = game.game.value ?: return@launch
            val floor = after.player.mining.floor ?: return@launch
            val was = before.state.caveUi(before.player)?.ladderFound == true
            if (!was && after.state.caveUi(after.player)?.ladderFound == true) {
                toast("A ladder! Floor ${floor + 1} is below.", ToastType.Positive)
            }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
        }
    }

    /**
     * Keep swinging through a warning (D-1103): the rock breaks as usual, and under Real danger the engine may carry
     * the player out hurt: then the injury card shows (what was dropped and the treatment) and they wake at the stop.
     */
    private fun keepSwinging() {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            if (!caveActNow(Action.KeepSwinging)) return@launch
            val after = game.game.value ?: return@launch
            if (hurtBetween(before.player, after.player)) {
                local.update { it.copy(injury = after.state.injuryCard(before.player, after.player)) }
                arrive(VILLAGE, STOP_SPAWN)
            }
        }
    }

    /** The injury card's Health Worker: the engine's fee, no day of rest after. */
    private fun treatInjury() {
        local.update { it.copy(injury = null) }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.TreatInjury) ?: return@launch
            val refusal = outcome.rejection
            if (refusal != null) {
                toast(refusal.message(), ToastType.Warning)
            } else {
                val after = game.game.value ?: return@launch
                toast("The Health Worker treated you for ${pesos(before.player.cash - after.player.cash)}.")
            }
        }
    }

    /** Cast again from the catch card: at the same spot, while the engine still lets a cast start there. */
    private fun castAgain() {
        val spot = lastSpot ?: return
        local.update { it.copy(catchCard = null) }
        val running = game.game.value ?: return
        val verb = running.state.fishVerb(running.player, spot)
        val blocked = verb.blocked
        if (blocked != null) toast(blocked.detail, ToastType.Warning) else startCast(spot)
    }

    /** Opens the talk box of the neighbour [playerId] (CTL-877): nothing is sent to the engine. */
    private fun startNeighbourTalk(playerId: String) {
        neighbourTalking.value = playerId
    }

    /**
     * Opens the talk box with [villagerId] ([counter]: the one whose owner they are, null standing on the map). The
     * day's first talk sends [Action.Talk] (the heart); later ones the same day send nothing (D-701).
     */
    private fun startTalk(villagerId: String, counter: Counter?) {
        // CTL-919: a child at school isn't there to talk to.
        game.game.value?.let { running ->
            if (running.state.childAtSchool(running.player, villagerId)) {
                toast(running.state.atSchoolLine(), ToastType.Info)
                return
            }
        }
        val running = game.game.value ?: return
        // CTL-974: Pilar's first talk after a retirement greets the new generation (the Talk below sets talkedOn).
        val greets = villagerId == PILAR_ID && running.player.elders != null &&
            running.player.friendshipWith(villagerId).talkedOn == null
        shop.value = ShopVisit(villagerId, counter, newGeneration = greets)
        if (running.player.friendshipWith(villagerId).talkedOn == running.state.date.day) return
        viewModelScope.launch {
            game.act(Action.Talk(villagerId))?.rejection?.let {
                toast(it.familyReason() ?: it.message(), ToastType.Warning)
            }
        }
    }

    /**
     * Gives the picker's selected gift ([Action.GiveGift]): a refusal toasts the engine's reason and keeps the picker;
     * an accepted gift returns to the talk box with their [ReactionUi] (the emote, the hearts, their line).
     * CTL-900: jewelry that would ask a candidate out ([asksOut]) shows the ask card first (unless [asked]); a yes
     * puts their answer in the box and toasts "You and Ivy are dating"; a kind no ([Rejection.DatingSomeoneElse])
     * closes the picker and puts their kind no in the box, no toast, the bracelet kept.
     */
    private fun giveGift(asked: Boolean) {
        val visit = shop.value ?: return
        val picker = state.value.gift ?: return
        val cell = picker.selected?.takeIf { it.enabled } ?: return
        val running = game.game.value ?: return
        if (!asked && running.state.asksOut(running.player, visit.villagerId, cell.itemId)) {
            shop.update { it?.copy(asking = true) }
            return
        }
        if (!asked && running.state.proposes(running.player, visit.villagerId, cell.itemId)) {
            shop.update { it?.copy(proposing = true) }
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.GiveGift(visit.villagerId, cell.itemId, cell.quality)) ?: return@launch
            outcome.rejection?.let { rejection ->
                if (rejection is Rejection.DatingSomeoneElse) {
                    val line = askOutNo(rejection.playerDates?.let(::villagerName))
                    shop.update { it?.copy(gift = null, reaction = null, done = null, spent = null, askLine = line) }
                } else {
                    toast(rejection.familyReason() ?: rejection.message(), ToastType.Warning)
                }
                return@launch
            }
            val gift = outcome.gift ?: return@launch
            val per = outcome.state.tunables.friendship.pointsPerHeart
            val reaction = ReactionUi(
                reaction = gift.reaction,
                emote = gift.reaction.emote(),
                serial = ++reactions,
                heartsChange = heartsChangeText(gift.pointsChange, per),
                gain = gift.pointsChange > 0,
            )
            val line = ASK_OUT_YES.takeIf { gift.askedOut }
            shop.update { it?.copy(gift = null, reaction = reaction, done = null, spent = null, askLine = line) }
            if (gift.askedOut) toast(datingToast(villagerName(visit.villagerId)), ToastType.Positive)
            if (gift.proposed) startProposal(visit, reaction, cell.itemId, outcome.state)
        }
    }

    /**
     * The ring was taken and the engagement is made (CTL-904): plays core:ui's proposal scene over the world. The gift
     * is already sent, so the scene sends nothing; the talk box comes back with their love emote after it.
     */
    private fun startProposal(visit: ShopVisit, reaction: ReactionUi, itemId: String, state: GameState) {
        val ring = RingTier.of(itemId) ?: return
        val player = game.game.value?.player ?: return
        val scene = state.proposalSceneUi(player, visit.villagerId, ring, ++scenes)
        if (scene == null) {
            toast(engagedToast(villagerName(visit.villagerId)), ToastType.Positive)
            return
        }
        proposalVisit = visit.copy(gift = null, reaction = reaction, done = null, spent = null)
        shop.value = null
        local.update { it.copy(heartScene = scene, morning = null) }
    }

    /** The proposal scene is over or left (CTL-904): back to the talk box with the emote, and the engaged toast. */
    private fun finishProposal(scene: HeartSceneUi) {
        local.update { it.copy(heartScene = null) }
        proposalVisit?.let { shop.value = it }
        proposalVisit = null
        toast(engagedToast(scene.name), ToastType.Positive)
    }

    /** A ring or bands row's button (CTL-904): Disabled toasts why, else sends [action] and toasts [done]. */
    private fun forgeRow(item: JewelryItem, action: Action, done: () -> String) {
        val button = state.value.smelt?.jewelry?.rows?.firstOrNull { it.item == item }?.button ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(action) { _, _ -> done() }
    }

    /** **Craft** on a piece's row (CTL-970): Disabled toasts why, else CraftJewelry and "Crafted a jade charm. +16 Mining XP". */
    private fun craftJewelry(itemId: String) {
        val button = state.value.smelt?.jewelry?.craft?.firstOrNull { it.itemId == itemId }?.button ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.CraftJewelry(itemId)) { _, after ->
            craftedToast(itemName(itemId).lowercase(), after.state.tunables.xpFor(XpAction.MINE) * 2)
        }
    }

    /** **Apply** on a post (CTL-968): a Disabled button toasts why; else ApplyForPost and "You joined the ...". */
    private fun applyForPost(post: Post) {
        val button = state.value.offices?.posts?.firstOrNull { it.post == post }?.apply ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.ApplyForPost(post)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val first = outcome.state.tunables.startsOf(post.job).firstOrNull()?.toString() ?: ""
            toast(appliedToast(post, first), ToastType.Positive)
        }
    }

    /** The Leave question's answer (CTL-968): LeavePost and "You left the ...", or nothing. */
    private fun confirmLeavePost(leave: Boolean) {
        val card = local.value.leavePost ?: return
        local.update { it.copy(leavePost = null) }
        if (!leave) return
        viewModelScope.launch {
            val outcome = game.act(Action.LeavePost) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(leftToast(card.post), ToastType.Info)
        }
    }

    /** The break-up card's answer (CTL-904). */
    private fun confirmBreakUp(breakUp: Boolean) {
        val card = local.value.breakUp ?: return
        local.update { it.copy(breakUp = null) }
        if (!breakUp) return
        viewModelScope.launch {
            val outcome = game.act(Action.BreakUp) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(breakUpToast(villagerName(card.villagerId)), ToastType.Info)
        }
    }

    /**
     * **Ask** on the chore sheet (CTL-906): a blocked chore toasts why, else sends [Action.SetChore]; the sheet closes
     * and the spouse's asked line shows in the talk box.
     */
    private fun askChore() {
        val visit = shop.value?.takeIf { it.talking } ?: return
        val choice = visit.chore ?: return
        val running = game.game.value ?: return
        val sheet = running.state.choreSheet(running.player, visit.villagerId, choice.chore, choice.everyDay) ?: return
        sheet.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        // CTL-919: a teen's chore is asked of the teen (the child's id), the spouse's of the spouse.
        val teen = running.player.family.children.any { it.id == visit.villagerId }
        viewModelScope.launch {
            val ask = Action.SetChore(sheet.selected, sheet.everyDay, childId = visit.villagerId.takeIf { teen })
            val outcome = game.act(ask) ?: return@launch
            outcome.rejection?.let {
                toast(it.choreReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            val line = if (teen) TEEN_CHORE_ASKED else choreAskedLine(visit.villagerId, sheet.selected)
            shop.update { it?.copy(chore = null, askLine = line) }
        }
    }

    /** True while [childId] is a teen of the player in play (CTL-919: the talk box's Chore). */
    private fun canAskTeenOf(childId: String): Boolean {
        val running = game.game.value ?: return false
        return running.state.canAskTeen(running.player, childId)
    }

    /**
     * **Teach** on the teach sheet (CTL-919): a blocked row toasts why, else sends [Action.Teach]; the sheet closes, the
     * toast says what was taught and the talk box shows again.
     */
    private fun teachSkill(skill: Skill) {
        val visit = shop.value?.takeIf { it.talking && it.teach } ?: return
        val running = game.game.value ?: return
        val sheet = running.state.teachSheet(running.player, visit.villagerId) ?: return
        val row = sheet.rows.firstOrNull { it.skill == skill } ?: return
        row.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val xp = running.state.tunables.family.teachXp
        viewModelScope.launch {
            val outcome = game.act(Action.Teach(visit.villagerId, skill)) ?: return@launch
            outcome.rejection?.let {
                toast(it.schoolReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            shop.update { it?.copy(teach = false) }
            toast(taughtToast(sheet.name, skill, xp), ToastType.Info)
        }
    }

    /** **Take the job** on Nora's pitch (CTL-943): [Action.TakeReporterJob]; her welcome shows in the box. */
    private fun takeReporterJob() {
        val visit = shop.value?.takeIf { it.talking && it.pitch && it.villagerId == NORA } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.TakeReporterJob(visit.villagerId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.reporterReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            shop.update { it?.copy(pitch = false, askLine = NORA_TAKEN) }
            toast(JOB_TAKEN_TOAST, ToastType.Positive)
        }
    }

    /** **Quit job** on the story builder (CTL-943): [Action.QuitReporterJob]; Nora's goodbye shows in the box. */
    private fun quitReporterJob() {
        shop.value?.takeIf { it.talking && it.story != null } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.QuitReporterJob) ?: return@launch
            outcome.rejection?.let {
                toast(it.reporterReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            shop.update { it?.copy(story = null, askLine = NORA_QUIT) }
            toast(JOB_QUIT_TOAST, ToastType.Info)
        }
    }

    /**
     * **Send to Nora** (CTL-943): a Disabled builder toasts why; else [Action.FileStory] with the chosen lead and
     * headline. Accepted, the builder closes and Nora's answer (page one or inside) is the box's line; the engine's
     * refusals show Nora's own words.
     */
    private fun sendStory() {
        val visit = shop.value?.takeIf { it.talking && it.villagerId == NORA } ?: return
        val choices = visit.story ?: return
        val running = game.game.value ?: return
        val builder = running.state.storyBuilder(running.player, choices) ?: return
        builder.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val lead = running.player.reporter?.leads?.firstOrNull { it.id == builder.selected } ?: return
        val page = running.state.pageForNewStory()
        viewModelScope.launch {
            val outcome = game.act(Action.FileStory(lead.id, choices.bold, visit.villagerId)) ?: return@launch
            outcome.rejection?.let { rejection ->
                val line = when (rejection) {
                    is Rejection.NotEnoughEvidence -> NORA_NOT_ENOUGH
                    Rejection.StoryToday -> NORA_ONE_A_DAY
                    else -> null
                }
                if (line != null) {
                    shop.update { it?.copy(story = null, askLine = line) }
                } else {
                    toast(rejection.reporterReason() ?: rejection.message(), ToastType.Warning)
                }
                return@launch
            }
            val ledgerOnly = lead.evidence == setOf(Evidence.LEDGER)
            shop.update { it?.copy(story = null, askLine = noraFiledLine(page, ledgerOnly)) }
        }
    }

    /** **Note it** in the witness's talk box (CTL-943): the witness's words become the box's line. */
    private fun noteWitness() {
        val visit = shop.value?.takeIf { it.talking } ?: return
        val running = game.game.value ?: return
        val lead = running.state.witnessLead(running.player, visit.villagerId) ?: return
        val says = running.state.witnessSays(lead, visit.villagerId)
        viewModelScope.launch {
            val outcome = game.act(Action.NoteEvidence(lead.id, Evidence.WITNESS, visit.villagerId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.reporterReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            shop.update { it?.copy(askLine = says, reaction = null, done = null, spent = null) }
            toast(
                if (lead.kind == LeadKind.SCANDAL) {
                    scandalEvidenceToast(Evidence.WITNESS, lead.evidence.size + 1, running.state.tunables.drama)
                } else {
                    WITNESS_NOTED_TOAST
                },
                ToastType.Positive,
            )
        }
    }

    /**
     * **Note it** on a project money line of the Hall's Fund board (CTL-943): the Fund book is the lead's ledger
     * evidence. Never from the phone's read-only copy.
     */
    private fun noteLedger() {
        if (phoneScreen.value is PhoneScreen.FundBoard || local.value.fundBoardView == null) return
        val running = game.game.value ?: return
        val skimmed = running.state.fundBook.entries.lastOrNull { !it.receipt }?.project
        val lead = running.state.ledgerLead(running.player, skimmed) ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.NoteEvidence(lead.id, Evidence.LEDGER, null)) ?: return@launch
            outcome.rejection?.let {
                toast(it.reporterReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            toast(
                if (lead.kind == LeadKind.SCANDAL) {
                    scandalEvidenceToast(Evidence.LEDGER, lead.evidence.size + 1, running.state.tunables.drama)
                } else {
                    LEDGER_NOTED_TOAST
                },
                ToastType.Positive,
            )
        }
    }

    /** The separation card's answer (CTL-906). */
    private fun confirmSeparate(separate: Boolean) {
        val card = local.value.separate ?: return
        local.update { it.copy(separate = null) }
        if (!separate) return
        viewModelScope.launch {
            val outcome = game.act(Action.Separate) ?: return@launch
            outcome.rejection?.let {
                toast(it.choreReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            toast(separatedToast(card.villagerId), ToastType.Info)
        }
    }

    /** Buys Ramon's bracelet ([Action.BuyBracelet]); a refusal toasts the engine's reason. */
    private fun buyBracelet() {
        val button = state.value.smelt?.jewelry?.buy ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.BuyBracelet) { _, _ -> "Bought a friendship bracelet" }
    }

    /** Makes a bracelet at the forge ([Action.MakeBracelet]); a refusal toasts the engine's reason. */
    private fun makeBracelet() {
        val button = state.value.smelt?.jewelry?.make ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.MakeBracelet) { _, _ -> "Made a friendship bracelet" }
    }

    /**
     * **Ask** on the date sheet (CTL-900): the date scene starts over the world and the sheet and the talk box close.
     * Nothing is sent until the scene ends; a blocked date toasts why.
     */
    private fun startDateScene() {
        val visit = shop.value?.takeIf { it.talking } ?: return
        val place = visit.date?.place ?: return
        val running = game.game.value ?: return
        val sheet = running.state.dateSheet(running.player, visit.villagerId, place) ?: return
        sheet.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val scene = running.state.dateSceneUi(running.player, visit.villagerId, place, ++scenes) ?: return
        shop.value = null
        local.update { it.copy(heartScene = scene, morning = null) }
    }

    /**
     * A date scene's closing line was passed (CTL-900): waits for the meeting time when the scene said so
     * ([Action.Wait]), then sends [Action.GoOnDate] with [replies]. Accepted, a toast "Date with Ivy: hearts up";
     * refused, the engine's reason (a wait already made stays).
     */
    private fun finishDate(scene: HeartSceneUi, place: DatePlace, replies: List<Int>) {
        viewModelScope.launch {
            val first = game.game.value ?: return@launch
            if (scene.waitMinutes > 0) {
                val waited = game.act(Action.Wait(scene.waitMinutes)) ?: return@launch
                waited.rejection?.let {
                    toast(it.message(), ToastType.Warning)
                    return@launch
                }
            }
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.GoOnDate(scene.villagerId, place, replies)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != first.state.date) return@launch
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            toast(dateToast(scene.name), ToastType.Positive)
        }
    }

    /** A day tapped on the wedding sheet's grid (CTL-904): an allowed day is picked, a dimmed one shows its why. */
    private fun selectWeddingDay(day: Int) {
        val running = game.game.value ?: return
        shop.update { visit ->
            val choice = visit?.wedding ?: return@update visit
            val engaged = running.player.engaged ?: return@update visit
            val why = running.state.weddingDayWhy(running.player, engaged.villagerId, day)
            visit.copy(
                wedding = if (why ==
                    null
                ) {
                    choice.copy(selected = day, tapped = null)
                } else {
                    choice.copy(tapped = day)
                },
            )
        }
    }

    /** **Set** on the wedding sheet (CTL-904): a blocked button toasts why, else sends [Action.SetWeddingDay]. */
    private fun setWedding() {
        val visit = shop.value?.takeIf { it.talking } ?: return
        val choice = visit.wedding ?: return
        val running = game.game.value ?: return
        val sheet = running.state.weddingSheet(running.player, choice) ?: return
        sheet.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val day = GameDate(sheet.selected ?: return)
        viewModelScope.launch {
            val outcome = game.act(Action.SetWeddingDay(day, choice.place)) ?: return@launch
            outcome.rejection?.let {
                toast(it.weddingMessage() ?: it.message(), ToastType.Warning)
                return@launch
            }
            shop.update { it?.copy(wedding = null) }
            toast(weddingSetToast(day, choice.place), ToastType.Positive)
        }
    }

    /**
     * **Wedding** at the place on the day (CTL-904): the scene starts over the world with the guests around. Nothing is
     * sent until it ends.
     */
    private fun startWedding() {
        val running = game.game.value ?: return
        val map = local.value.map ?: return
        val scene = running.state.weddingSceneUi(
            running.player,
            map,
            maps[map.id]?.takeIf { it.first === map }?.second ?: CollisionGrid.of(map),
            local.value.tile,
            ++scenes,
        ) ?: return
        local.update { it.copy(heartScene = scene, morning = null) }
    }

    /** The wedding scene's last line was passed (CTL-904): [Action.HoldWedding]; "Married!" or the engine's reason. */
    private fun finishWedding(scene: HeartSceneUi, place: WeddingPlace) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.HoldWedding(place)) ?: return@launch
            outcome.rejection?.let {
                toast(it.weddingMessage() ?: it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != before.state.date) return@launch
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            toast(MARRIED_TOAST, ToastType.Positive)
        }
    }

    /**
     * **Spend time** (CTL-896): the due heart scene of the villager in the talk box starts over the world. Nothing is
     * sent until it ends; a scene that can't play now toasts why.
     */
    private fun startHeartScene() {
        val visit = shop.value?.takeIf { it.talking && it.gift == null } ?: return
        val running = game.game.value ?: return
        val offer = running.state.heartOffer(running.player, visit.villagerId) ?: return
        offer.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val scene = running.state.heartSceneUi(running.player, visit.villagerId, ++scenes) ?: return
        local.update { it.copy(heartScene = scene, morning = null) }
    }

    /**
     * The scene's closing line was passed: sends [Action.PlayHeartEvent] with [replies]. Accepted, the talk box shows
     * the hearts it gave and the love bubble, and a toast "Spent time with Teddy"; refused, the engine's reason.
     */
    private fun finishHeartScene(replies: List<Int>) {
        val scene = local.value.heartScene ?: return
        scene.hearing?.let {
            finishHearing(it)
            return
        }
        scene.oath?.let {
            finishOath(it)
            return
        }
        if (scene.proposal != null) {
            finishProposal(scene)
            return
        }
        local.update { it.copy(heartScene = null) }
        scene.date?.let { place ->
            finishDate(scene, place, replies)
            return
        }
        scene.wedding?.let { place ->
            finishWedding(scene, place)
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.PlayHeartEvent(scene.villagerId, replies)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val result = outcome.heartEvent ?: return@launch
            val per = outcome.state.tunables.friendship.pointsPerHeart
            val spent = SpentTimeUi(++reactions, heartsChangeText(result.pointsChange, per))
            shop.update { it?.copy(spent = spent, reaction = null, done = null) }
            toast(spentTimeToast(scene.name), ToastType.Positive)
        }
    }

    /** Takes or drops a request (CTL-866): the engine's refusal, or [done]'s line, as a toast. */
    private fun requestAct(action: Action, done: (RunningGame) -> String) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(action) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(done(before), ToastType.Positive)
        }
    }

    /**
     * **Give …** in the talk box (D-903): hands request [requestId]'s goods over. The pay and XP float as any action's,
     * the requester's bubble and "+₱300 · +1 heart" show in the box, and a toast "Request done: Mel paid ₱300."
     */
    private fun giveRequest(requestId: Int) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val request = before.state.requests.firstOrNull { it.id == requestId } ?: return@launch
            val outcome = game.act(Action.FinishRequest(requestId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            val per = after.state.tunables.friendship.pointsPerHeart
            val points = after.player.friendshipWith(request.requester).points -
                before.player.friendshipWith(request.requester).points
            val hearts = heartsChangeText(points, per)?.let { if (it == "+1") "+1 heart" else "$it hearts" }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            shop.update {
                it?.copy(gift = null, reaction = null, done = RequestDoneUi(++reactions, pesos(request.pay), hearts))
            }
            toast(requestDoneToast(request.requester, request.pay), ToastType.Positive)
        }
    }

    /**
     * Fix at the spot of the player's taken fix request (CTL-892, D-602): FinishRequest(id, spot); the hammer plays
     * on the spot, the pay and XP float, and a toast "Request done: Rudy paid ₱450." (or a level-up's lines first).
     */
    private fun fixSpot(target: InReach) {
        val thing = target.interactable ?: return
        val spot = thing.fixSpot ?: return
        val tile = local.value.map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val request = before.state.requestsTakenBy(before.player.id)
                .firstOrNull { it.kind == RequestKind.FIX && it.place == spot } ?: return@launch
            val outcome = game.act(Action.FinishRequest(request.id, spot)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val fx = tile?.let { Fx(FIX_FX, it) }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player), fx)) }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
            toast(requestDoneToast(request.requester, request.pay), ToastType.Positive)
        }
    }

    /**
     * Search at the spot of the player's taken lost-thing request (CTL-960): FinishRequest(id, place); the sparkle
     * plays on the spot when the atlas has it, the pay and XP float, and a toast "Found it! Mika paid ₱300.".
     */
    private fun searchSpot(target: InReach) {
        val thing = target.interactable ?: return
        val place = thing.searchPlace ?: return
        val tile = local.value.map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val request = before.state.requestsTakenBy(before.player.id)
                .firstOrNull { it.kind == RequestKind.FIND && it.place == place } ?: return@launch
            val outcome = game.act(Action.FinishRequest(request.id, place)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val fx = tile?.let { Fx(FIND_FX, it) }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player), fx)) }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
            toast(findDoneToast(request.requester, request.pay), ToastType.Positive)
        }
    }

    /**
     * Clean up at the river (CTL-1027): JoinCleanUp(River); the sparkle plays on the spot, the XP floats and a toast
     * "Thank you! The river is a little cleaner. 3 of 5 joined." (the turn that cleans it says so).
     */
    private fun cleanUpSpot(target: InReach) {
        val thing = target.interactable ?: return
        val tile = local.value.map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val joined = before.state.cleanUpJoinsThisSeason().size + 1
            val needed = before.state.tunables.government.town.pains.cleanUpJoins
            val outcome = game.act(Action.JoinCleanUp(CLEAN_UP_PLACE)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val fx = tile?.let { Fx(CLEAN_UP_FX, it) }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player), fx)) }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
            toast(cleanUpToast(joined, needed), ToastType.Positive)
        }
    }

    /**
     * Repair at the place of the player's taken repair request (CTL-1020): FinishRequest(id, place); the hammer plays on
     * the spot when the atlas has it, the pay and XP float, and a toast "Request done: Rosa paid ₱520 · +30 Trades XP".
     */
    private fun repairSpot(target: InReach) {
        val thing = target.interactable ?: return
        // CTL-1021: at the jeep stop (a `use: stop` object) the place is the stop's.
        val place = thing.repairPlace ?: TERMINAL_PLACE.takeIf { target.verb == Verb.Repair } ?: return
        val tile = local.value.map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y))
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val request = before.state.repairAt(before.player, place) ?: return@launch
            val outcome = game.act(Action.FinishRequest(request.id, place)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val fx = tile?.let { Fx(FIX_FX, it) }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player), fx)) }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
            val kind = vehicleOfRepair(request.itemId)
            val owner = before.state.players.firstOrNull { it.id == request.fromPlayer }?.name
            toast(
                if (kind != null && owner != null) {
                    playerRepairDoneToast(owner, kind, request.pay)
                } else {
                    repairDoneToast(request.requester, request.pay, before.state.tunables.requests.repairXp)
                },
                ToastType.Positive,
            )
        }
    }

    /**
     * Load or Deliver at the player's haul stop (CTL-1016): PickUpHaul(id, place) ("Loaded 120 kg rice. Take it to the
     * Eatery."), or FinishRequest(id, place): the pay and XP float and "Delivered: Rosa paid ₱180. +10 Labor XP".
     */
    private fun haulAt(target: InReach) {
        val place = target.interactable?.haulSpot ?: return
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val request = before.state.myHaul(before.player) ?: return@launch
            val loading = !request.pickedUp
            val action = if (loading) Action.PickUpHaul(request.id, place) else Action.FinishRequest(request.id, place)
            val outcome = game.act(action) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != before.state.date) return@launch
            if (loading) {
                toast(
                    haulLoadedToast(request.count, itemName(request.itemId), request.to.orEmpty()),
                    ToastType.Positive,
                )
                return@launch
            }
            val day = after.state.date.day
            haulPayByDay[day] = (haulPayByDay[day] ?: 0L) + request.pay
            haulPayByDay.keys.removeAll { it < day - 2 }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            levelUps(before.player, after.player).takeIf { it.isNotEmpty() }?.let {
                toast(it.joinToString(" "), ToastType.Positive)
            }
            val xp = after.player.xp(Skill.LABOR) - before.player.xp(Skill.LABOR)
            val name = Roster.byId(request.requester)?.name ?: request.requester
            toast(haulDoneToast(name, request.pay, xp.toInt()), ToastType.Positive)
        }
    }

    /** **Enrol** on the course card (CTL-1019): EnrolCourse; the card stays and shows the classes. */
    private fun enrolTradesCourse() {
        if (!local.value.tradesOpen) return
        val start = game.game.value?.state?.tunables?.furniture?.trades?.classStart?.hour ?: return
        shopAct(Action.EnrolCourse) { _, _ -> enrolledToast(start) }
    }

    /**
     * The evening class (CTL-1019): AttendClass at the chief desk; "Class done · +40 Trades XP", or, on the third,
     * the certified toast.
     */
    private fun attendClass() {
        shopAct(Action.AttendClass) { before, after ->
            if (after.player.isTradesCertified) {
                CERTIFIED_TOAST
            } else {
                classDoneToast(after.player.xp(Skill.TRADES) - before.player.xp(Skill.TRADES))
            }
        }
    }

    /** **Build** at the workbench (CTL-1019): BuildFurniture; "Built a table · +60 Trades XP. It's in your furniture box." */
    private fun buildPiece(kind: FurnitureKind) {
        val row = state.value.workbench?.rows?.firstOrNull { it.kind == kind } ?: return
        shopAct(Action.BuildFurniture(kind)) { before, after ->
            builtToast(row.name, after.player.xp(Skill.TRADES) - before.player.xp(Skill.TRADES))
        }
    }

    /** **Repair** at the workbench (CTL-1019): RepairTool(atWorkbench = true). */
    private fun repairAtBench(tool: Tool) {
        val row = state.value.workbench?.repairs?.firstOrNull { it.tool == tool } ?: return
        shopAct(Action.RepairTool(tool, atWorkbench = true)) { before, after ->
            benchRepairedToast(row.name, after.player.xp(Skill.TRADES) - before.player.xp(Skill.TRADES))
        }
    }

    /** **Get it** (CTL-1009): BuyFranchise; accepted, the card closes and a toast says where to drive. */
    private fun buyFranchise() {
        if (!local.value.franchiseOpen) return
        viewModelScope.launch {
            val outcome = game.act(Action.BuyFranchise) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(franchiseOpen = false) }
            toast(FRANCHISE_BOUGHT, ToastType.Positive)
        }
    }

    /** **Get it** on the route franchise card (CTL-1015): BuyRouteFranchise; accepted, the card closes. */
    private fun buyRouteFranchise() {
        if (!local.value.routeFranchiseOpen) return
        viewModelScope.launch {
            val outcome = game.act(Action.BuyRouteFranchise) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(routeFranchiseOpen = false) }
            toast(ROUTE_FRANCHISE_BOUGHT, ToastType.Positive)
        }
    }

    /**
     * The trip card's bar filled (CTL-1015): DriveJeepneyTrip from the jeep stop; "+₱780 · +20 Labor XP" from the
     * engine's fares and the Labor XP gained.
     */
    private fun driveJeepneyTrip(hour: Int) {
        if (local.value.jeepneyTripHour != hour) return
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.DriveJeepneyTrip(TERMINAL_PLACE))
            local.update { it.copy(jeepneyTripHour = null) }
            if (outcome == null) return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            val pesos = outcome.jeepneyTrip?.pesos ?: return@launch
            val xp = after.player.xp(Skill.LABOR) - before.player.xp(Skill.LABOR)
            toast(rideDoneToast(pesos, xp), ToastType.Positive)
        }
    }

    /** **Join line** at the jeep stop (CTL-1009): JoinTerminal; the toast names your place and who is ahead. */
    private fun joinLine() {
        viewModelScope.launch {
            val outcome = game.act(Action.JoinTerminal(TERMINAL_PLACE)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            after.state.joinedToast(after.player)?.let { toast(it, ToastType.Positive) }
        }
    }

    /** **Wait** in the terminal line (CTL-1009): the clock moves to the next rider's arrival (at most an hour). */
    private fun waitRider() {
        val running = game.game.value ?: return
        val minutes = running.state.nextRiderMinutes(running.player) ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.Wait(minutes)) ?: return@launch
            outcome.rejection?.let { toast(it.message(), ToastType.Warning) }
        }
    }

    /** **Pass** (CTL-1009): PassRide; the toast says whether the next driver or Raf has them. */
    private fun passPassenger(id: String) {
        val running = game.game.value ?: return
        val name = running.state.passenger(id)?.let { Roster.byId(it.villager)?.name ?: it.villager } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.PassRide(id)) ?: return@launch
            outcome.rejection?.let {
                local.update { it.copy(driving = null) }
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(driving = null) }
            toast(passedToast(name, toRaf = outcome.state.terminal.done[id] == RAF), ToastType.Info)
        }
    }

    /** **Drive** (CTL-1009): TakeRide once the bar filled; "+₱15 · +6 Labor XP" from the cash and Labor XP gained. */
    private fun driveRide(id: String) {
        if (local.value.driving != id) return
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.TakeRide(id))
            local.update { it.copy(driving = null) }
            if (outcome == null) return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != before.state.date) return@launch
            val fare = after.player.cash - before.player.cash
            val xp = after.player.xp(Skill.LABOR) - before.player.xp(Skill.LABOR)
            toast(rideDoneToast(fare, xp), ToastType.Positive)
        }
    }

    /** **Take the test** (CTL-1007): the questions start unless the engine would refuse now (the intro says why). */
    private fun startLicenseTest() {
        val running = game.game.value ?: return
        val view = local.value.licenseView ?: return
        val refusal = if (view.professional) {
            running.state.proLicenseRefusal(running.player.id)
        } else {
            running.state.licenseRefusal(running.player.id)
        }
        if (view.stage != LicenseStage.Intro || refusal != null) return
        local.update { it.copy(licenseView = view.copy(stage = LicenseStage.Questions)) }
    }

    /**
     * The five answers in (CTL-1007): [Action.TakeLicenseTest]; accepted, the result card with the engine's score;
     * refused, its words as a toast and the card closes.
     */
    private fun submitLicenseTest(answers: List<Int>) {
        val view = local.value.licenseView ?: return
        if (view.stage != LicenseStage.Questions) return
        viewModelScope.launch {
            val outcome = game.act(Action.TakeLicenseTest(answers, professional = view.professional))
            val rejection = outcome?.rejection
            if (outcome == null || rejection != null) {
                local.update { it.copy(licenseView = null) }
                rejection?.let { toast(it.message(), ToastType.Warning) }
                return@launch
            }
            val test = outcome.licenseTest
            val line = test?.let {
                if (view.professional) {
                    proLicenseResultLine(it.score, answers.size, it.passed)
                } else {
                    licenseResultLine(it.score, answers.size, it.passed)
                }
            }
            local.update { it.copy(licenseView = view.copy(stage = LicenseStage.Result, result = line)) }
        }
    }

    /** **See the healer** (CTL-960): the engine's refusal in words first, else TreatSickness and "Feeling better.". */
    private fun treatSickness() {
        val running = game.game.value ?: return
        running.state.treatBlocked(running.player)?.let {
            toast(it, ToastType.Warning)
            return
        }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.TreatSickness) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            local.update {
                it.copy(
                    sickOpen = false,
                    feedback = Feedback(++feedbacks, floatsOf(before.player, after.player)),
                )
            }
            toast(FEELING_BETTER, ToastType.Positive)
        }
    }

    /** A tap on a plot next to the player: they turn to it and act on it, as the button would (D-603). */
    private fun useAt(tile: Tile) {
        val ui = state.value
        val map = ui.map ?: return
        val here = ui.tile ?: return
        val running = game.game.value ?: return
        if (tile == here || abs(tile.x - here.x) > 1 || abs(tile.y - here.y) > 1) return
        // A neighbour beside you: a tap talks to them (CTL-877).
        map.neighbourAt(ui.neighbours, tile)?.let { person ->
            local.update { it.copy(facing = Facing.of(here, tile) ?: it.facing) }
            startNeighbourTalk(person.playerId)
            return
        }
        // A villager standing beside you: a tap talks to them (CTL-863).
        map.villagerAt(ui.clerks, tile)?.let { person ->
            local.update { it.copy(facing = Facing.of(here, tile) ?: it.facing) }
            startTalk(person.villagerId, counter = null)
            return
        }
        // A child (or the baby's crib) beside you: a tap talks to them (CTL-917).
        ui.homeChildren.firstOrNull { tile in it.tiles }?.let { child ->
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            startTalk(child.childId, counter = null)
            return
        }
        // The pet beside you: a tap opens the care sheet (CTL-908), as the button would.
        ui.homePet?.takeIf { it.tile == tile }?.let { pet ->
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            use(running.state.petVerb(running.player).copy(interactable = map.petThings(pet).firstOrNull()))
            return
        }
        // The contest table beside you: a tap opens its sheet (CTL-868).
        map.interactables.firstOrNull { it.kind == CONTEST && it.rect.intersects(map.rectOf(tile)) }?.let {
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            openContest()
            return
        }
        // A festival stall slot beside you: a tap rents it or opens your stall, as the button would (CTL-927).
        map.interactables.firstOrNull { it.festivalSlot != null && it.rect.intersects(map.rectOf(tile)) }?.let {
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            use(running.state.festivalStallVerb(running.player, checkNotNull(it.festivalSlot)).copy(interactable = it))
            return
        }
        // The food cart beside you: a tap opens its sheet (CTL-890).
        map.interactables.firstOrNull { it.kind == FOOD_CART && it.rect.intersects(map.rectOf(tile)) }?.let {
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            openFoodCart()
            return
        }
        // The jeweler's stand beside you: a tap opens its sheet (CTL-929).
        map.interactables.firstOrNull { it.kind == JEWELER && it.rect.intersects(map.rectOf(tile)) }?.let {
            local.update { ui -> ui.copy(facing = Facing.of(here, tile) ?: ui.facing) }
            openJeweler()
            return
        }
        // The Hall of Fame's wall beside you: a tap reads it (CTL-949).
        map.interactables.firstOrNull { it.kind == HALL_OF_FAME && it.rect.intersects(map.rectOf(tile)) }?.let {
            local.update { ui ->
                ui.copy(facing = Facing.of(here, tile) ?: ui.facing, hallOfFameView = HallOfFameView())
            }
            return
        }
        val thing = map.interactables.firstOrNull {
            val index = it.plotIndex
            index != null && index < running.player.plots.size && it.rect.intersects(map.rectOf(tile))
        } ?: return
        local.update { it.copy(facing = Facing.of(here, tile) ?: it.facing) }
        val held = ui.hotbar.getOrNull(ui.held)?.tool
        use(plotVerb(running.state, running.player, checkNotNull(thing.plotIndex), held).copy(interactable = thing))
    }

    /** The food cart's sheet (CTL-890); the engine's reason toasts when the carts don't stand or are closed. */
    private fun openFoodCart() {
        val running = game.game.value ?: return
        val state = running.state
        val refusal = when {
            !state.foodCartsToday() -> Rejection.NoFestivalToday

            !state.tunables.cartOpen(running.player.clock) ->
                Rejection.CartClosed(state.tunables.festivalFood.opens, state.tunables.festivalFood.closes)

            else -> null
        }
        if (refusal != null) {
            toast(refusal.message(), ToastType.Warning)
            return
        }
        local.update { it.copy(foodCartView = FoodCartView()) }
    }

    /** **Buy**: the picked snack by the stepper's amount; the engine's refusal toasts, else "Bought 2 halo-halo". */
    private fun buySnack() {
        val sheet = state.value.foodCart ?: return
        val itemId = sheet.selected ?: return
        val amount = sheet.amount
        shopAct(Action.BuySnack(itemId, amount.toLong())) { _, _ ->
            local.update { ui -> ui.copy(foodCartView = ui.foodCartView?.copy(amount = 1)) }
            "Bought $amount ${itemName(itemId).lowercase()}"
        }
    }

    /** The jeweler's sheet (CTL-929); the engine's reason toasts when the jeweler isn't here or the hours are over. */
    private fun openJeweler() {
        val running = game.game.value ?: return
        val refusal = running.state.jewelerRefusal(running.player, ItemIds.RUBY, 1)
        if (refusal is Rejection.NoFestivalToday || refusal is Rejection.JewelerClosed) {
            toast(refusal.message(), ToastType.Warning)
            return
        }
        local.update { it.copy(jewelerView = JewelerView()) }
    }

    /** **Buy** on the jeweler's sheet: the picked good by the stepper's amount; a refusal toasts, else "Bought a ring". */
    private fun buyJewel() {
        val sheet = state.value.jeweler ?: return
        val itemId = sheet.selected ?: return
        val amount = sheet.amount
        val total = (sheet.rows.firstOrNull { it.itemId == itemId }?.unitPrice ?: 0L) * amount
        shopAct(Action.BuyFromJeweler(itemId, amount.toLong())) { _, _ ->
            local.update { ui -> ui.copy(jewelerView = ui.jewelerView?.copy(amount = 1)) }
            jewelerBoughtToast(itemId, amount, total)
        }
    }

    /** Rents festival stall [slot] (CTL-927); a refusal toasts, else the stall's sheet opens. */
    private fun rentFestivalStall(slot: Int) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.RentFestivalStall(slot)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            val paid = pesos(before.player.cash - after.player.cash)
            toast("Festival stall ${slot + 1} is yours today for $paid.", ToastType.Positive)
            local.update { it.copy(festivalStallView = FestivalStallView()) }
        }
    }

    /** Puts the festival stall sheet's selected good on your festival stall (CTL-927); a refusal toasts. */
    private fun stockFestivalStall() {
        val sheet = state.value.festivalStall ?: return
        val itemId = sheet.selected ?: return
        shopAct(Action.StockFestivalStall(itemId, sheet.quantity, sheet.tier)) { before, after ->
            val shown = before.player.inventory.count(itemId) - after.player.inventory.count(itemId)
            local.update { ui -> ui.copy(festivalStallView = ui.festivalStallView?.copy(quantity = null)) }
            "$shown ${itemName(itemId).lowercase()} on the festival stall at ${sheet.tier.label}."
        }
    }

    /** **Take back**: every listing of [itemId] on your festival stall back to the bag (CTL-927). */
    private fun takeBackFestivalGood(itemId: String) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.UnstockFestivalStall(itemId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            val back = after.player.inventory.count(itemId) - before.player.inventory.count(itemId)
            toast("$back ${itemName(itemId).lowercase()} back in the bag.")
        }
    }

    /** The contest table's sheet (CTL-868); a day without a contest toasts it. */
    private fun openContest() {
        val running = game.game.value ?: return
        if (running.state.contestToday() == null) {
            toast("No contest today.", ToastType.Warning)
            return
        }
        local.update { it.copy(contestView = ContestView()) }
    }

    /** **Play**: the timing bar starts; the rested bonus is decided now, from the stamina at the start (D-902). */
    private fun playContest() {
        val sheet = state.value.contest ?: return
        val running = game.game.value ?: return
        if (!sheet.canAct || sheet.kind != ContestKind.PLAYED) return
        val player = running.player
        val rested = contestRested(player.stamina, player.maxStamina(running.state.tunables))
        local.update { ui ->
            ui.copy(contestView = ui.contestView?.copy(play = PlayView(++plays, rested)))
        }
    }

    /** Sends the fair entry sheet's picked row (CTL-999); accepted: back to the board and a toast with the score. */
    private fun enterFair(sheet: FairEntrySheetUi) {
        if (!sheet.canEnter) return
        val action = if (sheet.category == FairCategory.ANIMAL) {
            Action.EnterRegionalFairAnimal(sheet.animalChoice?.id ?: return)
        } else {
            val row = sheet.choice ?: return
            Action.EnterRegionalFair(sheet.category, row.itemId, row.quality)
        }
        viewModelScope.launch {
            val outcome = game.act(action) ?: return@launch
            val running = game.game.value ?: return@launch
            outcome.rejection?.let {
                toast(running.state.fairRefusalLine(it), ToastType.Warning)
                return@launch
            }
            local.update {
                it.copy(townBoardView = it.townBoardView.copy(fairEntry = null, fairChoice = null, fairAnimal = null))
            }
            running.state.fairEntryOf(running.player.id, sheet.category)?.let {
                toast(fairEnteredToast(fairEntryName(it), sheet.category, it.score), ToastType.Positive)
            }
        }
    }

    /** Sends the best stall's entry (CTL-1029); a refusal toasts the engine's reason, an entry says its score. */
    private fun enterFairStall() {
        viewModelScope.launch {
            val outcome = game.act(Action.EnterRegionalFairStall) ?: return@launch
            val running = game.game.value ?: return@launch
            outcome.rejection?.let {
                toast(running.state.fairRefusalLine(it), ToastType.Warning)
                return@launch
            }
            running.state.fairEntryOf(running.player.id, FairCategory.STALL)?.let {
                toast(fairEnteredToast(fairEntryName(it), FairCategory.STALL, it.score), ToastType.Positive)
            }
        }
    }

    /** Sends an entry (Enter, Auto or the run's score); a refusal toasts the engine's reason, an entry says its score. */
    private fun enterContest(action: Action.EnterContest) {
        viewModelScope.launch {
            val outcome = game.act(action) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val running = game.game.value ?: return@launch
            local.update { ui -> ui.copy(contestView = ui.contestView?.copy(play = null)) }
            running.state.contestEntryOf(running.player.id)?.let {
                toast("Entered: score ${it.score}.", ToastType.Positive)
            }
        }
    }

    private fun plantSeed(cropId: String) {
        val plot = pickerPlot.value ?: return
        pickerPlot.value = null
        val thing = local.value.map?.interactables?.firstOrNull { it.plotIndex == plot }
        farm(InReach(Verb.Plant, interactable = thing, plot = plot), Action.Plant(plot, cropId))
    }

    /**
     * Plays [action] on a plot through the engine; a refusal is a Warning toast. Then the floats and the effect
     * (D-601, D-602), a level-up toast, or the day's first worn-tool toast (D-401).
     */
    private fun farm(target: InReach, action: Action) {
        val map = local.value.map
        val tile = target.interactable?.let { thing -> map?.tileAt(PixelPoint(thing.rect.x, thing.rect.y)) }
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(action) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            // Passing out ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val fx = target.verb.fx()?.let { sprite -> tile?.let { Fx(sprite, it) } }
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player), fx)) }
            val ups = levelUps(before.player, after.player)
            val tool = target.verb.tool()
            val worn = tool != null && before.state.tunables.worn(before.player.tool(tool))
            when {
                ups.isNotEmpty() -> toast(ups.joinToString(" "), ToastType.Positive)

                worn && wornToasted.add(before.state.date.day to tool) -> toast(
                    "Worn ${tool.label()}: ${wornExtra(before.state)}. Repair at the Hardware Store.",
                )
            }
        }
    }

    /**
     * Buys or sells the wholesale sheet's selected good and quantity through the engine (CTL-603); a refusal is a
     * Warning toast with the engine's reason. A trade shows its money float and a toast, and the quantity resets.
     */
    private fun trade() {
        val sheet = state.value.market ?: return
        val itemId = sheet.selected ?: return
        val buying = sheet.tab == MarketTab.Buy
        val quantity = sheet.quantity
        val action = if (buying) Action.BuyWholesale(itemId, quantity) else Action.SellWholesale(itemId, quantity)
        shopAct(action) { before, after ->
            val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
            val money = pesos(abs(after.player.cash - before.player.cash))
            val what = "$quantity$unit ${itemName(itemId).lowercase()}"
            shop.update { it?.copy(quantity = null) }
            if (buying) "Bought $what for $money." else "Sold $what for $money."
        }
    }

    /** Buys an upgrade or a repair at the Hardware Store through the engine; a refusal is a Warning toast. */
    private fun buyAtStore(item: StoreItem) {
        val action = when (item) {
            is StoreItem.Buy -> Action.BuyUpgrade(item.upgrade)

            is StoreItem.Repair -> Action.RepairTool(item.tool)

            StoreItem.Trap -> Action.BuyTrap

            StoreItem.Backpack -> Action.BuyBackpack

            is StoreItem.Furniture -> Action.BuyFurniture(item.kind)

            StoreItem.RepairKitchen -> Action.RepairKitchen

            is StoreItem.Vehicle -> Action.BuyVehicle(item.kind)

            is StoreItem.RepairVehicle -> Action.RepairVehicle(item.kind)

            // CTL-1006: ending a lease asks first; leasing pays nothing now.
            is StoreItem.Lease -> if (game.game.value?.player?.lease != null) {
                shop.update { it?.copy(endingLease = true) }
                return
            } else {
                Action.LeaseTricycle(item.from)
            }

            // CTL-1016: offer your tricycle at the stepper's boundary, or take the offer down.
            is StoreItem.LeaseOut -> {
                val world = game.game.value?.state ?: return
                Action.OfferLease(item.kind, world.leaseBoundary(shop.value?.leaseBoundary))
            }

            StoreItem.WithdrawLease -> Action.WithdrawLease

            is StoreItem.LeasedTo -> return

            StoreItem.Mansion -> return

            // CTL-1019: materials by the row's stepper; a built piece back to Teddy.
            is StoreItem.Material -> Action.BuyMaterial(
                item.itemId,
                (state.value.store?.rows?.firstOrNull { it.item == item }?.amount?.value ?: 1).toLong(),
            )

            is StoreItem.SellBuilt -> Action.SellFurniture(item.kind)
        }
        val name = state.value.store?.rows?.firstOrNull { it.item == item }?.name ?: return
        shopAct(action) { before, after ->
            val paid = pesos(before.player.cash - after.player.cash)
            when (item) {
                is StoreItem.Furniture -> "$name: $paid. It's in your furniture box."

                is StoreItem.Material -> boughtMaterialToast(
                    (action as Action.BuyMaterial).amount,
                    itemName(item.itemId),
                    before.player.cash - after.player.cash,
                )

                is StoreItem.SellBuilt ->
                    soldFurnitureToast(item.kind.label, after.player.cash - before.player.cash)

                // CTL-966: the kitchen is good as new.
                StoreItem.RepairKitchen -> REPAIRED_TOAST

                is StoreItem.Lease -> item.from?.let { owner ->
                    val pesos = after.player.lease?.pesos ?: 0L
                    leasedFromToast(after.state.players.firstOrNull { it.id == owner }?.name ?: owner, item.kind, pesos)
                } ?: after.state.leasePrice(item.kind).let { leasedToast(item.kind, it) }

                is StoreItem.LeaseOut -> after.state.leaseOffers.firstOrNull { it.owner == after.playerId }
                    ?.let { leaseOfferedToast(item.kind, it.pesos) } ?: "$name: done."

                StoreItem.WithdrawLease -> LEASE_WITHDRAWN

                // CTL-1015: a Town vehicle is ordered from the City and comes in the morning.
                is StoreItem.Vehicle -> if (after.player.vehicleOrder?.kind == item.kind) {
                    orderedToast(item.kind)
                } else {
                    "$name: done for $paid."
                }

                else -> "$name: done for $paid."
            }
        }
    }

    /** Puts the stall sheet's selected good on display through the engine (CTL-604); a refusal toasts the reason. */
    private fun stockStall() {
        val sheet = state.value.stall ?: return
        val itemId = sheet.selected ?: return
        val quantity = sheet.quantity
        shopAct(Action.StockStall(itemId, quantity, sheet.tier)) { before, after ->
            val shown = before.player.inventory.count(itemId) - after.player.inventory.count(itemId)
            stallVisit.update { it?.copy(quantity = null) }
            "$shown ${itemName(itemId).lowercase()} on the stall at ${sheet.tier.label}."
        }
    }

    /** Waits at the stall for a haggler; the prompt shows when one comes, else a toast says nobody did. */
    private fun tendStall() {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.TendStall(TEND_MINUTES)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != before.state.date || after.player.haggle != null) return@launch
            val waited = after.player.clock.minutes - before.player.clock.minutes
            toast("$waited min at the stall: nobody haggled.")
        }
    }

    /** Answers the haggler; the toast says how it went (the sale itself settles tonight). */
    private fun answerHaggle(answer: HaggleAnswer) {
        val ui = state.value.haggle ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.AnswerHaggle(answer)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val deal = game.game.value?.player?.haggleDeals?.lastOrNull() ?: return@launch
            val sold = deal.pricePercent != null
            toast(haggleResult(deal, ui), if (sold) ToastType.Positive else ToastType.Info)
        }
    }

    /**
     * Leaves [oreId] with Ramon (D-1104): the row's bars (as many as the ore, the coal and the cash allow); the engine
     * takes the ore, the coal and the fee now and puts the bars in the bag overnight. A refusal toasts the reason.
     */
    private fun smeltOre(oreId: String) {
        val row = state.value.smelt?.rows?.firstOrNull { it.oreId == oreId } ?: return
        if (row.bars <= 0) {
            row.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.Smelt(oreId, row.bars)) { before, after ->
            "Ramon has ${barList(after.player.mining.smelting)} in the furnace for " +
                "${pesos(before.player.cash - after.player.cash)}. Ready tomorrow morning."
        }
    }

    /**
     * Fills the stepper's amount of board order [orderId] (CTL-823, D-302): buys from a sell order or sells into a buy
     * order through the engine's [Action.FillOrder]; a refusal toasts the engine's reason. The card's stepper starts
     * over afterwards.
     */
    private fun fillBoardOrder(orderId: Int) {
        val card = state.value.board?.orders?.firstOrNull { it.orderId == orderId } ?: return
        if (!card.enabled) {
            card.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val amount = card.amount
        val what = amountOf(card.itemId, amount)
        shopAct(Action.FillOrder(orderId, amount), ::boardRefusal) { before, after ->
            local.update { ui -> ui.copy(boardView = ui.boardView?.let { it.copy(amounts = it.amounts - orderId) }) }
            if (card.side == OrderSide.SELL) {
                "Bought $what from ${card.who} for ${pesos(before.player.cash - after.player.cash)}."
            } else {
                "Sold $what to ${card.who} for ${pesos(after.player.cash - before.player.cash)}."
            }
        }
    }

    /** Changes the board's Post tab choices while the board is open. */
    private fun post(change: (PostForm) -> PostForm) = local.update { ui ->
        ui.copy(boardView = ui.boardView?.let { it.copy(post = change(it.post)) })
    }

    /**
     * Posts the Post tab's order (CTL-824, D-302) as the sheet shows it: side, good, amount, the price kept in the
     * band, days ([Action.PostOrder]). The goods or the money leave at once; the form starts over and Mine shows the
     * order. A refusal toasts the engine's reason.
     */
    private fun postBoardOrder() {
        val sheet = state.value.board?.post ?: return
        val itemId = sheet.selected
        if (itemId == null || !sheet.enabled) {
            (sheet.why ?: sheet.empty)?.let { toast(it, ToastType.Warning) }
            return
        }
        val action = Action.PostOrder(itemId, sheet.quantity, sheet.price, sheet.days, sheet.side)
        shopAct(action, ::boardRefusal) { _, _ ->
            local.update { ui ->
                ui.copy(
                    boardView = ui.boardView?.copy(
                        tab = BoardTab.Mine,
                        post = PostForm(side = sheet.side, days = sheet.days),
                    ),
                )
            }
            postedLine(sheet)
        }
    }

    /** Changes the board's Contracts tab state while the board is open (CTL-826). */
    private fun contracts(change: (ContractsView) -> ContractsView) = local.update { ui ->
        ui.copy(boardView = ui.boardView?.let { it.copy(contracts = change(it.contracts)) })
    }

    /**
     * Signs open offer [contractId] for the card's stepper (CTL-826): all of it, or a part that leaves the rest open
     * ([Action.AcceptContract]). The buyer pays the fee now; a refusal toasts the engine's reason.
     */
    private fun signContract(contractId: Int) {
        val card = state.value.board?.contracts?.offers?.firstOrNull { it.contractId == contractId } ?: return
        if (!card.enabled) {
            card.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val part = card.amount.takeIf { it < card.max }
        shopAct(Action.AcceptContract(contractId, part), ::boardRefusal) { _, after ->
            contracts { it.copy(parts = it.parts - contractId) }
            val signed = after.state.contracts.filter { it.signedBy == after.player.id }.maxByOrNull { it.id }
            val first = signed?.let { " First delivery ${GameDate(it.firstDay).dayWeekLabel}." }.orEmpty()
            "Signed: ${amountOf(card.itemId, card.amount)} a night.$first"
        }
    }

    /** Offers the form's contract (CTL-826, [Action.OfferContract]), open to anyone; Mine shows it afterwards. */
    private fun offerBoardContract() {
        val sheet = state.value.board?.contracts?.form ?: return
        if (!sheet.enabled) {
            sheet.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val action = Action.OfferContract(
            itemId = sheet.selected,
            kgPerDay = sheet.kgPerDay,
            price = sheet.price,
            days = sheet.nights,
            side = sheet.form.side,
            startsIn = sheet.startsIn,
        )
        shopAct(action, ::boardRefusal) { _, _ ->
            local.update { ui ->
                ui.copy(
                    boardView = ui.boardView?.let {
                        it.copy(tab = BoardTab.Mine, contracts = it.contracts.copy(offering = false))
                    },
                )
            }
            val verb = if (sheet.form.side == OrderSide.BUY) "buy" else "deliver"
            "Offered: $verb ${amountOf(
                sheet.selected,
                sheet.kgPerDay,
            )} a night at ${pesos(sheet.price)}/${sheet.unit} " +
                "for ${sheet.nights} nights."
        }
    }

    /** Cancels the player's contract [contractId] ([Action.CancelContract]): before its first delivery only. */
    private fun cancelBoardContract(contractId: Int) {
        val card = state.value.board?.myContracts?.firstOrNull { it.contractId == contractId } ?: return
        if (!card.cancelEnabled) {
            card.cancelWhy?.let { toast(it, ToastType.Warning) }
            return
        }
        val signed = game.game.value?.state?.contracts?.firstOrNull { it.id == contractId }?.signed == true
        shopAct(Action.CancelContract(contractId), ::boardRefusal) { _, _ ->
            if (signed) "Contract cancelled. A fee paid stays with the Village Fund." else "Offer taken down."
        }
    }

    /** Takes the player's own order [orderId] down ([Action.CancelOrder]): goods or money back, the fee kept. */
    private fun takeDownOrder(orderId: Int) {
        val order = game.game.value?.state?.board?.firstOrNull { it.id == orderId } ?: return
        shopAct(Action.CancelOrder(orderId), ::boardRefusal) { _, _ ->
            if (order.side == OrderSide.SELL) {
                "Order down: ${amountOf(order.itemId, order.quantity)} back in your bag."
            } else {
                "Order down: ${pesos(order.quantity * order.price)} back in your wallet."
            }
        }
    }

    /**
     * Gives the Donate tab's amount to the running town project (CTL-933, [Action.Donate]); the toast thanks the player
     * and names the reputation it earned. A refusal toasts the engine's reason.
     */
    private fun donateMoney() {
        val sheet = state.value.fund?.donate ?: return
        val project = game.game.value?.state?.townProject?.project ?: return
        if (!sheet.enabled) {
            sheet.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.Donate(sheet.amount)) { before, after ->
            val given = before.player.cash - after.player.cash
            donationToast(project, pesos(given), after.player.reputation - before.player.reputation)
        }
    }

    /** Gives the row's stone or gravel to the running town project (CTL-933, [Action.DonateGoods]). */
    private fun donateGoods(itemId: String) {
        val row = state.value.fund?.donate?.goods?.firstOrNull { it.itemId == itemId } ?: return
        val project = game.game.value?.state?.townProject?.project ?: return
        if (!row.enabled) {
            row.why?.let { toast(it, ToastType.Warning) }
            return
        }
        shopAct(Action.DonateGoods(itemId, row.kg)) { before, after ->
            val kg = before.player.inventory.count(itemId) - after.player.inventory.count(itemId)
            donationToast(project, amountOf(itemId, kg), after.player.reputation - before.player.reputation)
        }
    }

    /**
     * Sells all of [itemId] in the bag to [buyer] (D-1104) at the engine's price; a refusal (closed, the fund can't
     * pay) toasts the engine's reason and nothing changes hands.
     */
    private fun sellOre(buyer: OreBuyer, itemId: String) {
        val held = game.game.value?.player?.inventory?.count(itemId) ?: return
        val action = when (buyer) {
            OreBuyer.Hardware -> Action.SellToHardware(itemId, held)
            OreBuyer.Junkshop -> Action.SellToJunkshop(itemId, held)
            OreBuyer.Fund -> Action.SellToFund(itemId, held)
        }
        shopAct(action) { before, after ->
            val to = when (buyer) {
                OreBuyer.Hardware -> "Teddy"
                OreBuyer.Junkshop -> "Joel"
                OreBuyer.Fund -> "the Village Fund"
            }
            "Sold ${amountOf(itemId, held)} to $to for ${pesos(after.player.cash - before.player.cash)}."
        }
    }

    /**
     * Works [job] from the jobs board (D-204): waits for its next start when the row says so ([Action.Wait], no
     * stamina), then [Action.WorkShift]. A row that can't be done toasts why; a refusal toasts the engine's reason (a
     * wait already made stays). On success the board closes and the shift card shows, unless the day ended.
     */
    private fun workJob(job: Job) {
        val row = state.value.jobs?.allRows?.firstOrNull { it.job == job } ?: return
        if (!row.enabled) {
            row.detail?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val first = game.game.value ?: return@launch
            if (row.wait > 0) {
                val waited = game.act(Action.Wait(row.wait)) ?: return@launch
                waited.rejection?.let {
                    toast(it.message(), ToastType.Warning)
                    return@launch
                }
            }
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.WorkShift(job)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            if (after.state.date != first.state.date) {
                local.update { it.copy(jobsOpen = false) }
                return@launch
            }
            local.update {
                it.copy(
                    jobsOpen = false,
                    feedback = Feedback(++feedbacks, floatsOf(before.player, after.player)),
                    shift = shiftCard(++shifts, job, before.player, after.player, after.state),
                )
            }
        }
    }

    /** Buys the cooperative sheet's quantity of bait through the engine (CTL-707); a refusal toasts its reason. */
    private fun buyBait() {
        val sheet = state.value.coop ?: return
        val count = sheet.bait.quantity
        shopAct(Action.BuyBait(count)) { before, after ->
            shop.update { it?.copy(quantity = null) }
            "Bought $count bait for ${pesos(before.player.cash - after.player.cash)}."
        }
    }

    /** Buys the cooperative sheet's quantity of pet treats (CTL-908); a refusal toasts its reason. */
    private fun buyPetTreat() {
        val count = state.value.coop?.treats?.quantity ?: return
        shopAct(Action.BuyPetTreat(count), refusal = { it.petReason() ?: it.message() }) { before, after ->
            shop.update { it?.copy(treatQuantity = null) }
            "Bought $count pet ${if (count == 1L) "treat" else "treats"} for " +
                "${pesos(before.player.cash - after.player.cash)}."
        }
    }

    /**
     * Buys the pantry row's amount of [itemId] (CTL-925): a Disabled row toasts why; a refusal toasts the engine's
     * reason; else "Bought 2 coconut milk for ₱60.".
     */
    private fun buyPantry(itemId: String) {
        val row = state.value.coop?.pantry?.firstOrNull { it.itemId == itemId } ?: return
        row.why?.let {
            toast(it, ToastType.Warning)
            return
        }
        val count = row.quantity
        shopAct(Action.BuyPantry(itemId, count), refusal = { it.pantryReason() ?: it.message() }) { before, after ->
            shop.update { it?.copy(pantryQuantities = it.pantryQuantities - itemId) }
            pantryBoughtToast(itemId, count, before.player.cash - after.player.cash)
        }
    }

    /**
     * **Feed and pet** on the care sheet (CTL-908): a blocked sheet toasts why; else [Action.CarePet] with the selected
     * food. Accepted: the sheet closes, the love emote pops over the pet and "Mochi purrs. Petted and fed today:
     * happy." toasts (a dog wags).
     */
    private fun carePet() {
        val sheet = state.value.petCare ?: return
        sheet.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        val food = sheet.rows.firstOrNull { it.selected } ?: return
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(Action.CarePet(food.itemId, food.quality)) ?: return@launch
            outcome.rejection?.let {
                toast(it.petReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            local.update { it.copy(petCareView = null) }
            // Passing out on the last minutes ended the day: the night card tells the rest.
            if (after.state.date != before.state.date) return@launch
            val pet = after.player.pet ?: return@launch
            local.update { it.copy(petEmote = PetEmoteUi(++emotes)) }
            toast(petCaredToast(pet), ToastType.Positive)
        }
    }

    /**
     * **Have a baby** / **Adopt** on the start-family card (CTL-917): a blocked button toasts why; else
     * [Action.StartFamily] for [kind]. Accepted: the card closes and "Your baby arrives in 14 days." toasts.
     */
    private fun startFamily(kind: Birth) {
        val card = state.value.startFamily ?: return
        (if (kind == Birth.BABY) card.babyBlocked else card.adoptBlocked)?.let {
            toast(it, ToastType.Warning)
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.StartFamily(kind)) ?: return@launch
            outcome.rejection?.let {
                toast(it.familyReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(startFamilyOpen = false) }
            val after = game.game.value ?: return@launch
            after.player.family.expecting?.let {
                toast(expectingLine(it, after.state.date.day), ToastType.Positive)
            }
        }
    }

    /** **Retire** on the Family card (CTL-974): a blocked option toasts why; else the retire card opens. */
    private fun openRetire(childId: String) {
        val option = state.value.startFamily?.retire?.firstOrNull { it.childId == childId } ?: return
        option.blocked?.let {
            toast(it, ToastType.Warning)
            return
        }
        local.update { it.copy(startFamilyOpen = false, retireView = RetireView(childId = childId)) }
    }

    /** The atlas's creator, read once (CTL-974); empty when the atlas isn't there (tests, a placeholder atlas). */
    private suspend fun loadCreator(): CreatorData = creatorData ?: run {
        val text = runCatching { resources.read(Atlas.JSON).decodeToString() }.getOrNull()
        val data = text?.let { runCatching { CreatorData(Atlas.parseCreator(it), Atlas.parseLooks(it)) }.getOrNull() }
            ?: CreatorData(emptyList(), emptyMap())
        data.also { creatorData = it }
    }

    /**
     * **Retire** on the retire card (CTL-974): [Action.Retire]; refused, the engine's reason toasts and the card stays.
     * Accepted, the look sheet opens from the parent's look (none without a creator: the new generation card).
     */
    private fun confirmRetire() {
        val card = state.value.retire ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.Retire(card.childId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.retireReason(), ToastType.Warning)
                return@launch
            }
            val data = loadCreator()
            val running = game.game.value ?: return@launch
            val start = running.look.ifEmpty { data.looks["player"].orEmpty() }
            val view = if (data.creator.isEmpty()) {
                RetireView(newGeneration = true)
            } else {
                RetireView(look = LookEdit(creatorChoices(data.creator, start)))
            }
            local.update { it.copy(retireView = view) }
        }
    }

    private fun stepLook(change: (List<CreatorFamily>, List<LookOption>) -> List<LookOption>) {
        val creator = creatorData?.creator ?: return
        local.update { ui ->
            val edit = ui.retireView.look ?: return@update ui
            ui.copy(retireView = ui.retireView.copy(look = LookEdit(change(creator, edit.choices))))
        }
    }

    /** **Done** on the look sheet (CTL-974): the look is saved to the slot, then the new generation card shows. */
    private fun finishLook() {
        val edit = state.value.retireView.look ?: return
        val creator = creatorData?.creator ?: return
        viewModelScope.launch {
            game.updateLook(CharacterLook.of(creator, edit.choices).layers)
            local.update { it.copy(retireView = RetireView(newGeneration = true)) }
        }
    }

    /** **Rename** on the arrival card (CTL-917): [Action.RenameChild]; a name the engine refuses shows under the field. */
    private fun renameChild() {
        val card = state.value.childArrival ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.RenameChild(card.childId, card.name)) ?: return@launch
            outcome.rejection?.let { rejection ->
                if (rejection is Rejection.InvalidName) {
                    local.update { it.copy(arrivalView = it.arrivalView.copy(error = rejection.familyReason())) }
                } else {
                    toast(rejection.familyReason() ?: rejection.message(), ToastType.Warning)
                }
                return@launch
            }
            local.update { it.copy(arrivalView = it.arrivalView.copy(name = null, error = null)) }
            game.game.value?.player?.family?.children?.firstOrNull { it.id == card.childId }?.let {
                toast(renamedToast(it.name), ToastType.Positive)
            }
        }
    }

    /** **Future** in a young adult's talk box (CTL-972): the talk ends and their choice card opens. */
    private fun openFuture() {
        val visit = shop.value?.takeIf { it.talking } ?: return
        val running = game.game.value ?: return
        running.player.choosingChild(visit.villagerId, running.state.date) ?: return
        shop.value = null
        local.update { it.copy(futureView = it.futureView.copy(open = visit.villagerId, confirming = false)) }
    }

    /**
     * **Help at home** or the own-life confirm's **Move out** (CTL-972): [Action.ChooseFuture]; accepted, the card goes
     * and a toast says what was chosen; refused, the engine's reason toasts and the card stays.
     */
    private fun chooseFuture(future: Future) {
        val card = state.value.futureChoice ?: return
        val running = game.game.value ?: return
        val child = running.player.family.children.firstOrNull { it.id == card.childId } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.ChooseFuture(card.childId, future)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(futureView = FutureView(later = it.futureView.later)) }
            val words = if (future == Future.HELPER) helperChosenToast(child) else ownLifeChosenToast(child)
            toast(words, ToastType.Positive)
        }
    }

    /** **Name it** on the stray's card (CTL-908): [Action.AdoptStray]; a name the engine refuses shows under the field. */
    private fun adoptStray() {
        val card = state.value.stray ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.AdoptStray(card.name)) ?: return@launch
            outcome.rejection?.let { rejection ->
                if (rejection is Rejection.BadPetName) {
                    local.update { it.copy(strayView = it.strayView.copy(error = rejection.petReason())) }
                } else {
                    toast(rejection.petReason() ?: rejection.message(), ToastType.Warning)
                }
                return@launch
            }
            local.update { it.copy(strayView = StrayView()) }
            game.game.value?.player?.pet?.let { toast(strayHomeToast(it), ToastType.Positive) }
        }
    }

    /**
     * **Not now** on the stray's card (CTL-908): the first time the card goes for today and comes back tomorrow (the day
     * is kept here, not saved); on a later morning it sends [Action.DeclineStray] and the stray is gone.
     */
    private fun postponeStray() {
        val today = game.game.value?.state?.date?.day ?: return
        val view = local.value.strayView
        if (!view.lastCall(today)) {
            local.update { it.copy(strayView = it.strayView.copy(postponedOn = today, error = null)) }
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.DeclineStray) ?: return@launch
            outcome.rejection?.let {
                toast(it.petReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            local.update { it.copy(strayView = StrayView()) }
            toast(STRAY_GONE_TOAST)
        }
    }

    /** **Take Mochi home** in Pilar's talk box (CTL-908): [Action.BringPetHome]; a refusal toasts why. */
    private fun takePetHome() {
        val visit = shop.value ?: return
        val player = game.game.value?.player ?: return
        if (player.takeHomeButton(visit.villagerId) == null) return
        player.takeHomeBlocked()?.let {
            toast(it, ToastType.Warning)
            return
        }
        shopAct(Action.BringPetHome, refusal = { it.petReason() ?: it.message() }) { _, after ->
            after.player.pet?.let(::petHomeToast) ?: "Home again."
        }
    }

    /** Buys one animal of [kind] (CTL-808); the engine refuses without the permit, the room, the level or the cash. */
    private fun buyAnimal(kind: AnimalKind) {
        shopAct(Action.BuyAnimal(kind)) { before, after ->
            val name = if (kind == AnimalKind.CHICKEN) "a chick" else "a piglet"
            "Bought $name for ${pesos(before.player.cash - after.player.cash)}."
        }
    }

    /** Buys the cooperative sheet's quantity of feed (CTL-808) at the engine's price (the butcher's 15% off). */
    private fun buyFeed() {
        val kg = state.value.coop?.feed?.quantity ?: return
        shopAct(Action.BuyFeed(kg)) { before, after ->
            shop.update { it?.copy(quantity = null) }
            "Bought $kg kg of feed for ${pesos(before.player.cash - after.player.cash)}."
        }
    }

    /** A tap on the coop or pen in reach opens its animals sheet; only a butcher has one (CTL-808). */
    private fun openAnimals(place: AnimalPlace) {
        val player = game.game.value?.player ?: return
        if (state.value.inReach?.interactable?.kind != place.use) return
        if (player.role != Role.BUTCHER) {
            toast("Butchers keep animals.", ToastType.Warning)
            return
        }
        local.update { it.copy(animalsPlace = place) }
    }

    /**
     * Feeds every animal not fed today (CTL-808): a refusal the screen can foresee toasts as the Disabled button
     * says; else [Action.FeedAnimals], the floats, and "Fed 4 animals. Feed left: 0.4 kg." from the engine's state.
     */
    private fun feedAll() {
        val running = game.game.value ?: return
        running.state.feedAllBlocked(running.player)?.let {
            toast(it.detail, ToastType.Warning)
            return
        }
        shopAct(Action.FeedAnimals) { before, after ->
            val fed = before.player.animals.count { !it.fedToday }
            val noun = if (fed == 1) "animal" else "animals"
            "Fed $fed $noun. Feed left: ${kgOf(after.player.feedGrams)} kg."
        }
    }

    /**
     * Butchers [animalId] (CTL-809): what the sheet's row says keeps it off (Too late, Too tired) toasts and sends
     * nothing; else [Action.Butcher], and "Butchered Pig 5: 32 kg of pork in your bag." from the engine's state.
     */
    private fun butcherAnimal(animalId: Int) {
        val row = state.value.animals?.rows?.firstOrNull { it.id == animalId } ?: return
        val deal = row.butcher ?: return
        deal.blocked?.let {
            toast(it.detail, ToastType.Warning)
            return
        }
        shopAct(Action.Butcher(animalId)) { before, after ->
            val gained = after.player.inventory.totals
                .mapValues { (id, n) -> n - before.player.inventory.count(id) }
                .filterValues { it > 0 }
            val meat = gained.entries.joinToString(" and ") { (id, n) -> "$n kg of ${itemName(id).lowercase()}" }
            "Butchered ${row.name}: $meat in your bag."
        }
    }

    /**
     * Sells [animalId] live (CTL-809): a disease or the row's other reason toasts and sends nothing; else
     * [Action.SellAnimal], and "Sold Pig 5 live for ₱1,920." with the engine's price.
     */
    private fun sellAnimalLive(animalId: Int) {
        val row = state.value.animals?.rows?.firstOrNull { it.id == animalId } ?: return
        val deal = row.sellLive ?: return
        deal.blocked?.let {
            toast(it.detail, ToastType.Warning)
            return
        }
        shopAct(Action.SellAnimal(animalId)) { before, after ->
            "Sold ${row.name} live for ${pesos(after.player.cash - before.player.cash)}."
        }
    }

    /** Orders Mel's selected dish (CTL-606): eaten there (asking first past the day's full meals) or taken away. */
    private fun orderMeal(eatHere: Boolean) {
        val itemId = state.value.eatery?.selected ?: return
        if (eatHere) {
            askThenEat(Action.OrderMeal(itemId, eatHere = true), itemId)
        } else {
            shopAct(Action.OrderMeal(itemId, eatHere = false)) { _, _ -> "${itemName(itemId)} is in your bag." }
        }
    }

    /**
     * Cooks the batches the kitchen sheet shows for [recipeId] (CTL-887): the engine's refusal toasts; else the
     * floats and "Cooked 4 vegetable stew · +40 Cooking XP", and the row's stepper goes back to 1.
     */
    private fun cookRecipe(recipeId: String) {
        val row = state.value.cook?.rows?.firstOrNull { it.recipeId == recipeId } ?: return
        shopAct(Action.Cook(recipeId, row.batches)) { before, after ->
            local.update { ui -> ui.copy(cookBatches = ui.cookBatches?.plus(recipeId to 1)) }
            cookedToast(
                row.dishId,
                after.player.inventory.count(row.dishId) - before.player.inventory.count(row.dishId),
                after.player.xp(Skill.COOKING) - before.player.xp(Skill.COOKING),
            )
        }
    }

    /**
     * Moves the chest sheet's selected amount (CTL-888): Store from the bag, Take from the chest. A refusal toasts
     * the engine's reason; after a success the sheet stays open, the choice kept while units are left (the grids
     * clamp the amount), else cleared.
     */
    private fun moveStorage() {
        val sheet = state.value.storage ?: return
        val cell = sheet.selected ?: return
        val amount = sheet.amount.toLong()
        val action = if (sheet.fromChest) {
            Action.TakeItems(cell.itemId, cell.quality, amount)
        } else {
            Action.StoreItems(cell.itemId, cell.quality, amount)
        }
        viewModelScope.launch {
            val outcome = game.act(action) ?: return@launch
            val rejection = outcome.rejection
            if (rejection != null) {
                toast(rejection.message(), ToastType.Warning)
            } else {
                toast(
                    (if (sheet.fromChest) "Took " else "Stored ") +
                        "${sheet.amount} ${itemName(cell.itemId).lowercase()}.",
                    ToastType.Positive,
                )
            }
        }
    }

    /** Eats [itemId] by [meal], asking first when it is past the day's full meals (D-1301). */
    private fun askThenEat(meal: Action, itemId: String, quality: Quality = Quality.NORMAL) {
        val running = game.game.value ?: return
        val ask = running.state.mealConfirm(running.player, itemId, quality)
        if (ask == null) {
            eat(meal)
        } else {
            pendingMeal = meal
            local.update { it.copy(mealConfirm = ask) }
        }
    }

    /** Plays a meal through the engine: the stamina (and money) floats and "Meals today: N of 3" (D-1301). */
    private fun eat(meal: Action) {
        shopAct(meal) { _, after -> after.state.mealsToast(after.player) }
    }

    /** Plays a counter's [action]: a refusal toasts the engine's reason; else the money float and [done]'s toast. */
    private fun shopAct(
        action: Action,
        refusal: (Rejection) -> String = { it.message() },
        done: (RunningGame, RunningGame) -> String,
    ) {
        viewModelScope.launch {
            val before = game.game.value ?: return@launch
            val outcome = game.act(action) ?: return@launch
            outcome.rejection?.let {
                toast(refusal(it), ToastType.Warning)
                return@launch
            }
            val after = game.game.value ?: return@launch
            local.update { it.copy(feedback = Feedback(++feedbacks, floatsOf(before.player, after.player))) }
            toast(done(before, after), ToastType.Positive)
        }
    }

    /** Goes to bed; after midnight the late-sleep notice asks first (D-206), and before 18:00 too (CTL-876). */
    private fun sleep() {
        val running = game.game.value ?: return
        val clock = running.player.clock
        if (sleepAsks(clock)) {
            local.update { it.copy(lateSleep = if (clock.isAfterMidnight) lateSleepOf(running) else EARLY_SLEEP) }
        } else {
            viewModelScope.launch { game.act(Action.Sleep) }
        }
    }

    /**
     * How far your house stands built (D-804): an upgrade bought today shows from tomorrow, when the builders have
     * finished overnight (the engine's stamina and tax count it at once).
     */
    private fun builtHouse(): Int = (dayStart ?: game.game.value?.player)?.houseLevel ?: 0

    private fun doorAt(tile: Tile): Door? = local.value.map?.let { maps[it.id]?.second?.doorAt(tile) }

    private fun goThrough(door: Door) {
        val player = game.game.value?.player ?: return
        val target = if (door.targetMap.startsWith(HOUSE_MAP_PREFIX)) homeMapOf(builtHouse()) else door.targetMap
        viewModelScope.launch { arrive(target, door.targetSpawn) }
    }

    /** Loads [mapId] (once) and puts the player at its [spawn], or the map's middle without one. */
    private suspend fun arrive(mapId: String, spawn: String) {
        val loaded = load(mapId)
        if (loaded == null) {
            if (local.value.map == null) {
                local.update { it.copy(loading = false, error = "The map $mapId doesn't load.") }
            } else {
                toast("That door doesn't open yet.", ToastType.Warning)
            }
            return
        }
        val map = loaded.first
        val at = map.spawns[spawn] ?: PixelPoint(map.pixelWidth / 2, map.pixelHeight / 2)
        // CTL-1001: a room is entered on foot; riding is outdoors only.
        if (mapId !in OUTDOOR_MAPS && game.game.value?.player?.riding != null) game.act(Action.RideVehicle(null))
        pickerPlot.value = null
        shop.value = null
        neighbourTalking.value = null
        stallVisit.value = null
        bagVisit.value = null
        local.update {
            it.copy(
                map = map,
                arrival = Arrival(mapId, at, ++arrivals),
                tile = map.tileAt(at),
                facing = Facing.Down,
                casting = null,
                catchCard = null,
                trapsOpen = false,
                quarrySheet = null,
                orePlace = null,
                projectsOpen = false,
                fundBoardView = null,
                townBoardOpen = false,
                officesView = null,
                chiefDeskView = null,
                cookBatches = null,
                workbenchOpen = false,
                tradesOpen = false,
                storageView = null,
                foodCartView = null,
                festivalStallView = null,
                jewelerView = null,
                hallOfFameView = null,
                hallPhotoOpen = false,
                rentStall = null,
                petCareView = null,
                startFamilyOpen = false,
                sickOpen = false,
                scorchedOpen = false,
                petEmote = null,
                animalsPlace = null,
                jobsOpen = false,
                boardView = null,
                contestView = null,
                takeDown = null,
            )
        }
        game.moved(mapId, map.tileAt(at).x, map.tileAt(at).y)
    }

    /**
     * [mapId] and its collision grid, read once from the resources; null when it doesn't load. The village draws your
     * house as the player's upgrades have grown it (CTL-828, [withHouse]), each step's map and grid built once.
     */
    private suspend fun load(mapId: String): Pair<TiledMap, CollisionGrid>? {
        val parsed = parsedMaps[mapId] ?: runCatching {
            TiledMap.parse(mapId, resources.read("files/maps/$mapId.tmj").decodeToString())
        }.getOrNull()?.also { parsedMaps[mapId] = it } ?: return null
        val level = if (mapId == VILLAGE) builtHouse() else 0
        val base = houseSteps.getOrPut(mapId to level) {
            val map = parsed.withHouse(level)
            map to CollisionGrid.of(map)
        }
        // The festival's bunting, parols and table (CTL-868): from 12:00 on a festival day, else none of it.
        val dress = game.game.value?.let(::dressNow)
        dressed = dress
        val stepped = if (parsed.hasFestival) {
            dressedSteps.getOrPut(Triple(mapId, level, dress)) {
                val map = base.first.withFestival(dress)
                map to CollisionGrid.of(map)
            }
        } else {
            base
        }
        // Your house: the player's furniture where they placed it (CTL-855), rebuilt when the layout changed.
        val home = game.game.value?.player?.furniture?.takeIf { it.room.map == mapId }
        val shown = if (home == null) {
            stepped
        } else {
            // The framed photos' files are read once the house is shown (CTL-955).
            loadPhotoFiles(home.framed.filter { it.placement != null }.map { it.photoId })
            val layout = home.placed + home.hung
            // CTL-966: a scorched kitchen counter draws under the scrim's tint.
            val scorched = game.game.value?.player?.scorched != null
            val key = Triple(mapId, layout, scorched)
            furnished?.takeIf { it.first == key }?.second
                ?: stepped.first.withFurniture(home.placed, home.hung, scorched)
                    .let { it to CollisionGrid.of(it) }
                    .also { furnished = key to it }
        }
        maps[mapId] = shown
        return shown
    }

    /** Changes the open Chief's desk's view (CTL-939). */
    private fun deskViewed(change: (ChiefDeskView) -> ChiefDeskView) {
        if (local.value.chiefDeskView == null) return
        local.update { ui -> ui.copy(chiefDeskView = ui.chiefDeskView?.let(change)) }
    }

    /** **−10%** / **+10%** (CTL-939): the draft moves a step within the band; a Disabled step toasts the limit. */
    private fun stepDeskRate(up: Boolean) {
        val view = local.value.chiefDeskView ?: return
        val rate = view.rate?.takeIf { view.page == DeskPage.Rate } ?: return
        val button = state.value.chiefDesk?.rate?.let { if (up) it.up else it.down } ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val world = game.game.value?.state ?: return
        val step = world.tunables.government.rateStepPercent
        val draft = world.draftPercent(rate, view.percent)
        deskViewed { it.copy(percent = world.draftPercent(rate, draft + if (up) step else -step)) }
    }

    /** **−₱500** / **+₱500** (CTL-948): the fiesta budget's draft moves a step; a Disabled step toasts the range. */
    private fun stepDeskBudget(up: Boolean) {
        val view = local.value.chiefDeskView?.takeIf { it.page == DeskPage.Fiesta } ?: return
        val button = state.value.chiefDesk?.fiesta?.let { if (up) it.up else it.down } ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val world = game.game.value?.state ?: return
        val step = world.tunables.government.fiestaBudgetStepPesos
        val draft = world.draftBudget(view.budget)
        deskViewed { it.copy(budget = world.draftBudget(draft + if (up) step else -step)) }
    }

    /** **Ask for a recall** (CTL-948): a Disabled button toasts why; else AskRecall and a toast with the count. */
    private fun askRecall() {
        val button = state.value.offices?.recall?.ask ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val before = game.game.value?.state?.recallAskers?.size ?: 0
            val outcome = game.act(Action.AskRecall) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            val needed = outcome.state.tunables.government.recallAskers
            toast(recallAskedToast(before + 1, needed), ToastType.Positive)
        }
    }

    /**
     * **Skim ₱N** (CTL-961): a Disabled button toasts why; else SkimProject, back to the desk's rows and "₱1,500 is in
     * your pocket." (the row is gone once skimmed).
     */
    private fun skimProject() {
        val button = state.value.chiefDesk?.skim?.skim ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val pesos = game.game.value?.state?.let { world -> world.townProject?.let { world.skimPesos(it.project) } }
            ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.SkimProject) ?: return@launch
            outcome.rejection?.let {
                toast(outcome.state.deskWhy(it), ToastType.Warning)
                return@launch
            }
            deskViewed { ChiefDeskView() }
            toast(skimToast(pesos), ToastType.Positive)
        }
    }

    /** **Send to the council** (CTL-939): ProposeChange with the page's change, a toast, back to the rows. */
    private fun sendToCouncil() {
        val view = local.value.chiefDeskView ?: return
        val desk = state.value.chiefDesk ?: return
        val button = when (view.page) {
            DeskPage.Home, DeskPage.Skim -> null
            DeskPage.Rate -> desk.rate?.send
            DeskPage.Project -> desk.project?.send
            DeskPage.Fiesta -> desk.fiesta?.send
            DeskPage.Treasurer -> desk.treasurer?.send
            DeskPage.Franchise -> desk.franchise?.send
            DeskPage.Quota -> desk.quota?.send
        } ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val change = game.game.value?.state?.deskChange(view) ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.ProposeChange(change)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            deskViewed { ChiefDeskView() }
            toast(SENT_TOAST, ToastType.Positive)
        }
    }

    /** Changes the open Offices sheet's view (CTL-937). */
    private fun officesViewed(change: (OfficesView) -> OfficesView) {
        if (local.value.officesView == null) return
        local.update { ui -> ui.copy(officesView = ui.officesView?.let(change)) }
    }

    /** **File · Councilor** (CTL-937): a Disabled button toasts why; else FileForOffice, a toast, the offices again. */
    private fun submitFiling() {
        val view = local.value.officesView ?: return
        val button = state.value.offices?.filing?.file ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.FileForOffice(view.seat, view.promise)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            officesViewed { it.copy(page = OfficesPage.Home) }
            toast(filedToast(view.seat, townLevelNow()), ToastType.Positive)
        }
    }

    /** **Withdraw** (CTL-937): WithdrawCandidacy and a toast, or the engine's reason. */
    private fun withdrawCandidacy() {
        val button = state.value.offices?.withdraw ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        viewModelScope.launch {
            val outcome = game.act(Action.WithdrawCandidacy) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(WITHDREW_TOAST, ToastType.Positive)
        }
    }

    /** A name on the ballot picked or unpicked (CTL-937): view state only. */
    private fun pickCandidate(seat: Seat, holder: Holder) {
        val world = game.game.value?.state ?: return
        if (local.value.officesView?.page != OfficesPage.Ballot || holder !in world.ballotFor(seat)) return
        officesViewed { world.picked(it, seat, holder) }
    }

    /** **Cast your vote** (CTL-937): CastVote with the picks; a toast, back to the offices ("You voted today."). */
    private fun submitBallot() {
        val view = local.value.officesView ?: return
        val button = state.value.offices?.ballot?.cast ?: return
        if (!button.enabled) {
            button.why?.let { toast(it, ToastType.Warning) }
            return
        }
        val (chief, council) = game.game.value?.state?.ballotOf(view) ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.CastVote(chief, council)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            officesViewed { OfficesView() }
            toast(VOTE_TOAST, ToastType.Positive)
        }
    }

    /** **Take office** on a win (CTL-937): Rosa's oath plays over the world; nothing is sent. */
    private fun takeOffice() {
        val card = local.value.electionResults ?: return
        val seat = card.won ?: return
        val player = game.game.value?.player ?: return
        val scene = oathSceneUi(player, OathUi(seat, card.termEnds), ++scenes)
        if (scene == null) {
            toast(tookOfficeToast(OathUi(seat, card.termEnds), townLevelNow()), ToastType.Positive)
            local.update { it.copy(electionResults = null) }
            return
        }
        local.update { it.copy(heartScene = scene, electionResults = null) }
    }

    /** The hearing's scene starts (CTL-961): the senior councilor reads the outcome; the landfall and morning cards wait. */
    private fun startHearing(hearing: HearingResult) {
        val running = game.game.value
        val scene = running?.let { it.state.hearingSceneUi(it.player, hearing, ++scenes) }
        local.update { it.copy(hearing = null, heartScene = scene) }
        if (scene == null) hearingToasts(hearing)
    }

    /** The hearing is over or skipped (CTL-961): the scene goes, the outcome toasts, then the stall-sales toast. */
    private fun finishHearing(hearing: HearingResult) {
        local.update { it.copy(heartScene = null) }
        hearingToasts(hearing)
    }

    private fun hearingToasts(hearing: HearingResult) {
        val toasts = game.game.value?.state?.hearingToasts(hearing) ?: return
        toast(toasts[0], ToastType.Warning)
        viewModelScope.launch {
            delay(HEARING_TOAST_GAP_MS)
            toast(toasts[1], ToastType.Warning)
        }
    }

    /** The oath is over or skipped (CTL-937): the scene goes, the toast says the seat and the term. */
    private fun finishOath(oath: OathUi) {
        local.update { it.copy(heartScene = null) }
        toast(tookOfficeToast(oath, townLevelNow()), ToastType.Positive)
    }

    /** The village's level now (CTL-996), for the words that name the seat. */
    private fun townLevelNow(): TownLevel = game.game.value?.state?.townLevel ?: TownLevel.VILLAGE

    /** Opens the Fund board at the chief desk (CTL-935) and, the first time, unlocks the phone's Village Fund row. */
    private fun openFundBoard() {
        if (!state.value.fundBoardButton) return
        local.update { it.copy(fundBoardView = FundBoardView()) }
        val running = game.game.value ?: return
        if (!running.tutorial.fundBoardSeen) {
            viewModelScope.launch { game.updateTutorial(running.tutorial.copy(fundBoardSeen = true)) }
        }
    }

    /** Changes the open Fund board's view: the phone's when it shows the board, else the Hall's. */
    private fun fundBoardViewed(change: (FundBoardView) -> FundBoardView) {
        val onPhone = phoneScreen.value as? PhoneScreen.FundBoard
        if (onPhone != null) {
            phoneScreen.value = PhoneScreen.FundBoard(change(onPhone.view))
        } else if (local.value.fundBoardView != null) {
            local.update { ui -> ui.copy(fundBoardView = ui.fundBoardView?.let(change)) }
        }
    }

    /** A line's entries back to the lines; with none open, the phone's board back to the Bank app, the Hall's closed. */
    private fun fundBoardBack() {
        val onPhone = phoneScreen.value as? PhoneScreen.FundBoard
        val open = onPhone?.view ?: local.value.fundBoardView ?: return
        when {
            open.line != null -> fundBoardViewed { it.copy(line = null) }
            onPhone != null -> phoneScreen.value = PhoneScreen.Bank
            else -> local.update { it.copy(fundBoardView = null) }
        }
    }

    /**
     * Opens the Collection app at [view] and remembers today as the day it was last opened (CTL-946: the tile's NEW).
     * The save keeps [TutorialProgress.bookSeenDay]; the session's memory of a find since is cleared.
     */
    private fun openBook(view: BookView) {
        phoneScreen.value = PhoneScreen.Collection(view)
        local.update { it.copy(bookFresh = false) }
        val running = game.game.value ?: return
        val today = running.state.date.day
        if (running.tutorial.bookSeenDay != today) {
            viewModelScope.launch { game.updateTutorial(running.tutorial.copy(bookSeenDay = today)) }
        }
    }

    /** A tap on the first-find card: the phone at its page, on its entry. Not over a night card or a haggle. */
    private fun openFirstFind() {
        val ui = state.value
        val card = ui.firstFind ?: return
        if (ui.hud == null || ui.night != null || ui.wake != null || ui.haggle != null || ui.caveIn != null) return
        firstFindJob?.cancel()
        local.update { it.copy(firstFind = null) }
        openBook(BookView(card.set, open = card.itemId))
    }

    /**
     * What an action added to the book (CTL-946), seen from the player's state, whatever the source (a harvest, a catch,
     * a mined find, a cooked batch): a Positive toast for each new entry, the first-find card for the first entry of a
     * set, and the tile's NEW. [before] is the book's ids as the state was last seen (null: the first state, nothing new).
     */
    private fun booked(before: Set<String>?, player: Player, tunables: Tunables) {
        if (before == null) return
        val fresh = player.book.keys.filter { it !in before }
        if (fresh.isEmpty()) return
        val more = if (fresh.size > 1) " (+${fresh.size - 1} more)" else ""
        // A beat after the action's own toast ("Cooked 6 ...", "The traps held ..."), so it doesn't replace it.
        viewModelScope.launch {
            delay(FIND_TOAST_DELAY_MS)
            toast(firstFindToast(fresh.first()) + more, ToastType.Positive)
        }
        if (phoneScreen.value !is PhoneScreen.Collection) local.update { it.copy(bookFresh = true) }
        val first = fresh.firstOrNull { id ->
            val set = collectionSetOf(id) ?: return@firstOrNull false
            collectionEntries(set).none { it in before }
        } ?: return
        val set = collectionSetOf(first) ?: return
        val find = NewFind(first, set, player.book.getValue(first).best)
        showFirstFind(FirstFindUi(first, set, firstFindCard(find, collectionProgress(player, set), tunables)))
    }

    /** The first-find card for 3 seconds, once the night's cards are away (CTL-946); it never holds play. */
    private fun showFirstFind(card: FirstFindUi) {
        firstFindJob?.cancel()
        firstFindJob = viewModelScope.launch {
            local.first {
                it.night == null && it.contestResults == null && it.photoContestResults == null &&
                    it.fairResults == null && it.electionResults == null && it.hearing == null &&
                    it.setComplete.isEmpty() && it.townLevelUp == null && it.landfall == null && it.morning == null
            }
            local.update { it.copy(firstFind = card) }
            delay(FIRST_FIND_MS)
            local.update { it.copy(firstFind = null) }
        }
    }

    /** Opens a reached guide [day] (and saves it read), or back to the guide's list with null (CTL-857). */
    private fun openGuideDay(day: Int?) {
        if (phoneScreen.value !is PhoneScreen.Guide) return
        if (day == null) {
            phoneScreen.value = PhoneScreen.Guide(open = null)
            return
        }
        val running = game.game.value ?: return
        if (day !in GUIDE_DAYS || !running.guideReached(day)) return
        phoneScreen.value = PhoneScreen.Guide(open = day)
        if (day !in running.tutorial.guideRead) {
            viewModelScope.launch {
                game.updateTutorial(running.tutorial.copy(guideRead = running.tutorial.guideRead + day))
            }
        }
    }

    /** Opens [from]'s thread (one with notices) in the Messages app and marks it read up to today (CTL-858). */
    private fun openMessagesThread(from: NoticeFrom) {
        if (phoneScreen.value !is PhoneScreen.Messages) return
        val running = game.game.value ?: return
        val vote = from == NoticeFrom.VILLAGE_HALL && (
            running.state.councilVoteCard(running.player) != null || running.state.recallCard(running.player) != null
            )
        if (running.player.inbox.none { it.from == from } && !vote) return
        phoneScreen.value = PhoneScreen.Messages(open = from)
        if (running.player.unreadNotices(from).isNotEmpty()) {
            viewModelScope.launch { game.act(Action.ReadNotices(from)) }
        }
    }

    /** **No** / **Yes** on the council vote card (CTL-940): CouncilVote; the card then says "You voted yes.". */
    private fun voteOnProposal(yes: Boolean) {
        val running = game.game.value ?: return
        val card = running.state.councilVoteCard(running.player)?.takeIf { it.canVote } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.CouncilVote(card.proposalId, yes)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(youVotedLine(yes), ToastType.Positive)
        }
    }

    /** **Keep** / **Recall** on the recall card (CTL-948): RecallVote; the card then says "You voted to keep.". */
    private fun voteOnRecall(keep: Boolean) {
        val running = game.game.value ?: return
        running.state.recallCard(running.player)?.takeIf { it.canVote } ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.RecallVote(keep)) ?: return@launch
            outcome.rejection?.let {
                toast(it.message(), ToastType.Warning)
                return@launch
            }
            toast(recallVotedLine(keep), ToastType.Positive)
        }
    }

    /** The phone button or Tab: opens the home, or closes the phone when it is open (CTL-819). Not over the night's cards. */
    private fun openPhone() {
        val ui = state.value
        if (ui.phone != null) {
            phoneScreen.value = null
        } else if (ui.hud != null && ui.night == null && ui.wake == null && ui.haggle == null && ui.caveIn == null) {
            phoneScreen.value = PhoneScreen.Home
            loadCameraPhoto()
        }
    }

    /** The Decorate view of [furniture] with [held] in hand, rebuilt only when either changed. */
    private fun decorateView(furniture: Furnishings, held: Held?): DecorateUi? {
        decorateCache?.takeIf { it.first == furniture to held }?.let { return it.second }
        val base = houseSteps[furniture.room.map to 0]?.first ?: return null
        return decorateUi(base, furniture, held).also { decorateCache = (furniture to held) to it }
    }

    /** A piece out of the box into the hand, at the free spot nearest the room's middle. */
    private fun takeFromBox(kind: FurnitureKind) {
        val furniture = game.game.value?.player?.furniture ?: return
        if (decorating.value == null || (furniture.box[kind] ?: 0) < 1) return
        val start = furniture.room.startTile(furniture.placed, kind)
        decorating.value = Decorating(Held(kind, from = null, tile = Tile(start.x, start.y), flipped = false))
    }

    /** A framed photo out of the box into the hand, on the first wall spot it may hang (CTL-955). */
    private fun takeFrame(frameId: String) {
        val furniture = game.game.value?.player?.furniture ?: return
        if (decorating.value == null) return
        val frame = furniture.framed.firstOrNull { it.frameId == frameId && it.placement == null } ?: return
        val start = furniture.frameStartTile(frame)
        decorating.value = Decorating(Held(frame.size.kind, null, start, flipped = false, frameId = frameId))
    }

    /** The piece in hand follows the pointer, snapped to the tile under it. */
    private fun hover(pointer: Tile) {
        decorating.update { d ->
            val held = d?.held ?: return@update d
            d.copy(held = held.copy(tile = anchored(held.kind, pointer)))
        }
    }

    /** A tap in the room: with nothing in hand the piece there comes up; with one, it goes down there. */
    private fun decorateTap(tile: Tile) {
        val d = decorating.value ?: return
        val furniture = game.game.value?.player?.furniture ?: return
        if (d.held == null) {
            // A hung frame comes down (CTL-955): moved with HangFrame, or stored.
            furniture.frameAt(tile)?.let { frame ->
                val spot = frame.placement ?: return
                decorating.value = Decorating(
                    Held(frame.size.kind, null, Tile(spot.tileX, spot.tileY), flipped = false, frameId = frame.frameId),
                )
                return
            }
            val index = furniture.pieceAt(tile) ?: return
            val piece = furniture.placed[index]
            decorating.value = Decorating(Held(piece.kind, index, Tile(piece.tileX, piece.tileY), piece.flipped))
        } else {
            hover(tile)
            placePiece()
        }
    }

    /**
     * Place: the piece in hand goes through the engine (PlaceFurniture from the box, MoveFurniture when it stood
     * somewhere); a red spot toasts the engine's reason and keeps it in hand.
     */
    private fun placePiece() {
        val held = decorating.value?.held ?: return
        val player = game.game.value?.player ?: return
        // A photo frame hangs on the back wall only (CTL-955): the engine's wall rule, HangFrame.
        held.frameId?.let { frameId ->
            player.furniture.frameRefusal(frameId, held.kind, held.tile)?.let {
                toast(photoRefusalLine(it) ?: it.message(), ToastType.Warning)
                return
            }
            decorateAct(Action.HangFrame(frameId, held.tile.x, held.tile.y))
            return
        }
        player.placementRefusal(held.placement, moving = held.from)?.let {
            toast(it.message(), ToastType.Warning)
            return
        }
        val action = when (val index = held.from) {
            null -> Action.PlaceFurniture(held.kind, held.tile.x, held.tile.y, held.flipped)
            else -> Action.MoveFurniture(index, held.tile.x, held.tile.y, held.flipped)
        }
        decorateAct(action)
    }

    /** Store: a piece from the box goes back; a placed one through the engine (never the bed or the last chest). */
    private fun storePiece() {
        val held = decorating.value?.held ?: return
        // A hung frame back in the box (CTL-955); one that came out of the box just goes back.
        held.frameId?.let { frameId ->
            val hung = game.game.value?.player?.furniture?.framed?.firstOrNull { it.frameId == frameId }?.placement
            if (hung != null) decorateAct(Action.StoreFrame(frameId)) else decorating.value = Decorating()
            return
        }
        val index = held.from
        if (index == null) {
            decorating.value = Decorating()
            return
        }
        decorateAct(Action.StoreFurniture(index))
    }

    private fun decorateAct(action: Action) {
        viewModelScope.launch {
            val outcome = game.act(action) ?: return@launch
            val rejection = outcome.rejection
            if (rejection != null) {
                toast(rejection.message(), ToastType.Warning)
            } else {
                decorating.update { it?.copy(held = null) }
            }
        }
    }

    /**
     * Done: Decorate mode closes, nothing more is sent (a piece in hand stays where it was, or in the box), and the
     * room is drawn again from the placements. A piece put where the player stood sends them to the bed.
     */
    private fun closeDecorate() {
        decorating.value = null
        val mapId = local.value.map?.id ?: return
        viewModelScope.launch {
            val (map, grid) = load(mapId) ?: return@launch
            val tile = local.value.tile
            if (tile != null && !grid.isWalkable(tile)) {
                arrive(mapId, WAKE_SPAWN)
            } else {
                local.update { it.copy(map = map) }
            }
        }
    }

    // ---- Photo mode (CTL-953, D-1203) ----

    /**
     * Opens photo mode when nothing else holds the world ([fromPhone]: the phone is closed first, it is the one sheet
     * that may be open). The clock stops: nothing is sent to the engine while it is open.
     */
    private fun openPhotoMode(fromPhone: Boolean) {
        val ui = state.value
        val running = game.game.value ?: return
        val blocked = ui.hud == null || ui.map == null || ui.photo != null || ui.decorate != null ||
            ui.holdsWalking || ui.heartScene != null ||
            (!fromPhone && (ui.sheetOpen || ui.phone != null))
        if (blocked || ui.loading) return
        phoneScreen.value = null
        local.update { it.copy(photo = photoModeFor(running.state, running.player)) }
        loadLastPhoto()
    }

    /** Changes the open photo mode with [change]; null closes it. A card in the way blocks the strips' picks. */
    private fun photoUpdate(change: (PhotoModeUi) -> PhotoModeUi?) {
        local.update { ui ->
            val photo = ui.photo ?: return@update ui
            ui.copy(photo = change(photo))
        }
    }

    private fun PhotoModeUi.withSticker(index: Int, change: (PhotoStickerUi) -> PhotoStickerUi): PhotoModeUi =
        if (index !in stickers.indices) {
            this
        } else {
            copy(stickers = stickers.mapIndexed { i, s -> if (i == index) change(s) else s })
        }

    private fun addSticker(kind: PhotoSticker) {
        val photo = local.value.photo ?: return
        if (photo.stickers.size >= photo.stickerMax) {
            toast(stickerLimitLine(photo.stickerMax), ToastType.Warning)
            return
        }
        photoUpdate { it.copy(stickers = it.stickers + PhotoStickerUi(kind), selected = it.stickers.size) }
    }

    /**
     * The shutter: [shot] (map px) is what the camera frames, [png] the picture. The photo's metadata goes to the
     * engine (TakePhoto, no clock), then the PNG to the photo files; a file that can't be written takes the photo back
     * out of the album.
     */
    private fun shutter(shot: PixelRect, png: ByteArray?) {
        val photo = local.value.photo ?: return
        if (photo.card != null || photo.taking) return
        val ui = state.value
        val map = ui.map ?: return
        val running = game.game.value ?: return
        val people = peopleInShot(
            map = map,
            shot = shot,
            playerId = running.player.id,
            playerTile = ui.tile,
            folk = ui.clerks.map { it.villagerId to it.at },
            neighbours = ui.neighbours.mapNotNull { n -> n.at?.let { n.playerId to it } },
            pet = ui.homePet?.tile,
            children = ui.homeChildren.map { it.childId to it.tile },
        ).filter { id -> running.state.isPhotoPerson(running.player, id) }
        val action = Action.TakePhoto(
            map = map.id,
            place = placeOfShot(map, shot),
            people = people,
            frame = photo.frame,
            filter = photo.filter,
            stickers = photo.stickers.size,
        )
        photoUpdate { it.copy(taking = true) }
        viewModelScope.launch {
            val outcome = game.act(action)
            val rejection = outcome?.rejection
            val id = outcome?.photoId
            when {
                outcome == null -> photoUpdate { it.copy(taking = false) }

                rejection != null -> photoUpdate {
                    it.copy(
                        taking = false,
                        card = PhotoCardUi(null, null, photoRefusalLine(rejection) ?: rejection.message()),
                    )
                }

                id != null && png != null && photos.save(slot, id, png) -> {
                    val now = game.game.value
                    val proof = now?.state?.proofLead(now.player, id)?.id
                    photoUpdate {
                        it.copy(taking = false, card = savedCard(id, png, proof), last = PhotoBytes(id, png))
                    }
                }

                else -> {
                    // The file wasn't written: the photo goes back out of the album.
                    if (id != null) game.act(Action.DeletePhoto(id))
                    photoUpdate { it.copy(taking = false) }
                    toast(PHOTO_NOT_SAVED, ToastType.Warning)
                }
            }
        }
    }

    /**
     * **Use as evidence** on the shutter's card (CTL-961): NoteEvidence(PHOTO) on the scandal lead the shot proves, a
     * toast with the count, and the button goes. No clock, so it passes photo mode's filter.
     */
    private fun usePhotoAsEvidence() {
        val card = local.value.photo?.card?.takeIf { it.evidence != null } ?: return
        val photoId = card.photoId ?: return
        val running = game.game.value ?: return
        val lead = running.state.proofLead(running.player, photoId) ?: return
        viewModelScope.launch {
            val outcome = game.act(Action.NoteEvidence(lead.id, Evidence.PHOTO, null, photoId)) ?: return@launch
            outcome.rejection?.let {
                toast(it.reporterReason() ?: it.message(), ToastType.Warning)
                return@launch
            }
            photoUpdate { it.copy(card = it.card?.withEvidence(null)) }
            toast(
                scandalEvidenceToast(Evidence.PHOTO, lead.evidence.size + 1, running.state.tunables.drama),
                ToastType.Positive,
            )
        }
    }

    // ---- The album (CTL-954, D-1203, D-1204) ----

    private fun selectPhotoTab(tab: PhotoTab) {
        if (tab == PhotoTab.ALBUM) {
            openAlbum()
        } else {
            photoUpdate { it.copy(tab = tab, selected = null, album = null) }
        }
    }

    private fun PhotoTab.outOfAlbum(): PhotoTab = if (this == PhotoTab.ALBUM) PhotoTab.POSE else this

    private fun openAlbum() {
        val photo = local.value.photo ?: return
        if (photo.album != null) return
        val mark = settings?.settings?.value?.photoMark ?: true
        photoUpdate { it.copy(tab = PhotoTab.ALBUM, selected = null, album = AlbumUi(mark = mark)) }
        loadAlbumFiles()
    }

    private fun closeAlbum() {
        photoUpdate { it.copy(album = null, tab = it.tab.outOfAlbum()) }
    }

    private fun albumUpdate(change: (AlbumUi) -> AlbumUi) {
        photoUpdate { photo -> photo.album?.let { photo.copy(album = change(it)) } ?: photo }
    }

    /** Reads the PNGs the open album shows (its page of photos and the open one) that aren't in memory yet. */
    private fun loadAlbumFiles() {
        val running = game.game.value ?: return
        val album = local.value.photo?.album ?: return
        val wanted = (
            albumGroups(running.player.album).firstPhotos(album.shown).flatMap { it.photos } +
                listOfNotNull(album.openId)
            ).filterNot { album.files.has(it) }.distinct()
        if (wanted.isEmpty()) return
        viewModelScope.launch {
            wanted.forEach { id ->
                val png = photos.read(slot, id)
                albumUpdate { if (it.files.has(id)) it else it.copy(files = it.files.with(id, png)) }
            }
        }
    }

    /** The newest photo at the shutter's left, read from its file; none while the album is empty. */
    private fun loadLastPhoto() {
        val newest = game.game.value?.player?.album?.lastOrNull()
        if (newest == null) {
            photoUpdate { it.copy(last = null) }
            return
        }
        viewModelScope.launch {
            val png = photos.read(slot, newest.id)
            photoUpdate { it.copy(last = PhotoBytes(newest.id, png)) }
        }
    }

    /** An engine action on the open photo that takes no clock ([done] toasts); a refusal toasts the engine's words. */
    private fun albumAct(done: String, make: (String) -> Action) {
        val id = local.value.photo?.album?.openId ?: return
        viewModelScope.launch {
            val outcome = game.act(make(id)) ?: return@launch
            val rejection = outcome.rejection
            if (rejection != null) {
                toast(photoRefusalLine(rejection) ?: rejection.message(), ToastType.Warning)
            } else {
                toast(done, ToastType.Positive)
                albumUpdate { it.copy(framing = false) }
            }
        }
    }

    /** The delete question's answer: Delete takes the photo out of the album (the engine may refuse) and its file. */
    private fun answerDelete(delete: Boolean) {
        val id = local.value.photo?.album?.deleting ?: return
        albumUpdate { it.copy(deleting = null) }
        if (!delete) return
        viewModelScope.launch {
            val outcome = game.act(Action.DeletePhoto(id)) ?: return@launch
            val rejection = outcome.rejection
            if (rejection != null) {
                toast(photoRefusalLine(rejection) ?: rejection.message(), ToastType.Warning)
                return@launch
            }
            photos.delete(slot, id)
            albumUpdate { album ->
                album.copy(files = album.files.without(id), openId = album.openId.takeIf { it != id }, framing = false)
            }
            photoUpdate { photo ->
                photo.copy(card = photo.card?.takeIf { it.photoId != id })
            }
            loadLastPhoto()
            loadAlbumFiles()
        }
    }

    /** Save or Share: the open photo's file and the Mark go to the route as a request; a missing file toasts. */
    private fun fileAlbumPhoto(kind: PhotoFileKind) {
        val album = local.value.photo?.album ?: return
        val id = album.openId ?: return
        if (album.request != null) return
        val png = album.files[id]
        if (png == null) {
            toast(PHOTO_MISSING, ToastType.Warning)
            return
        }
        fileSerial += 1
        albumUpdate { it.copy(request = PhotoFileRequest(kind, id, png, it.mark, fileSerial)) }
    }

    private var fileSerial = 0

    private fun photoFileDone(done: WorldAction.PhotoFileDone) {
        albumUpdate { if (it.request?.serial == done.serial) it.copy(request = null) else it }
        photoSaveLine(done.result, done.desktop)?.let {
            toast(it, if (done.result == PhotoSaveResult.SAVED) ToastType.Positive else ToastType.Warning)
        }
    }

    /** The Camera tile's picture: the newest photo's file, read when the phone opens. */
    private fun loadCameraPhoto() {
        val newest = game.game.value?.player?.album?.lastOrNull()
        if (newest == null) {
            local.update { it.copy(cameraPhoto = null) }
            return
        }
        if (local.value.cameraPhoto?.id == newest.id && local.value.cameraPhoto?.png != null) return
        viewModelScope.launch {
            val png = photos.read(slot, newest.id)
            local.update { it.copy(cameraPhoto = PhotoBytes(newest.id, png)) }
        }
    }

    /**
     * Reads the PNGs of [ids] (the viewer's own photos: offline, only this slot's player takes photos) that aren't in
     * [WorldUiState.photoFiles] yet (CTL-955). A missing file is kept as null, so it is read once.
     */
    private fun loadPhotoFiles(ids: Collection<String>) {
        val wanted = ids.filterNot { local.value.photoFiles.has(it) }.distinct()
        if (wanted.isEmpty()) return
        viewModelScope.launch {
            wanted.forEach { id ->
                val png = photos.read(slot, id)
                local.update { if (it.photoFiles.has(id)) it else it.copy(photoFiles = it.photoFiles.with(id, png)) }
            }
        }
    }

    /** Reads the thumbnails of today's festival photos for the contest sheet's Photo contest tab (CTL-955). */
    private fun loadContestPhotos() {
        val running = game.game.value ?: return
        loadPhotoFiles(running.state.photoContestPhotoIds(running.player.id))
    }

    /** **Enter** on the Photo contest tab: the engine's refusal toasts its words, an entry says it is in (CTL-955). */
    private fun enterContestPhoto(photoId: String) {
        viewModelScope.launch {
            val outcome = game.act(Action.EnterPhoto(photoId)) ?: return@launch
            val rejection = outcome.rejection
            if (rejection != null) {
                toast(contestRefusalLine(rejection), ToastType.Warning)
            } else {
                toast(PHOTO_ENTERED, ToastType.Positive)
            }
        }
    }

    /** **Look** at the Village Hall's winning photo (CTL-955): only while one hangs and the records shelf is in reach. */
    private fun openHallPhoto() {
        if (!state.value.hallPhotoButton) return
        val running = game.game.value ?: return
        val card = running.state.hallPhotoCard(running.player) ?: return
        local.update { it.copy(hallPhotoOpen = true) }
        card.photoId?.let { loadPhotoFiles(listOf(it)) }
    }

    private fun toast(message: String, type: ToastType = ToastType.Info) {
        local.update { it.copy(toast = ToastMessage(message, type)) }
    }

    companion object {
        /** How long the first-find card stays (CTL-946, D-1201). */
        const val FIRST_FIND_MS = 3_000L

        /** The new-entry toast waits this long so it doesn't replace the action's own toast (CTL-946). */
        const val FIND_TOAST_DELAY_MS = 1_200L

        /** The hearing's second toast waits this long after its first (CTL-961). */
        const val HEARING_TOAST_GAP_MS = 2_500L
        const val VILLAGE = "village-v1"
        const val VILLAGE_START = "player-start"
        const val WAKE_SPAWN = "wake"

        /** When the "bed by 02:00" toast shows. */
        val BED_WARNING: Clock = Clock.at(1, 30)

        /** When the typhoon eve's vehicle toast shows (CTL-1007). */
        val STORM_EVENING_TOAST: Clock = Clock.at(18, 0)

        /** Your house: the upgraded one once bought (D-804's ladder: house-1, house-2, house-3). */
        fun homeMap(player: Player): String = homeMapOf(player.houseLevel)
    }
}

/** The hotbar before the game loads: the two tools, three empty slots ([hotbarOf] fills in their condition). */
private val EMPTY_HOTBAR = listOf(
    HotbarSlot("Hoe", "Hoe", Tool.HOE),
    HotbarSlot("Watering can", "Can", Tool.WATERING_CAN),
) + List(3) { HotbarSlot("Empty slot", "") }

/**
 * A visit to a villager (CTL-603, CTL-863): [villagerId], at a [counter] or standing on the map. The talk box while
 * [talking] (with the [gift] picker over it, and the [reaction] to a gift just given), then the counter's sheet with
 * the wholesale [marketTab], [selected] good and [quantity] (null: the sheet's default) and the Hardware Store's
 * [storeTab].
 */
private data class ShopVisit(
    val villagerId: String,
    val counter: Counter?,
    val talking: Boolean = true,
    val gift: GiftVisit? = null,
    val reaction: ReactionUi? = null,
    val done: RequestDoneUi? = null,
    val spent: SpentTimeUi? = null,
    /** CTL-900: the candidate's answer to an ask (their yes or kind no), shown as the box's line. */
    val askLine: String? = null,
    /** CTL-900: the ask-out card is up over the picker. */
    val asking: Boolean = false,
    /** CTL-904: the propose card is up over the picker. */
    val proposing: Boolean = false,
    /** CTL-900: the date sheet is open on this place. */
    val date: DateVisit? = null,
    /** CTL-904: the wedding sheet is open with these choices. */
    val wedding: WeddingVisit? = null,
    /** CTL-906: the chore sheet is open with these choices. */
    val chore: ChoreVisit? = null,
    /** CTL-919: the teach sheet is open over a child's talk box. */
    val teach: Boolean = false,
    /** CTL-943: Nora's pitch is open in her talk box. */
    val pitch: Boolean = false,
    /** CTL-974: Pilar greets the new generation in this visit's box. */
    val newGeneration: Boolean = false,
    /** CTL-943: the story builder is open over Nora's talk box with these choices. */
    val story: StoryVisit? = null,
    val marketTab: MarketTab = MarketTab.Buy,
    val selected: String? = null,
    val quantity: Long? = null,
    val storeTab: StoreTab = StoreTab.Tools,
    /** CTL-1006: the question before the lease ends is up over the Vehicles tab. */
    val endingLease: Boolean = false,
    /** CTL-1016: the lease-out row's boundary (null: Raf's, inside the range). */
    val leaseBoundary: Long? = null,
    val coopTab: CoopTab = CoopTab.Animals,
    /** CTL-908: the pet treat stepper on the cooperative's Bait tab (null: 1). */
    val treatQuantity: Long? = null,
    /** CTL-925: each pantry good's stepper on the cooperative's Bait · Treats · Pantry tab (missing: 1). */
    val pantryQuantities: Map<String, Long> = emptyMap(),
    val bankTab: BankTab = BankTab.Save,
)

/** The open chore sheet's choices (CTL-906): null means the sheet's default. */
private data class ChoreVisit(val chore: Chore? = null, val everyDay: Boolean? = null)

/** The open date sheet's chosen [place] (CTL-900). */
private data class DateVisit(val place: DatePlace = DatePlace.RIVERSIDE_SUNSET)

/** True while the visit's villager is the player's partner in [running] (CTL-900). */
private fun ShopVisit.dating(running: RunningGame?): Boolean = running?.player?.partner?.villagerId == villagerId

/** The gift picker's [tab] and [selected] (item id, quality; null: the first giftable). */
private data class GiftVisit(val tab: GiftTab = GiftTab.Goods, val selected: Pair<String, Quality>? = null)

/** At your stall (CTL-604): the sheet's [selected] good and [quantity] (null: its defaults) at [tier]. */
private data class StallVisit(val selected: String? = null, val quantity: Long? = null, val tier: Tier = Tier.FAIR)

/**
 * The bag open on its [tab] (Food, CTL-606; Skills, CTL-811), with the [selected] food (null: the first) and the
 * [skill] whose detail is open.
 */
private data class BagVisit(
    val selected: String? = null,
    val quality: Quality = Quality.NORMAL,
    val tab: BagTab = BagTab.Food,
    val skill: Skill? = null,
)

/** A refusal from the engine as the player reads it. */
internal fun Rejection.message(): String = when (this) {
    is Rejection.NotEnoughStamina -> "Too tired: that needs $needed stamina, you have $available."

    is Rejection.TooLate -> "It's too late for that. Go to bed."

    is Rejection.NotEnoughCash -> "That costs ${pesos(needed)}; you have ${pesos(available)}."

    is Rejection.SkillTooLow -> "That needs ${skill.label()} $needed."

    is Rejection.AlreadyWatered -> "Already watered today."

    is Rejection.NotReady -> "Not ripe yet."

    is Rejection.MarketClosed -> "The market is closed."

    is Rejection.HardwareStoreClosed -> "The Hardware Store is closed."

    is Rejection.NotEnoughStock -> "The market has only $available ${itemName(itemId).lowercase()} left."

    is Rejection.NotEnoughGoods -> "You have only $available ${itemName(itemId).lowercase()}."

    is Rejection.SalesBlocked -> "${itemName(itemId)} can't be sold while the disease lasts."

    is Rejection.AlreadyOwned -> "You already have that."

    is Rejection.AlreadyOwnsVehicle -> "You already have a ${vehicleName(kind).lowercase()}."

    is Rejection.VehicleOrdered -> "Your ${vehicleName(kind).lowercase()} comes from the City tomorrow morning."

    is Rejection.NotSold -> "Teddy doesn't sell a ${vehicleName(kind).lowercase()} yet."

    is Rejection.NoVehicle -> "You have no vehicle of that kind."

    is Rejection.NotWorn -> "It is like new."

    is Rejection.NeedsLicense -> if (kind == VehicleKind.JEEPNEY) {
        "A jeepney needs the professional license."
    } else {
        "A ${vehicleName(kind).lowercase()} needs a driver's license."
    }

    // CTL-1015: the Town vehicles, the professional test and the route franchise.
    Rejection.NotTown -> "Only once the village is a Town."

    // CTL-1025: the council's franchise cap.
    is Rejection.FranchisesCapped -> "The council capped franchises at $cap. None is left."

    Rejection.NoGrowingPains -> "Only in a City with growing pains on."

    is Rejection.CapUnchanged -> if (on) "Franchises are capped already." else "Franchises aren't capped."

    is Rejection.Leasing -> "You lease a ${vehicleName(kind).lowercase()} already."

    is Rejection.LeasedVehicle -> "Raf keeps the leased tricycle up."

    is Rejection.NotLeasing -> "You lease nothing."

    is Rejection.Broken -> "The ${vehicleName(kind).lowercase()} has broken down. Repair it first."

    is Rejection.NotBroken -> "The ${vehicleName(kind).lowercase()} runs fine: no mechanic needed."

    is Rejection.MechanicClosed -> "No mechanic answers now: call from $opens to $closes."

    is Rejection.NeedsHouseUpgrade1 -> "Upgrade 1 comes first."

    is Rejection.NothingToRepair -> "That tool is like new."

    is Rejection.NoStall -> "You need a stall first."

    is Rejection.NothingOnStall -> "Put something on the stall first."

    is Rejection.HagglePending -> "A shopper is still waiting for your answer."

    is Rejection.DisplayFull -> "The stall shows $limit ${itemName(itemId).lowercase()} at most today."

    is Rejection.StallSuspended -> "Unpaid rent: pay ${pesos(debt)} to open the stall again."

    is Rejection.NotTraded -> "Nobody in the village buys ${itemName(itemId).lowercase()}."

    is Rejection.StaminaFull -> "Stamina is full."

    is Rejection.EateryClosed -> "The eatery is closed."

    is Rejection.NoFestivalToday -> "No food carts today."

    is Rejection.CartClosed -> "The food carts sell from $opens to $closes."

    is Rejection.StallClosed -> "The festival stalls open from $opens to $closes."

    is Rejection.JewelerClosed -> "The jeweler sells from $opens to $closes."

    is Rejection.NoSuchSlot -> "There is no festival stall there."

    is Rejection.SlotTaken -> "Someone rented this stall today."

    Rejection.AlreadyRented -> "You rented a festival stall today already."

    Rejection.NoFestivalStall -> "Rent a festival stall first."

    is Rejection.NotSellable -> "${itemName(itemId)} doesn't sell at a festival stall."

    is Rejection.NotFood -> "You can't eat that."

    is Rejection.NotOnMenu -> "Mel doesn't cook that."

    is Rejection.NoRod -> "You need a fishing rod."

    is Rejection.NoFishingLicense -> "You need a fishing license."

    is Rejection.NoBangka -> "The river is fished from a small bangka."

    is Rejection.SpotClosed -> "${spot.label()} is closed now."

    is Rejection.NotAtSea -> "That's out at sea: take a deep-sea trip first."

    is Rejection.AlreadyAtSea -> "You're already out at sea."

    is Rejection.InvalidTiming -> "That cast's timing didn't count."

    is Rejection.TrapLimit -> "You have the most traps you can use ($max)."

    is Rejection.NoTrapToSet -> if (owned == 0) "You have no crab traps." else "All $owned traps are set today."

    is Rejection.NothingInTraps -> "Nothing in the traps."

    is Rejection.CooperativeClosed -> "The cooperative is closed."

    is Rejection.NotEnoughSavings -> "You have ${pesos(available)} in savings; ${pesos(needed)} is more."

    is Rejection.LoanOutstanding -> "You have a loan already: ${pesos(loan.principal)}, " +
        "${loan.paymentsLeft} payments left. One loan at a time."

    is Rejection.OverLoanLimit -> "A loan of ${pesos(amount)} is over your limit of ${pesos(limit)}."

    is Rejection.InvalidAmount -> "Pick an amount first."

    is Rejection.QuarryClosed -> "The quarry road isn't built yet."

    is Rejection.NoQuarryPass -> "You need a quarry pass: the Village Hall sells it."

    is Rejection.AlreadyHasQuarryPass -> "You already have the quarry pass."

    is Rejection.HallClosed, is Rejection.TooNew, is Rejection.FilingClosed, Rejection.AlreadyFiled,
    Rejection.NotFiled, is Rejection.NotAProject, is Rejection.NotVotingDay, is Rejection.PollsClosed,
    Rejection.AlreadyVoted, is Rejection.NotACandidate, is Rejection.TooManyVotes,
    -> officeWhy()

    Rejection.NoProject -> "No town project is running. The Village Chief picks the next one tonight."

    Rejection.ProjectFullyFunded -> "The project is fully funded: the builders are on it."

    is Rejection.NotDonatable -> "Only stone and gravel go to a town project."

    is Rejection.AlreadyHasBackpack -> "You already have the backpack."

    is Rejection.AlreadyAtQuarry -> "You're at the quarry already."

    is Rejection.NotAtQuarry -> "That's done at the quarry."

    is Rejection.NoNodesLeft -> "All $max rocks are mined today. New ones show up tomorrow."

    is Rejection.Injured -> "You're hurt: no mining until you've rested."

    is Rejection.StorageEmpty -> "Nothing in quarry storage."

    is Rejection.CarryFull -> "You can't carry any more: sell or store what you have first."

    is Rejection.CaveClosed -> "The cave is closed on typhoon days."

    is Rejection.InCave -> "You're in the cave already."

    is Rejection.NotInCave -> "That's done in the cave."

    is Rejection.NoElevator -> "The elevator doesn't stop at floor $floor yet."

    is Rejection.NoLadder -> "No ladder yet: break the rocks to find it."

    is Rejection.DeepestFloor -> "This is the deepest floor."

    is Rejection.NoRocksLeft -> "No rocks left on this floor."

    is Rejection.NoCaveInWarning -> "There is no warning to answer."

    is Rejection.NotInjured -> "You're not hurt."

    is Rejection.JunkshopClosed -> "The junkshop is closed."

    is Rejection.BlacksmithClosed -> "Ramon's forge is closed."

    is Rejection.FundCantPay -> "The Village Fund has only ${pesos(available)}; that sale needs ${pesos(needed)}."

    is Rejection.NoLivestockPermit -> "You need the livestock permit first."

    is Rejection.NoRoom -> "The ${if (kind == AnimalKind.CHICKEN) "coop" else "pen"} is full: $capacity of $capacity."

    is Rejection.NothingToFeed -> "No animals to feed."

    is Rejection.AlreadyFed -> "Everyone is fed today."

    is Rejection.NotEnoughFeed -> "Not enough feed: needs ${kgOf(neededGrams)} kg, have ${kgOf(availableGrams)} kg."

    is Rejection.AlreadyHasPermit -> "You already have the livestock permit."

    Rejection.AlreadyInsured, is Rejection.TooLateToInsure, Rejection.NothingToInsure, Rejection.NoStormRisk ->
        insuranceRefusalLine(this)

    is Rejection.StillGrowing -> "Not grown yet: ready in ${fedDaysText(fedDaysNeeded)}."

    is Rejection.NotGrown -> "Not grown yet."

    is Rejection.NoSuchAnimal -> "That animal isn't yours."

    is Rejection.ShiftLimitReached -> "You've worked both shifts today ($limit a day)."

    is Rejection.NotForSale -> "${kind.label}s aren't sold here."

    is Rejection.NotInBox -> "No ${kind.label.lowercase()} in your furniture box."

    is Rejection.NoSuchPiece -> "That piece isn't in your house."

    Rejection.NotOnFloor -> "Not on the wall."

    Rejection.SpotTaken -> "That spot is taken."

    Rejection.KeepDoorPath -> "Keep a path to the door."

    Rejection.KeepBedPath -> "Keep a path to your bed."

    is Rejection.KeepUsePath -> "Keep a path to your ${kind.label.lowercase()}."

    Rejection.NeedYourBed -> "You need your bed."

    Rejection.NeedYourChest -> "Your things live here."

    Rejection.NoChest -> "Place a chest first."

    is Rejection.StorageFull -> "The chests are full: all $slots slots are in use."

    is Rejection.NotInStorage -> "${itemName(itemId)} isn't in your chests."

    is Rejection.CantStore -> "Tools stay in your bag."

    Rejection.StorageInUse -> "Take some things out first: the other chests can't hold them."

    is Rejection.NotHere -> if (villagerId == TERMINAL_PLACE) {
        "Join the line at the jeep stop."
    } else {
        "${villagerName(villagerId)} isn't here."
    }

    is Rejection.AlreadyGifted -> "${villagerName(villagerId)} already had a gift today."

    is Rejection.CantGive -> "Tools can't be gifts."

    is Rejection.NoSuchDailyGoal -> "No such goal today."

    is Rejection.DailyGoalNotDone -> "Not done yet: $done of $target."

    is Rejection.DailyGoalClaimed -> "Already claimed."

    is Rejection.NotInBag -> "${itemName(itemId)} isn't in your bag."

    is Rejection.NotAStartTime -> "No ${job.name.lowercase().replace('_', ' ')} shift starts at $at."

    is Rejection.RequestGone -> "That request is gone: done, taken or past its day."

    // CTL-1021: a player mechanic.
    is Rejection.MechanicAsked -> "Already asked"

    Rejection.NoMechanic -> "No player mechanic"

    is Rejection.OwnRequest -> "Your own request"

    is Rejection.AlreadyTaken -> "Someone took that request already."

    is Rejection.TooManyRequests -> "You have $max requests: finish or drop one first."

    is Rejection.NotYourRequest -> "Take that request first."

    is Rejection.NeedItems -> "That needs ${requestAmount(itemId, needed)}; you have $held."

    Rejection.NoContestToday -> "No contest today."

    is Rejection.ContestClosed -> "Entries are open ${opens.short()} to ${closes.short()}."

    Rejection.ContestCancelled -> CONTEST_CANCELLED_TOAST

    Rejection.AlreadyEntered -> "You've entered already."

    is Rejection.NotAnEntry -> "That isn't an entry for this contest."

    is Rejection.TooTired -> "Too tired: that needs $needed stamina, you have $available."

    Rejection.NoKitchen -> "You need a kitchen counter in your house."

    Rejection.KitchenScorched -> SCORCHED_LINE

    Rejection.NotScorched -> "Your kitchen isn't scorched."

    is Rejection.UnknownRecipe -> "Nobody knows that recipe."

    is Rejection.RecipeLocked -> "That recipe needs Cooking $level."

    is Rejection.MissingIngredients -> "Not enough ingredients for that."

    is Rejection.DatingSomeoneElse -> "${villagerName(villagerId)} is seeing someone."

    is Rejection.NotDating -> "You aren't dating ${villagerName(villagerId)}."

    is Rejection.NotFree -> "${villagerName(villagerId)} is at work until $until."

    is Rejection.TooEarlyForDate -> "Dates start at $starts."

    is Rejection.TooLateForDate -> "It's too late for a date: they start before $ends."

    Rejection.DateToday -> "You've had a date today."

    is Rejection.InvalidReplies -> "Answer all $beats questions first."

    // CTL-968: the public posts.
    is Rejection.ReputationTooLow -> "A post needs reputation $needed; you have $have."

    is Rejection.HasPost -> "You're in the ${post.title} already. One post at a time."

    Rejection.NoPost -> "You hold no post."

    is Rejection.NotYourPost -> "That shift is for the ${post.title}."

    // CTL-1031: a building closed for want of upkeep.
    is Rejection.BuildingClosed -> "${buildingClosedShort(project)}: its jobs pause until the Fund pays its upkeep."

    Rejection.AlreadyLicensed -> "You already have your driver's license."

    Rejection.AlreadyFranchised -> "You already hold the tricycle franchise."

    Rejection.NeedsFranchise -> "You need a tricycle franchise: the Village Hall sells it."

    Rejection.NotOnTricycle -> "Ride your tricycle to join the line."

    Rejection.AlreadyInLine -> "You're already in the terminal line."

    Rejection.NotInLine -> "You're not in the terminal line."

    Rejection.RideGone -> "That rider has gone."

    Rejection.NotFirst -> "Someone ahead of you in line gets this rider."

    // CTL-1011: the jeepney route (its screen comes with CTL-1015).
    Rejection.AlreadyRouteFranchised -> "You already hold the jeepney route franchise."

    Rejection.NeedsRouteFranchise -> "You need the route franchise: the Village Hall sells it."

    Rejection.NotOnJeepney -> "Ride your jeepney to drive the route."

    is Rejection.NoTripNow -> next?.let { "The next jeepney trip leaves at $it." }
        ?: "The day's last jeepney trip has left."

    is Rejection.TripDone -> "Another jeepney took that trip."

    Rejection.StormDay -> "No jeepney trips on a typhoon day."

    // CTL-1012: hired drivers (their screen comes later).
    Rejection.DriverHired -> "You have a driver already: one at a time."

    Rejection.NoDriver -> "You have no driver to let go."

    is Rejection.NoDriverFor -> "Drivers are hired for the tricycle and the jeepney."

    is Rejection.WithDriver -> "Your driver has it out today."

    // CTL-1013: leasing a tricycle to another player (on screen since CTL-1016).
    is Rejection.LeasedOut -> "Your ${vehicleName(kind).lowercase()} is leased out."

    Rejection.OfferGone -> "That tricycle isn't for lease any more."

    is Rejection.FleetFull -> "You own $max tricycles already."

    Rejection.LeaseOffered -> "You have a tricycle up for lease already."

    Rejection.NoLeaseOffer -> "You have no tricycle up for lease."

    is Rejection.BoundaryOutOfRange -> "Ask ${pesos(min)} to ${pesos(max)} a day."

    // CTL-1016: hauling.
    is Rejection.NotAHaul -> "That request isn't a delivery."

    is Rejection.HaulLoaded -> "That load is on your vehicle already: deliver it."

    is Rejection.HaulNotLoaded -> "Load it first, where it waits."

    Rejection.NotRiding -> RIDE_TO_HAUL

    is Rejection.CargoTooSmall -> haulNeedsCargo(needed) + ": yours holds $have kg."

    Rejection.TestedToday -> "One try a day: test again tomorrow."

    is Rejection.InvalidAnswers -> "Answer all $questions questions first."

    // CTL-1019: the Trades course, the workbench and selling furniture.
    Rejection.NotCertified -> NOT_CERTIFIED_LINE

    Rejection.NoWorkbench -> NO_WORKBENCH_LINE

    Rejection.NotEnrolled -> NOT_ENROLLED_LINE

    Rejection.AlreadyEnrolled -> ALREADY_ENROLLED_LINE

    Rejection.AlreadyCertified -> ALREADY_CERTIFIED_LINE

    Rejection.ClassToday -> CLASS_TODAY_LINE

    is Rejection.NoClassNow -> noClassLine(next.hour, tomorrow)

    is Rejection.CantSell -> cantSellLine(kind.label)

    else -> "You can't do that now."
}

private fun villagerName(villagerId: String): String = Roster.byId(villagerId)?.name ?: "They"

/** The bank window's refusals: a short deposit says what the wallet holds, as the sheet's amount reads. */
private fun bankRefusal(rejection: Rejection): String = when (rejection) {
    is Rejection.NotEnoughCash ->
        "You have ${pesos(rejection.available)} in cash; a deposit of ${pesos(rejection.needed)} is more."

    is Rejection.NotEnoughSavings ->
        "You have ${pesos(rejection.available)} in savings; a withdrawal of ${pesos(rejection.needed)} is more."

    else -> rejection.message()
}

/** "1 fed day", "16 fed days". */
private fun fedDaysText(n: Int): String = if (n == 1) "1 fed day" else "$n fed days"

private fun hudOf(running: RunningGame): HudUi {
    val player = running.player
    val clock = player.clock
    return HudUi(
        time = clock.toString(),
        afterMidnight = clock.isAfterMidnight,
        date = running.state.date.dayWeekLabel,
        weather = when {
            running.state.stormToday != null -> WeatherIcon.Storm
            running.state.weather == Weather.RAIN -> WeatherIcon.Rain
            clock >= SLEEP_AT_DOOR_FROM -> WeatherIcon.ClearNight
            else -> WeatherIcon.Clear
        },
        cash = pesos(player.cash),
        stamina = player.stamina,
        maxStamina = player.maxStamina(running.state.tunables),
        wet = running.state.weather == Weather.RAIN || running.state.stormToday != null,
        refreshedUntil = player.boost?.takeIf { player.refreshed() }?.until?.short(),
        sickUntil = player.sick?.let(::sickUntilLabel),
        scorched = player.scorched != null,
        riding = player.isRiding,
        ridingChip = player.riding?.let {
            ridingChip(it, rainSlowsRide(player, running.state.tunables, running.state.wetToday))
        },
        lineChip = running.state.lineChipOf(player),
        cargoChip = running.state.cargoChipOf(player),
        speedFactor = ridingSpeedFactor(player, running.state.tunables, running.state.wetToday),
    )
}

/** The actions that go through while a cave-in warning is pending (D-1103), and the screen's own housekeeping. */
private fun WorldAction.answersCaveIn(): Boolean = this is WorldAction.StepBack || this is WorldAction.ShoreUp ||
    this is WorldAction.KeepSwinging || this is WorldAction.FeedbackShown || this is WorldAction.ToastShown ||
    this is WorldAction.Quit

/** What still goes through while the connection is down (CTL-989): the pause menu's, the give-up sheet's, Quit. */
private fun WorldAction.whileDisconnected(): Boolean = whilePaused() || this is WorldAction.LeaveToTitle ||
    this is WorldAction.TryAgain || this is WorldAction.Quit

/**
 * What goes through while While you were away shows (CTL-990): Continue and the screen's bookkeeping (the arrival's
 * tile too; walking itself is frozen by [holdsWalking]).
 */
private fun WorldAction.whileAwayCard(): Boolean = this is WorldAction.CloseAwayCard || this is WorldAction.Moved ||
    this is WorldAction.ToastShown || this is WorldAction.FeedbackShown || this is WorldAction.Quit ||
    this is WorldAction.LeaveToTitle || this is WorldAction.TryAgain

/** What goes through while Sleeping… shows and the phone is shut (CTL-989): opening it, Back, the bookkeeping. */
private fun WorldAction.whileSleeping(): Boolean = whilePaused() || this is WorldAction.OpenPhone ||
    this is WorldAction.Quit

/** What goes through while a heart scene plays (CTL-896): its own actions, Back and the screen's bookkeeping. */
private fun WorldAction.inHeartScene(): Boolean = this is WorldAction.FinishHeartScene ||
    this is WorldAction.LeaveHeartScene || this is WorldAction.ConfirmLeaveScene || this is WorldAction.Back ||
    this is WorldAction.ToastShown || this is WorldAction.FeedbackShown || this is WorldAction.Quit

/** What goes through while photo mode is open (CTL-953): its own actions, Back and the screen's bookkeeping. */
private fun WorldAction.inPhotoMode(): Boolean = this is WorldAction.ClosePhotoMode ||
    this is WorldAction.SelectPhotoTab || this is WorldAction.CyclePhotoTab || this is WorldAction.PickPose ||
    this is WorldAction.PickFilter || this is WorldAction.PickFrame || this is WorldAction.AddSticker ||
    this is WorldAction.MoveSticker || this is WorldAction.ResizeSticker || this is WorldAction.SelectSticker ||
    this is WorldAction.RemoveSticker || this is WorldAction.HidePhotoControls ||
    this is WorldAction.ShowPhotoControls || this is WorldAction.Shutter || this is WorldAction.TakeAnother ||
    this is WorldAction.PhotoCardAlbum || this is WorldAction.UsePhotoAsEvidence || this.inAlbum() ||
    this is WorldAction.Back ||
    this is WorldAction.ToastShown || this is WorldAction.FeedbackShown || this is WorldAction.Quit

/**
 * The album's own actions (CTL-954): none of the engine's actions they send takes clock time, so they may run while
 * photo mode holds the world.
 */
private fun WorldAction.inAlbum(): Boolean = this is WorldAction.OpenAlbum || this is WorldAction.CloseAlbum ||
    this is WorldAction.ShowOlderPhotos || this is WorldAction.OpenAlbumPhoto ||
    this is WorldAction.CloseAlbumPhoto || this is WorldAction.SetPhotoMark || this is WorldAction.ShowFrameChoices ||
    this is WorldAction.FrameAlbumPhoto || this is WorldAction.SendAlbumPhotoToDaily ||
    this is WorldAction.EnterAlbumPhoto || this is WorldAction.AskDeletePhoto ||
    this is WorldAction.AnswerDeletePhoto || this is WorldAction.FileAlbumPhoto || this is WorldAction.PhotoFileDone

/** What still goes through while the pause menu is open: the menu's own actions and the screen's bookkeeping. */
private fun WorldAction.whilePaused(): Boolean = this is WorldAction.Back ||
    this is WorldAction.Resume ||
    this is WorldAction.OpenControls ||
    this is WorldAction.OpenSettings ||
    this is WorldAction.SettingsOpened ||
    this is WorldAction.SaveAndQuit ||
    this is WorldAction.QuitToDesktop ||
    this is WorldAction.OpenLeaveGame ||
    this is WorldAction.ToggleHelper ||
    this is WorldAction.ConfirmLeave ||
    this is WorldAction.OpenPlayers ||
    this is WorldAction.OpenPlayerCard ||
    this is WorldAction.ClosePlayerCard ||
    this is WorldAction.SetCardOrderAmount ||
    this is WorldAction.FillCardOrder ||
    this is WorldAction.WaveAtPlayer ||
    this is WorldAction.ToggleMutePlayer ||
    this is WorldAction.AskHostMove ||
    this is WorldAction.AnswerHostMove ||
    this is WorldAction.OpenHostScreen ||
    this is WorldAction.HostScreenOpened ||
    this is WorldAction.ToastShown ||
    this is WorldAction.FeedbackShown

/** Which screen of the phone is open (CTL-819); none while it is closed. The Map keeps its selected place (CTL-820). */
private sealed interface PhoneScreen {
    data object Home : PhoneScreen

    data object Paper : PhoneScreen

    /** The Map app: the village's [selected] place, or (CTL-1000) the Region [tab] with [region] selected. */
    data class Map(val selected: String?, val tab: MapTab = MapTab.Village, val region: RegionPlace? = null) :
        PhoneScreen

    /** The Calendar on [page] seasons from this one, [selected] the absolute day detailed (CTL-822). */
    data class Calendar(val page: Int, val selected: Int?) : PhoneScreen

    /** The Market board on [tab], [selected] the good whose large chart shows (CTL-825). */
    data class Market(val tab: PhoneMarketTab, val selected: String?) : PhoneScreen

    /** The Bank app (CTL-827). */
    data object Bank : PhoneScreen

    /** The Village Guide, with the play day [open] over its list (CTL-857). */
    data class Guide(val open: Int?) : PhoneScreen

    /** The Messages app (CTL-858), [open] a sender's thread or the list. */
    data class Messages(val open: NoticeFrom?) : PhoneScreen

    /** The People app (CTL-864) on [tab], [open] a met villager's profile or the list. */
    data class People(val tab: PeopleTab, val open: String?) : PhoneScreen

    /** The reporter's Notebook (CTL-943) on [tab]. */
    data class Notebook(val tab: NotebookTab) : PhoneScreen

    /** The Collection app (CTL-946) at [view]. */
    data class Collection(val view: BookView) : PhoneScreen

    /** The Fund board opened from the Bank app (CTL-935), at [view]. */
    data class FundBoard(val view: FundBoardView) : PhoneScreen
}

/** The small view-model flows combined into one, so the state's `combine` stays within its typed arities. */
private data class Side(
    val stall: StallVisit?,
    val bag: BagVisit?,
    val menu: Paused?,
    val phone: PhoneScreen?,
    val paperRead: Reads,
)

/** The paper's read day, Decorate mode, the neighbour talked to and this device's settings (CTL-992). */
private data class Reads(
    val paperRead: Int?,
    val decorating: Decorating?,
    val talkingTo: String?,
    val device: DeviceSettings,
)

/** Decorate mode open (CTL-856), with the piece in hand when there is one. */
private data class Decorating(val held: Held? = null)

/** The board's refusals: an order gone or filled, and the rest as everywhere else. */
private fun boardRefusal(rejection: Rejection): String = when (rejection) {
    is Rejection.NoSuchOrder -> "That order is gone: filled or taken down."

    is Rejection.OwnOrder -> "That's your own order."

    is Rejection.NotYourOrder -> "That isn't your order."

    is Rejection.NotEnoughStock -> "The order has only ${rejection.available} left."

    is Rejection.NotEnoughFresh -> "Only ${rejection.keeping} of it keeps past tonight."

    is Rejection.PriceOutOfRange ->
        "The board takes ${pesos(rejection.min)} to ${pesos(rejection.max)} a unit; ${pesos(rejection.price)} is out."

    is Rejection.InvalidDays -> "An order stays up 1 to ${rejection.max} days."

    is Rejection.NoSuchContract -> "That contract is gone: signed or taken down."

    is Rejection.TooManyContracts -> "${rejection.max} contracts a side is the most."

    is Rejection.ContractStarted -> "Deliveries have started: it can't be cancelled now."

    is Rejection.InvalidContractPart ->
        "A part is ${rejection.min} to ${rejection.max} a night, or all of it."

    else -> rejection.message()
}
