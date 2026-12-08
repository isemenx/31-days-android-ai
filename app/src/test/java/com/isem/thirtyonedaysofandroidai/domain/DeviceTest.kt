package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.jupiter.api.Test

class DeviceTest {

    // Phones report a bit less RAM than the box says: a 12 GB phone shows about 11.5 GB.
    private fun phone(totalRamGb: Double, freeStorageGb: Double = 100.0, lowRam: Boolean = false) =
        DeviceFacts("Test phone", "Test chip", 36, totalRamGb, totalRamGb / 3, freeStorageGb, lowRam)

    private fun fits(device: DeviceFacts) = catalogue.map { fitOf(it, device) }

    private val e2b = catalogue.single { it.name == "Gemma 4 E2B" }

    @Test
    fun `a 12 GB phone fits everything up to E2B and is tight on E4B`() {
        assertThat(fits(phone(11.5))).containsExactly(Fit.FITS, Fit.FITS, Fit.FITS, Fit.TIGHT)
    }

    @Test
    fun `an 8 GB phone fits 1B and is tight on E2B`() {
        assertThat(fits(phone(7.6))).containsExactly(Fit.FITS, Fit.FITS, Fit.TIGHT, Fit.NO_ROOM)
    }

    @Test
    fun `a 4 GB phone fits only the 270M model`() {
        assertThat(fits(phone(3.7))).containsExactly(Fit.FITS, Fit.TIGHT, Fit.NO_ROOM, Fit.NO_ROOM)
    }

    @Test
    fun `the RAM limits are a third and a half, inclusive`() {
        val needGb = e2b.fileGb * 1.3
        assertThat(fitOf(e2b, phone(needGb / 0.35))).isEqualTo(Fit.FITS)
        assertThat(fitOf(e2b, phone(needGb / 0.35 - 0.01))).isEqualTo(Fit.TIGHT)
        assertThat(fitOf(e2b, phone(needGb / 0.5))).isEqualTo(Fit.TIGHT)
        assertThat(fitOf(e2b, phone(needGb / 0.5 - 0.01))).isEqualTo(Fit.NO_ROOM)
    }

    @Test
    fun `a low RAM phone has no room for any model`() {
        assertThat(fits(phone(16.0, lowRam = true))).containsExactly(Fit.NO_ROOM, Fit.NO_ROOM, Fit.NO_ROOM, Fit.NO_ROOM)
    }

    @Test
    fun `the download needs the file plus 20 percent of free storage`() {
        assertThat(fitOf(e2b, phone(16.0, freeStorageGb = e2b.fileGb * 1.2))).isEqualTo(Fit.FITS)
        assertThat(fitOf(e2b, phone(16.0, freeStorageGb = e2b.fileGb * 1.2 - 0.01))).isEqualTo(Fit.NO_ROOM)
    }

    @Test
    fun `biggestWith picks the biggest file with that fit, or null`() {
        assertThat(biggestWith(Fit.FITS, phone(11.5))?.name).isEqualTo("Gemma 4 E2B")
        assertThat(biggestWith(Fit.TIGHT, phone(11.5))?.name).isEqualTo("Gemma 4 E4B")
        assertThat(biggestWith(Fit.FITS, phone(16.0, lowRam = true))).isNull()
    }
}
