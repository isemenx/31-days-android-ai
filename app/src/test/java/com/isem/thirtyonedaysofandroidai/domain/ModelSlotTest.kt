package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ModelSlotTest {

    private val slot = ModelSlot()
    private val released = mutableListOf<String>()

    @Test
    fun `taking the slot asks the previous holder to release its model first`() = runTest {
        slot.take("chat") { released += "chat" }
        slot.take("bench") { released += "bench" }
        assertThat(released).containsExactly("chat")
    }

    @Test
    fun `the same owner taking it again releases nothing`() = runTest {
        slot.take("bench") { released += "bench" }
        slot.take("bench") { released += "bench" }
        assertThat(released).isEmpty()
    }

    @Test
    fun `after leaving, the next owner has nobody to ask`() = runTest {
        slot.take("chat") { released += "chat" }
        slot.leave("chat")
        slot.take("bench") { released += "bench" }
        assertThat(released).isEmpty()
    }

    @Test
    fun `leaving does nothing for an owner that no longer holds it`() = runTest {
        slot.take("chat") { released += "chat" }
        slot.take("bench") { released += "bench" }
        slot.leave("chat")
        slot.take("chat") { released += "chat" }
        assertThat(released).containsExactly("chat", "bench")
    }

    @Test
    fun `takeIfFree takes an empty slot and the next owner asks it to release`() = runTest {
        assertThat(slot.takeIfFree("routing") { released += "routing" }).isTrue()
        slot.take("bench") { released += "bench" }
        assertThat(released).containsExactly("routing")
    }

    @Test
    fun `takeIfFree leaves another holder alone and says so`() = runTest {
        slot.take("bench") { released += "bench" }
        assertThat(slot.takeIfFree("routing") { released += "routing" }).isFalse()
        assertThat(released).isEmpty()
        slot.take("chat") { released += "chat" }
        assertThat(released).containsExactly("bench")
    }

    @Test
    fun `takeIfFree by the holder itself keeps it`() = runTest {
        slot.take("routing") { released += "routing" }
        assertThat(slot.takeIfFree("routing") { released += "routing" }).isTrue()
        assertThat(released).isEmpty()
    }
}
