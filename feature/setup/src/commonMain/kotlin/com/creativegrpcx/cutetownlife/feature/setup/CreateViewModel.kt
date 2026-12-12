package com.creativegrpcx.cutetownlife.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.common.Names
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CreatorFamily
import com.creativegrpcx.cutetownlife.core.render.LookOption
import com.creativegrpcx.cutetownlife.core.render.creatorChoices
import com.creativegrpcx.cutetownlife.core.render.creatorRows
import com.creativegrpcx.cutetownlife.core.render.stepCreatorColour
import com.creativegrpcx.cutetownlife.core.render.stepCreatorStyle
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Reads a file from the app's resources ("files/atlas/atlas.json"); composeApp provides it. */
fun interface SetupResources {
    suspend fun read(path: String): ByteArray
}

/** A role on the creator (D-106): the engine's five, then Student as "coming soon" ([role] null). */
data class RoleOption(val label: String, val blurb: String, val role: Role?) {
    val comingSoon: Boolean get() = role == null
}

/** One look option group on the creator (D-106); core:render's, shared with the next generation's look (CTL-974). */
typealias LookRow = com.creativegrpcx.cutetownlife.core.render.LookRow

/**
 * Character creation (CTL-607, D-106): [name], the [look] (Cozy People layer ids from the atlas's creator, one
 * [LookRow] an option group; none when the atlas has no creator, and the default look stands), the [role] and the
 * [villageName]. [nameError] and [villageError] say what is wrong once typed (or on Create); [canCreate] when both
 * names pass the rules in core:common ([Names]).
 */
data class CreateUiState(
    val slot: Int = 0,
    val name: String = "",
    val nameError: String? = null,
    val villageName: String = GameRepository.DEFAULT_VILLAGE,
    val villageError: String? = null,
    val roles: List<RoleOption> = ROLE_OPTIONS,
    val role: Role = Role.FARMER,
    val lookRows: List<LookRow> = emptyList(),
    val look: List<String> = emptyList(),
    val pets: List<PetOption> = PET_OPTIONS,
    val pet: PetChoice = PetChoice.NONE,
    val petName: String = "",
    val petNameError: String? = null,
    /** CTL-960: the world's drama settings, chosen here and kept in the new world. */
    val politics: Politics = Politics.DRAMA,
    val incidents: IncidentLevel = IncidentLevel.NORMAL,
    val growthPace: GrowthPace = GrowthPace.NORMAL,
    /** CTL-1027: growing pains at City level; on by default. */
    val growingPains: Boolean = true,
    val busy: Boolean = false,
    /** CTL-988: making a character in a joined world: no village name, pet or world rules. */
    val joining: Boolean = false,
    val destination: SetupDestination? = null,
    val message: String? = null,
) {
    /** The stray's note, shown while no pet is chosen. */
    val strayNote: String? get() = if (pet == PetChoice.NONE) STRAY_NOTE else null

    val canCreate: Boolean
        get() = Names.problem(name) == null && !busy && (
            joining || (
                Names.problem(villageName) == null &&
                    (pet == PetChoice.NONE || Names.problem(petName) == null)
                )
            )
}

/** A pet choice on the creator: its chip [label] and the atlas [sprite] beside it (none for None). */
data class PetOption(val label: String, val sprite: String?, val choice: PetChoice)

/** What the creator says under the Pet chips while None is chosen. */
const val STRAY_NOTE = "With none, a stray may find you in the first week."

internal val PET_OPTIONS = listOf(
    PetOption("Cat", "Pet/Cat", PetChoice.CAT),
    PetOption("Dog", "Pet/Dog", PetChoice.DOG),
    PetOption("None", null, PetChoice.NONE),
)

sealed interface CreateAction {
    data class SetName(val name: String) : CreateAction

    data class SetVillage(val name: String) : CreateAction

    /** A role on the list; a "coming soon" one is ignored. */
    data class ChooseRole(val role: Role) : CreateAction

    /** The pet step's chip; a cat or dog puts its default name in while the name is empty or the other's default. */
    data class ChoosePet(val choice: PetChoice) : CreateAction

    data class SetPetName(val name: String) : CreateAction

    /** The World row's Politics chip (CTL-960). */
    data class SetPolitics(val politics: Politics) : CreateAction

    /** The World row's Incidents chip (CTL-960). */
    data class SetIncidents(val incidents: IncidentLevel) : CreateAction

    /** The World row's Growth pace chip (CTL-996). */
    data class SetGrowthPace(val pace: GrowthPace) : CreateAction

