package com.isem.thirtyonedaysofandroidai.data

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.isem.thirtyonedaysofandroidai.domain.RawAnswer
import com.isem.thirtyonedaysofandroidai.domain.RawCitation
import org.junit.jupiter.api.Test

class ParseAnswerTest {

    @Test
    fun `a full reply is read as it is`() {
        val json = """{"found":true,"answer":"Friday at 5.","citations":[{"source":1,"quote":"at 5 on Friday"},{"source":2,"quote":"Dr. Koval"}]}"""
        assertThat(parseAnswer(json)).isEqualTo(
            RawAnswer(true, "Friday at 5.", listOf(RawCitation(1, "at 5 on Friday"), RawCitation(2, "Dr. Koval")))
        )
    }

    @Test
    fun `missing fields are not found and empty, never a crash`() {
        assertThat(parseAnswer("{}")).isEqualTo(RawAnswer(false, "", emptyList()))
        assertThat(parseAnswer("""{"found":true,"answer":null}""")).isEqualTo(RawAnswer(true, "", emptyList()))
    }

    @Test
    fun `a citation without a number or a quote is dropped`() {
        val json = """{"found":true,"answer":"x","citations":[{"quote":"a"},{"source":0,"quote":"b"},{"source":1},{"source":1,"quote":null},"text",{"source":3,"quote":"c"}]}"""
        assertThat(parseAnswer(json).citations).isEqualTo(listOf(RawCitation(3, "c")))
    }

    @Test
    fun `broken JSON throws`() {
        assertFailure { parseAnswer("Sure! Here is the answer") }
    }
}
