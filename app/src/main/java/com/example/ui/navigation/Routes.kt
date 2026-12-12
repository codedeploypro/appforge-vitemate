package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object BrowserRoute

@Serializable
data object QueueRoute

@Serializable
data object LibraryRoute

@Serializable
data object SettingsRoute

@Serializable
data class PlayerRoute(val itemId: Long)
