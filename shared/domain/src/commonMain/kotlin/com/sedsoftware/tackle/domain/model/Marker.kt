package com.sedsoftware.tackle.domain.model

enum class MarkerTimeline { HOME, NOTIFICATIONS }

data class Marker(
    val lastReadId: String,
    val version: Int,
)
