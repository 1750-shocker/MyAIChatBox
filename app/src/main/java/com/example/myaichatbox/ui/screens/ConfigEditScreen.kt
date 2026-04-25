package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.data.ApiConfig
import com.example.myaichatbox.ui.ChatViewModel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditScreen(
    viewModel: ChatViewModel,
    configId: String,
    onNavigateBack: () -> Unit
) {
    val configs by viewModel.configs.collectAsState()
    val existingConfig = if (configId != "new") {
        configs.find { it.id == configId }
    } else {
        null
    }

    var name by remember { mutableStateOf(existingConfig?.name ?: "") }
    var baseUrl by remember { mutableStateOf(existingConfig?.baseUrl ?: "https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf(existingConfig?.apiKey ?: "") }
    var modelsText by remember { mutableStateOf(existingConfig?.models?.joinToString(",") ?: "") }
    var selectedModel by remember { mutableStateOf(existingConfig?.selectedModel ?: "") }

    fun onSave() {
        if (name.isEmpty() || baseUrl.isEmpty() || apiKey.isEmpty() || modelsText.isEmpty()) {
            return
        }
        val models = modelsText.split(",").map { it.trim() }
        val config = ApiConfig(
            id = existingConfig?.id ?: UUID.randomUUID().toString(),
            name = name,
            baseUrl = baseUrl,
            apiKey = apiKey,
            models = models,
            selectedModel = selectedModel.ifEmpty { models.firstOrNull() ?: "" }
        )
        viewModel.saveConfig(config)
        onNavigateBack()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (configId == "new") "New Config" else "Edit Config") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Config Name") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g., OpenAI Prod") }
            )

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g., https://api.openai.com/v1") }
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Paste your API key") }
            )

            OutlinedTextField(
                value = modelsText,
                onValueChange = { modelsText = it },
                label = { Text("Models (comma-separated)") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g., gpt-4o,gpt-4o-mini") }
            )

            OutlinedTextField(
                value = selectedModel,
                onValueChange = { selectedModel = it },
                label = { Text("Default Model") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Leave empty to use first model") }
            )

            Text(
                text = "Tip: Models should be comma-separated. The first model will be selected by default.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = { onSave() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                enabled = name.isNotEmpty() && baseUrl.isNotEmpty() && apiKey.isNotEmpty() && modelsText.isNotEmpty()
            ) {
                Text("Save Config")
            }
        }
    }
}
