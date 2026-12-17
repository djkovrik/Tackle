package com.sedsoftware.tackle.main.viewmedia

import kotlinx.coroutines.flow.Flow

interface ViewMediaComponentGateways {
    interface Api {
        suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit): Flow<Float>
    }
}
