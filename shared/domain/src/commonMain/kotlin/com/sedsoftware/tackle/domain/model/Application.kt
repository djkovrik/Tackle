package com.sedsoftware.tackle.domain.model

data class Application(
    val name: String,
    val website: String,
    val clientId: String,
    val clientSecret: String,
    val vapidPublicKey: String = "",
)
