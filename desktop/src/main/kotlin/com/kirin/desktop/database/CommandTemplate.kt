package com.kirin.desktop.data

import kotlinx.serialization.Serializable

@Serializable
data class CommandTemplate(
    val id: Int,
    val name: String,
    val template: String,
)
