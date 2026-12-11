package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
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
}
