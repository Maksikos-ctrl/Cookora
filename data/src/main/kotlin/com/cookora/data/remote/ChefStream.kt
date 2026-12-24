package com.cookora.data.remote

import java.io.IOException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

/** Streams the chef's answer piece by piece over server-sent events. */
class ChefStream(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val json: Json,
) {
    fun chat(request: ChatRequestDto): Flow<String> = callbackFlow {
        val httpRequest = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1/chef/chat").build())
            .post(json.encodeToString(request).toRequestBody("application/json".toMediaType()))
            .build()

        val source = EventSources.createFactory(client).newEventSource(
            httpRequest,
            object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    when (type) {
                        "delta" -> trySend(json.decodeFromString<DeltaDto>(data).text)
                        "done" -> close()
                        "error" -> close(IOException("The answer broke off"))
                    }
                }

                // A finished answer always sends "done" first, so reaching this means it was cut short.
                override fun onClosed(eventSource: EventSource) {
                    close(IOException("The stream ended early"))
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    close(IOException("Chat failed with HTTP ${response?.code}", t))
                }
            },
        )
        awaitClose { source.cancel() }
    }
}
