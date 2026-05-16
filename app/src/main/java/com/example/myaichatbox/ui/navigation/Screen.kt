package com.example.myaichatbox.ui.navigation

sealed class Screen(val route: String) {
    object Chat : Screen("chat")
    object ConfigList : Screen("config_list")
    object ConfigEdit : Screen("config_edit/{configId}") {
        fun createRoute(configId: String? = null) = if (configId != null) {
            "config_edit/$configId"
        } else {
            "config_edit/new"
        }
    }
    object ConversationList : Screen("conversation_list")
}
