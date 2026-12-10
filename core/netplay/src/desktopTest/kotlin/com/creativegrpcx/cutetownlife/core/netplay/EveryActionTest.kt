package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every [Action] and every [Rejection] crosses the wire (CTL-981). The subtypes are found by reflection and each is
 * built with sample values, so a new action or refusal without `@Serializable` fails here, not on a server.
 */
class EveryActionTest {
    @Test
    fun everyActionRoundTrips() {
        val kinds = subtypes(Action::class.java)
        assertTrue(kinds.size > 100, "found only ${kinds.size} actions")
        assertEquals(kinds.size, Action.serializer().descriptor.getElementDescriptor(1).elementsCount)
        kinds.forEachIndexed { seq, kind ->
            val action = instance(kind) as Action
            val message = ClientMessage.Act(action, seq.toLong())
            assertEquals(message, Wire.decodeClient(Wire.encode(message)), kind.name)
        }
    }

    @Test
    fun everyRejectionRoundTrips() {
        val kinds = subtypes(Rejection::class.java)
        assertTrue(kinds.size > 100, "found only ${kinds.size} refusals")
        assertEquals(kinds.size, Rejection.serializer().descriptor.getElementDescriptor(1).elementsCount)
        kinds.forEachIndexed { seq, kind ->
            val message = ServerMessage.Rejected(seq.toLong(), instance(kind) as Rejection)
            assertEquals(message, Wire.decodeServer(Wire.encode(message)), kind.name)
        }
    }

    @Test
    fun everyActResultRoundTrips() {
        val result = instance(ActResult::class.java) as ActResult
        assertTrue(result.gift != null && result.heartEvent != null && result.date != null && result.wedding != null)
        val message = ServerMessage.Accepted(1, result.copy(found = listOf(instance(NewFind::class.java) as NewFind)))
        assertEquals(message, Wire.decodeServer(Wire.encode(message)))
    }

    private companion object {
        /** Kotlin's default-arguments and the serialization plugin's constructors take one of these. */
        val SYNTHETIC_MARKERS = setOf(
            "kotlin.jvm.internal.DefaultConstructorMarker",
            "kotlinx.serialization.internal.SerializationConstructorMarker",
        )
    }

    private fun subtypes(sealed: Class<*>): List<Class<*>> =
        sealed.declaredClasses.filter { sealed.isAssignableFrom(it) && !it.isInterface }.sortedBy { it.name }

    private fun sample(type: Class<*>): Any? = when (type) {
        Int::class.javaPrimitiveType, Int::class.javaObjectType -> 1
        Long::class.javaPrimitiveType, Long::class.javaObjectType -> 2L
        Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> true
        Double::class.javaPrimitiveType, Double::class.javaObjectType -> 1.0
        String::class.java -> "x"
        List::class.java, Collection::class.java -> emptyList<Any>()
        Set::class.java -> emptySet<Any>()
        Map::class.java -> emptyMap<Any, Any>()
        else -> if (type.isEnum) type.enumConstants.first() else instance(type)
    }

    /** One value of [type]: an object's instance, a sealed type's first nested kind, or a class built from samples. */
    private fun instance(type: Class<*>): Any {
        type.declaredFields.firstOrNull { it.name == "INSTANCE" && Modifier.isStatic(it.modifiers) }?.let {
            return it.get(null)
        }
        if (type.isInterface || Modifier.isAbstract(type.modifiers)) {
            return instance(
                type.declaredClasses.filter {
                    type.isAssignableFrom(it) && !it.isInterface
                }.minBy { it.name },
            )
        }
        val constructor = type.declaredConstructors
            .filter { c -> c.parameterTypes.none { it.name in SYNTHETIC_MARKERS } }
            .maxBy { it.parameterCount }
        constructor.isAccessible = true
        return constructor.newInstance(*constructor.parameterTypes.map { sample(it) }.toTypedArray())
    }
}
