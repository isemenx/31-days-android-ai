package com.isem.thirtyonedaysofandroidai.data

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isSameInstanceAs
import assertk.assertions.prop
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.type.Candidate
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.UnknownException
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.UnknownHostException

// Firebase AI Logic's exception constructors are Kotlin-internal; they are public in bytecode, so the
// tests build them the way the SDK does, through their (message, cause) constructor.
private inline fun <reified T : Throwable> firebase(message: String, cause: Throwable? = null): T =
    T::class.java.getConstructor(String::class.java, Throwable::class.java).newInstance(message, cause)

class FirebaseErrorsTest {

    @OptIn(PublicPreviewAPI::class)
    private fun stopped(reason: FinishReason): ResponseStoppedException {
        val candidate = Candidate::class.java.constructors.single { it.parameterCount == 7 }
            .newInstance(Content("model", emptyList()), emptyList<Any>(), null, reason, null, null, null)
        val response = GenerateContentResponse::class.java.constructors.single { it.parameterCount == 5 }
            .newInstance(listOf(candidate), InferenceSource.IN_CLOUD, null, null, null)
        return ResponseStoppedException::class.java
            .getConstructor(GenerateContentResponse::class.java, Throwable::class.java)
            .newInstance(response, null)
    }

    @Test
    fun `an IOException anywhere down the cause chain is offline`() {
        assertThat(IOException("no route").toAiError()).isEqualTo(AiError.OFFLINE)
        assertThat(firebase<UnknownException>("wrapped", UnknownHostException("x")).toAiError()).isEqualTo(AiError.OFFLINE)
    }

    @Test
    fun `quota and a busy server are temporary`() {
        assertThat(firebase<QuotaExceededException>("429").toAiError()).isEqualTo(AiError.QUOTA)
        assertThat(firebase<ServerException>("503 overloaded").toAiError()).isEqualTo(AiError.SERVER_BUSY)
        assertThat(RequestTimeoutException::class.java
            .getConstructor(String::class.java, Throwable::class.java, List::class.java)
            .newInstance("slow", null, emptyList<Content>()).toAiError()).isEqualTo(AiError.TIMEOUT)
    }

    @Test
    fun `a wrong model name is not set up, not a busy server`() {
        val wrongModel = firebase<ServerException>("models/gemini-9-wrong-model is not found for API version v1main")

        assertThat(wrongModel.toAiError()).isEqualTo(AiError.NOT_SET_UP)
    }

    @Test
    fun `blocked prompts and replies are blocked`() {
        assertThat(firebase<PromptBlockedException>("blocked").toAiError()).isEqualTo(AiError.BLOCKED)
        assertThat(firebase<ContentBlockedException>("blocked").toAiError()).isEqualTo(AiError.BLOCKED)
    }

    @Test
    fun `a reply stopped by the safety settings is blocked`() {
        listOf(FinishReason.SAFETY, FinishReason.BLOCKLIST, FinishReason.PROHIBITED_CONTENT, FinishReason.SPII).forEach {
            assertThat(stopped(it).toAiError()).isEqualTo(AiError.BLOCKED)
        }
    }

    @Test
    fun `a reply stopped for another reason is stopped`() {
        assertThat(stopped(FinishReason.MAX_TOKENS).toAiError()).isEqualTo(AiError.STOPPED)
    }

    @Test
    fun `a bad key or a disabled service is not set up`() {
        assertThat(firebase<InvalidAPIKeyException>("key").toAiError()).isEqualTo(AiError.NOT_SET_UP)
        assertThat(firebase<ServiceDisabledException>("off").toAiError()).isEqualTo(AiError.NOT_SET_UP)
    }

    @Test
    fun `anything else is unknown`() {
        assertThat(IllegalStateException("bug").toAiError()).isEqualTo(AiError.UNKNOWN)
    }

    @Test
    fun `toAiException keeps the cause and passes sorted failures and cancellation through`() {
        val quota = firebase<QuotaExceededException>("429")
        val wrapped = quota.toAiException()
        assertThat(wrapped).isInstanceOf<AiException>().prop(AiException::error).isEqualTo(AiError.QUOTA)
        assertThat(wrapped.cause).isSameInstanceAs(quota)

        val sorted = AiException(AiError.TIMEOUT)
        assertThat(sorted.toAiException()).isSameInstanceAs(sorted)
        val cancel = CancellationException("left")
        assertThat(cancel.toAiException()).isSameInstanceAs(cancel)
    }

    @Test
    fun `firebaseCall rethrows a Firebase failure as an AiException`() = runTest {
        assertFailure { firebaseCall { throw firebase<ServerException>("503") } }
            .isInstanceOf<AiException>()
            .prop(AiException::error)
            .isEqualTo(AiError.SERVER_BUSY)
    }
}
