package com.isem.thirtyonedaysofandroidai.presentation.roast

import androidx.compose.ui.graphics.Color
import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class ScoreColorTest {

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 4])
    fun `0 to 4 is red`(score: Int) {
        assertThat(scoreColor(score)).isEqualTo(Color(0xFFFF5A5F))
    }

    @ParameterizedTest
    @ValueSource(ints = [5, 6, 7])
    fun `5 to 7 is amber`(score: Int) {
        assertThat(scoreColor(score)).isEqualTo(Color(0xFFFFB020))
    }

    @ParameterizedTest
    @ValueSource(ints = [8, 9, 10])
    fun `8 to 10 is green`(score: Int) {
        assertThat(scoreColor(score)).isEqualTo(Color(0xFF3DDC84))
    }
}
