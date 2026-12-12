package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class ModelDownloadTest {

    private val spec = ModelSpec(url = "https://example.test/m", sha256 = "ab", sizeBytes = 2_588_147_712L, fileName = "m.litertlm")

    private fun work(stage: WorkStage, wifiOnly: Boolean = true) = DownloadWork(stage = stage, wifiOnly = wifiOnly)

    @Test
    fun `total MB rounds down like the course`() {
        assertThat(spec.totalMb).isEqualTo(2_588L)
    }

    @Test
    fun `no work and no file is not downloaded`() {
        assertThat(downloadStateOf(fileExists = false, work = null, spec = spec)).isEqualTo(DownloadState.NotDownloaded)
    }

    @Test
    fun `a file on disk is ready whatever the work says`() {
        WorkStage.entries.forEach { stage ->
            assertThat(downloadStateOf(fileExists = true, work = work(stage), spec = spec)).isEqualTo(DownloadState.Ready)
        }
        assertThat(downloadStateOf(fileExists = true, work = null, spec = spec)).isEqualTo(DownloadState.Ready)
    }

    @Test
    fun `enqueued work waits for the network it asked for`() {
        assertThat(downloadStateOf(false, work(WorkStage.ENQUEUED, wifiOnly = true), spec))
            .isEqualTo(DownloadState.Waiting(wifiOnly = true, attempt = 0))
        assertThat(downloadStateOf(false, work(WorkStage.ENQUEUED, wifiOnly = false), spec))
            .isEqualTo(DownloadState.Waiting(wifiOnly = false, attempt = 0))
    }

    @Test
    fun `blocked work also waits`() {
        assertThat(downloadStateOf(false, work(WorkStage.BLOCKED), spec)).isEqualTo(DownloadState.Waiting(wifiOnly = true, attempt = 0))
    }

    @Test
    fun `enqueued work after a failed try says which try`() {
        assertThat(downloadStateOf(false, work(WorkStage.ENQUEUED).copy(attempt = 2), spec))
            .isEqualTo(DownloadState.Waiting(wifiOnly = true, attempt = 2))
    }

    @Test
    fun `running work shows whole megabytes of the total`() {
        val running = work(WorkStage.RUNNING).copy(doneBytes = 1_035_999_999L)
        assertThat(downloadStateOf(false, running, spec)).isEqualTo(DownloadState.Downloading(1_035, 2_588))
    }

    @Test
    fun `running work with no progress yet shows zero`() {
        assertThat(downloadStateOf(false, work(WorkStage.RUNNING), spec)).isEqualTo(DownloadState.Downloading(0, 2_588))
    }

    @Test
    fun `running work in the checking stage is checking`() {
        val checking = work(WorkStage.RUNNING).copy(checking = true, doneBytes = 2_588_147_712L)
        assertThat(downloadStateOf(false, checking, spec)).isEqualTo(DownloadState.Checking)
    }

    @Test
    fun `failed work carries its reason`() {
        val failed = work(WorkStage.FAILED).copy(error = DownloadError.Damaged)
        assertThat(downloadStateOf(false, failed, spec)).isEqualTo(DownloadState.Failed(DownloadError.Damaged))
    }

    @Test
    fun `failed work without a reason is an unknown error`() {
        assertThat(downloadStateOf(false, work(WorkStage.FAILED), spec)).isEqualTo(DownloadState.Failed(DownloadError.Unknown))
    }

    @Test
    fun `cancelled work can start again`() {
        assertThat(downloadStateOf(false, work(WorkStage.CANCELLED), spec)).isEqualTo(DownloadState.NotDownloaded)
    }

    @Test
    fun `succeeded work whose file is gone can start again`() {
        assertThat(downloadStateOf(false, work(WorkStage.SUCCEEDED), spec)).isEqualTo(DownloadState.NotDownloaded)
    }
}
