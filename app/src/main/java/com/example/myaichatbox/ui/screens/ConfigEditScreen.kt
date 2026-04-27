package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.data.ApiConfig
import com.example.myaichatbox.data.Providers
import com.example.myaichatbox.ui.ChatViewModel
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditScreen(
    viewModel: ChatViewModel,
    configId: String,
    onNavigateBack: () -> Unit
) {
    val configs by viewModel.configs.collectAsState()
    val isFetchingModels by viewModel.isFetchingModels.collectAsState()
    val existingConfig = if (configId != "new") {
        configs.find { it.id == configId }
    } else {
        null
    }

    var name by remember { mutableStateOf(existingConfig?.name ?: "") }
    var provider by remember { mutableStateOf(existingConfig?.provider ?: Providers.OPENAI) }
    var baseUrl by remember {
        mutableStateOf(
            existingConfig?.baseUrl ?: Providers.defaultBaseUrl(Providers.OPENAI)
        )
    }
    var apiKey by remember { mutableStateOf(existingConfig?.apiKey ?: "") }
    var modelsText by remember { mutableStateOf(existingConfig?.models?.joinToString(",") ?: "") }
    var selectedModel by remember { mutableStateOf(existingConfig?.selectedModel ?: "") }
    var maxTokensText by remember { mutableStateOf((existingConfig?.maxTokens ?: 4096).toString()) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    fun onProviderChange(newProvider: String) {
        if (newProvider == provider) return
        val oldDefault = Providers.defaultBaseUrl(provider)
        if (baseUrl.isEmpty() || baseUrl == oldDefault) {
            baseUrl = Providers.defaultBaseUrl(newProvider)
        }
        provider = newProvider
    }

    fun onSave() {
        if (name.isEmpty() || baseUrl.isEmpty() || apiKey.isEmpty() || modelsText.isEmpty()) {
            return
        }
        val models = modelsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val config = ApiConfig(
            id = existingConfig?.id ?: UUID.randomUUID().toString(),
            name = name,
            provider = provider,
            baseUrl = baseUrl,
            apiKey = apiKey,
            models = models,
            selectedModel = selectedModel.ifEmpty { models.firstOrNull() ?: "" },
            maxTokens = maxTokensText.toIntOrNull() ?: 4096
        )
        viewModel.saveConfig(config)
        onNavigateBack()
    }

    fun onFetchModels() {
        if (baseUrl.isEmpty() || apiKey.isEmpty()) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Fill base URL and API key first")
            }
            return
        }
        viewModel.fetchModels(provider, baseUrl, apiKey) { result ->
            coroutineScope.launch {
                result.onSuccess { models ->
                    if (models.isEmpty()) {
                        snackbarHostState.showSnackbar("No models returned")
                    } else {
                        modelsText = models.joinToString(",")
                        if (selectedModel.isEmpty()) {
                            selectedModel = models.first()
                        }
                        snackbarHostState.showSnackbar("Loaded ${models.size} models")
                    }
                }
                result.onFailure { e ->
                    snackbarHostState.showSnackbar("Failed: ${e.message}")
                }
            }
        }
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
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Provider", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Providers.ALL.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { onProviderChange(p) },
                            label = { Text(Providers.displayName(p)) }
                        )
                    }
                }
                Text(
                    text = if (provider == Providers.ANTHROPIC) {
                        "Uses /messages endpoint, x-api-key header, requires max_tokens."
                    } else {
                        "Uses /chat/completions endpoint, Bearer token. Compatible with OpenAI, DeepSeek, Ollama, etc."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Config Name") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g., Claude Prod") }
            )

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                modifier = Modifier.fillMaxWidth()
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
                placeholder = {
                    Text(
                        if (provider == Providers.ANTHROPIC)
                            "e.g., claude-sonnet-4-6,claude-opus-4-7"
                        else
                            "e.g., gpt-4o,gpt-4o-mini"
                    )
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onFetchModels() },
                    enabled = !isFetchingModels && baseUrl.isNotEmpty() && apiKey.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isFetchingModels) {
                        Box(modifier = Modifier.size(20.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                        }
                    } else {
                        Text("Fetch Models from /models")
                    }
                }
            }

            OutlinedTextField(
                value = selectedModel,
                onValueChange = { selectedModel = it },
                label = { Text("Default Model") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Leave empty to use first model") }
            )

            if (provider == Providers.ANTHROPIC) {
                OutlinedTextField(
                    value = maxTokensText,
                    onValueChange = { maxTokensText = it.filter { c -> c.isDigit() } },
                    label = { Text("Max Tokens (Anthropic required)") },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("4096") }
                )
            }

            Button(
                onClick = { onSave() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(top = 8.dp),
                enabled = name.isNotEmpty() && baseUrl.isNotEmpty() && apiKey.isNotEmpty() && modelsText.isNotEmpty()
            ) {
                Text("Save Config")
            }

            // Keep bottom actions reachable when IME/navigation bars are visible.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
            )
        }
    }
}