    /** The World row's Growing pains chip (CTL-1027). */
    data class SetGrowingPains(val on: Boolean) : CreateAction

    /** The next ([step] 1) or previous (-1) style in [family], wrapping round. */
    data class StepStyle(val family: String, val step: Int) : CreateAction

    /** The next or previous colour in [family], wrapping round. */
    data class StepColour(val family: String, val step: Int) : CreateAction

    /** Start the game: the names are checked first. */
    data object Create : CreateAction

    data object Navigated : CreateAction

    data object DismissMessage : CreateAction
}

/**
 * The creator for a new game in [slot]: the look's options come from the fetched atlas's creator (read through
 * [resources]); Create starts the game through [game] as set up and goes into the world. With [joining] (CTL-988) it
 * makes the character of a first visit to a joined world through [servers] instead and goes [SetupDestination.Joined].
 */
class CreateViewModel(
    private val slot: Int,
    private val game: GameRepository,
    private val resources: SetupResources,
    private val joining: Boolean = false,
    private val servers: ServerGames? = null,
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    val state: StateFlow<CreateUiState> = local.map { it.toUi(joining) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Local(slot = slot).toUi(joining))

    init {
        local.update { it.copy(slot = slot) }
        viewModelScope.launch {
            val text = runCatching { resources.read(Atlas.JSON).decodeToString() }.getOrNull() ?: return@launch
            val creator = runCatching { Atlas.parseCreator(text) }.getOrDefault(emptyList())
            val player = runCatching { Atlas.parseLooks(text)[PLAYER_LOOK] }.getOrNull().orEmpty()
            local.update { it.copy(creator = creator, choices = choicesFor(creator, player), fallbackLook = player) }
        }
    }

    fun onAction(action: CreateAction) {
        when (action) {
            is CreateAction.SetName -> local.update { it.copy(name = action.name, nameTouched = true) }

            is CreateAction.SetVillage -> local.update { it.copy(village = action.name, villageTouched = true) }

            is CreateAction.ChooseRole -> local.update { it.copy(role = action.role) }

            is CreateAction.ChoosePet -> local.update { it.withPet(action.choice) }

            is CreateAction.SetPetName -> local.update { it.copy(petName = action.name, petNameTouched = true) }

            is CreateAction.SetPolitics -> local.update { it.copy(politics = action.politics) }

            is CreateAction.SetIncidents -> local.update { it.copy(incidents = action.incidents) }

            is CreateAction.SetGrowthPace -> local.update { it.copy(growthPace = action.pace) }

            is CreateAction.SetGrowingPains -> local.update { it.copy(growingPains = action.on) }

            is CreateAction.StepStyle -> local.update {
                it.copy(choices = stepCreatorStyle(it.creator, it.choices, action.family, action.step))
            }

            is CreateAction.StepColour -> local.update {
                it.copy(choices = stepCreatorColour(it.creator, it.choices, action.family, action.step))
            }

            CreateAction.Create -> if (joining) createCharacter() else create()

            CreateAction.Navigated -> local.update { it.copy(destination = null) }

            CreateAction.DismissMessage -> local.update { it.copy(message = null) }
        }
    }

    /** A joined world's first visit (CTL-988): the name and look go to the server; its refusal is the message. */
    private fun createCharacter() {
        val ui = local.value
        if (ui.busy) return
        local.update { it.copy(nameTouched = true) }
        if (Names.problem(ui.name) != null) return
        val servers = servers
        if (servers == null) {
            local.update { it.copy(message = "Couldn't join: not connected.") }
            return
        }
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val refusal = servers.makeCharacter(Names.clean(ui.name), ui.role, ui.look())
            local.update {
                when (refusal) {
                    null -> it.copy(busy = false, destination = SetupDestination.Joined)

                    is Rejection.InvalidName -> it.copy(
                        busy = false,
                        nameTouched = true,
                        message = refusal.problem.message("name"),
                    )

                    is Rejection.WorldFull -> it.copy(busy = false, message = "The world is full now.")

                    else -> it.copy(busy = false, message = "Couldn't join: $refusal")
                }
            }
        }
    }

    private fun create() {
        val ui = local.value
        if (ui.busy) return
        local.update { it.copy(nameTouched = true, villageTouched = true, petNameTouched = true) }
        val withPet = ui.pet != PetChoice.NONE
        if (Names.problem(ui.name) != null || Names.problem(ui.village) != null) return
        if (withPet && Names.problem(ui.petName) != null) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val setup = NewGame(
                Names.clean(ui.name),
                Names.clean(ui.village),
                ui.role,
                ui.look(),
                pet = ui.pet,
                petName = if (withPet) Names.clean(ui.petName) else "",
                politics = ui.politics,
                incidents = ui.incidents,
                growthPace = ui.growthPace,
                growingPains = ui.growingPains,
            )
            val result = game.newGame(slot, setup)
            local.update {
                when (result) {
                    is OpenResult.Opened -> it.copy(busy = false, destination = SetupDestination.World(slot))

                    OpenResult.Empty -> it.copy(busy = false, message = "Slot $slot couldn't be started.")

                    is OpenResult.Failed -> it.copy(
                        busy = false,
                        message = "The game couldn't be saved: ${result.reason}",
                    )
                }
            }
        }
    }

    /** What the creator holds; [toUi] makes the screen's state from it. */
    private data class Local(
        val slot: Int = 0,
        val name: String = "",
        val nameTouched: Boolean = false,
        val village: String = GameRepository.DEFAULT_VILLAGE,
        val villageTouched: Boolean = false,
        val role: Role = Role.FARMER,
        val pet: PetChoice = PetChoice.NONE,
        val petName: String = "",
        val petNameTouched: Boolean = false,
        val politics: Politics = Politics.DRAMA,
        val incidents: IncidentLevel = IncidentLevel.NORMAL,
        val growthPace: GrowthPace = GrowthPace.NORMAL,
        val growingPains: Boolean = true,
        val creator: List<CreatorFamily> = emptyList(),
        val choices: List<LookOption> = emptyList(),
        val fallbackLook: List<String> = emptyList(),
        val busy: Boolean = false,
        val destination: SetupDestination? = null,
        val message: String? = null,
    ) {
        /** The look's layer ids: the creator's choices, or the atlas's default player look without a creator. */
        fun look(): List<String> = if (creator.isEmpty()) fallbackLook else CharacterLook.of(creator, choices).layers

        /** [choice] chosen: a cat or dog's default name goes in while the name is empty or the other kind's default. */
        fun withPet(choice: PetChoice): Local {
            val kind = choice.kind ?: return copy(pet = choice, petName = "", petNameTouched = false)
            val others = PetKind.entries.filter { it != kind }.map { it.defaultName }
            val replace = petName.isBlank() || petName in others
            return copy(pet = choice, petName = if (replace) kind.defaultName else petName)
        }

        fun toUi(joining: Boolean) = CreateUiState(
            slot = slot,
            joining = joining,
            pet = pet,
            petName = petName,
            politics = politics,
            incidents = incidents,
            growthPace = growthPace,
            growingPains = growingPains,
            petNameError = if (pet != PetChoice.NONE && petNameTouched) {
                Names.problem(petName)?.message("pet name")
            } else {
                null
            },
            name = name,
            nameError = if (nameTouched) Names.problem(name)?.message("name") else null,
            villageName = village,
            villageError = if (villageTouched) Names.problem(village)?.message("village name") else null,
            role = role,
            lookRows = creatorRows(creator, choices),
            look = look(),
            busy = busy,
            destination = destination,
            message = message,
        )
    }

    companion object {
        /** The atlas's named look a new character starts from. */
        const val PLAYER_LOOK = "player"
    }
}

