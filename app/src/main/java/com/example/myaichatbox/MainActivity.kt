package com.example.myaichatbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.myaichatbox.data.ConfigRepository
import com.example.myaichatbox.ui.ChatViewModel
import com.example.myaichatbox.ui.navigation.Screen
import com.example.myaichatbox.ui.screens.ChatScreen
import com.example.myaichatbox.ui.screens.ConfigEditScreen
import com.example.myaichatbox.ui.screens.ConfigListScreen
import com.example.myaichatbox.ui.theme.MyAIChatBoxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyAIChatBoxTheme {
                val repository = remember { ConfigRepository(applicationContext) }
                val navController = rememberNavController()
                val viewModel: ChatViewModel = viewModel(factory = ChatViewModel.Factory(repository))

                NavHost(navController = navController, startDestination = Screen.Chat.route) {
                    composable(Screen.Chat.route) {
                        ChatScreen(
                            viewModel = viewModel,
                            onNavigateToConfigs = { navController.navigate(Screen.ConfigList.route) }
                        )
                    }

                    composable(Screen.ConfigList.route) {
                        ConfigListScreen(
                            viewModel = viewModel,
                            onNavigateBack = { navController.navigateUp() },
                            onNavigateToEdit = { configId ->
                                navController.navigate(Screen.ConfigEdit.createRoute(if (configId == "new") null else configId))
                            }
                        )
                    }

                    composable(
                        route = Screen.ConfigEdit.route,
                        arguments = listOf(
                            navArgument("configId") {
                                type = NavType.StringType
                                defaultValue = "new"
                            }
                        )
                    ) { backStackEntry ->
                        val configId = backStackEntry.arguments?.getString("configId") ?: "new"
                        ConfigEditScreen(
                            viewModel = viewModel,
                            configId = configId,
                            onNavigateBack = { navController.navigateUp() }
                        )
                    }
                }
            }
        }
    }
}
