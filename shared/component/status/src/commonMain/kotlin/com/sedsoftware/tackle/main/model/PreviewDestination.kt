package com.sedsoftware.tackle.main.model

import com.sedsoftware.tackle.utils.extension.WebDestination
import com.sedsoftware.tackle.utils.extension.webDestination

typealias PreviewDestination = WebDestination

fun previewDestination(url: String): PreviewDestination? = webDestination(url)
