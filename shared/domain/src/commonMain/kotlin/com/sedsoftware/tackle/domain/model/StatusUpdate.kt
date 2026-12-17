package com.sedsoftware.tackle.domain.model

data class StatusUpdate(
    val text: String,
    val spoilerText: String,
    val sensitive: Boolean,
    val mediaIds: List<String>,
    val poll: Poll? = null,
    val language: String = "",
    val quoteApprovalPolicy: String? = null,
)
