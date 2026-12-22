package com.sedsoftware.tackle.domain.api

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

// Only the confirmed operation and its reconciliation read inherit this immutable session.
// Do not include credentials in diagnostics (including coroutine context dumps).
class PostRequest(
    val postId: String,
    val host: String,
    val token: String,
    val current: () -> Boolean,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<PostRequest>
}
