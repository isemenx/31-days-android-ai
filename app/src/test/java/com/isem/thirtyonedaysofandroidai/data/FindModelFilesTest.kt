package com.isem.thirtyonedaysofandroidai.data

import assertk.assertThat
import assertk.assertions.containsExactly
import com.isem.thirtyonedaysofandroidai.domain.EMBEDDING_FILE_NAME
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FindModelFilesTest {

    @Test
    fun `the bench lists chat models smallest first and leaves out the embedding model`(@TempDir folder: File) {
        File(folder, "gemma-4-E2B-it.litertlm").writeBytes(ByteArray(30))
        File(folder, "gemma3-1b-it-int4.litertlm").writeBytes(ByteArray(10))
        File(folder, EMBEDDING_FILE_NAME).writeBytes(ByteArray(5))
        File(folder, "gemma-4-E2B-it.litertlm.part").writeBytes(ByteArray(1))

        val names = findModelFiles(folder).map { it.file.name }

        assertThat(names).containsExactly("gemma3-1b-it-int4.litertlm", "gemma-4-E2B-it.litertlm")
    }
}