/** The creator's starting choices (core:render's [creatorChoices]). */
internal fun choicesFor(creator: List<CreatorFamily>, look: List<String>): List<LookOption> =
    creatorChoices(creator, look)

/** What a name's [NameProblem] says on the creator. */
private fun NameProblem.message(what: String): String = when (this) {
    NameProblem.EMPTY -> "Type a $what."
    NameProblem.TOO_LONG -> "${Names.MAX_LENGTH} letters at most."
    NameProblem.NOT_LETTERS -> "Letters and spaces only."
    NameProblem.BLOCKED -> "Please choose another $what."
}

/** D-106's roles: the engine's five (Fisher from CTL-705, fishing on screen), then Student, which comes later. */
internal val ROLE_OPTIONS = listOf(
    RoleOption("Farmer", "Grow crops on your plots and sell the harvest.", Role.FARMER),
    RoleOption("Vendor", "Run a stall on the plaza and keep your regulars.", Role.VENDOR),
    RoleOption("Butcher", "Raise chickens and pigs; you start with 2 laying hens.", Role.BUTCHER),
    RoleOption("Worker", "Take side-job shifts around the village; they pay more.", Role.WORKER),
    RoleOption("Fisher", "Fish the pond, and the river from your bangka; you start with a bamboo rod.", Role.FISHER),
    RoleOption("Student", "Coming soon.", null),
)
