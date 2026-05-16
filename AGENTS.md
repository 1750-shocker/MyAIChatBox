# MyAIChatBox

## Repo Shape
- Single Android app module: `:app`. No monorepo, no backend, no JS toolchain.
- Use the Gradle wrapper from repo root: `./gradlew ...`.
- Entrypoint: `app/src/main/java/com/example/myaichatbox/MainActivity.kt`.
- Navigation via `Screen` sealed class in `ui/navigation/Screen.kt`; routes: chat, config list/edit, conversation list, SSH server list/edit, SSH terminal.
- All source lives under `com.example.myaichatbox` with two packages: `data/` (models, repos, SSH, terminal emulator) and `ui/` (view models, screens, theme, navigation).

## Verified Commands
- Build debug APK: `./gradlew :app:assembleDebug`
- Build release APK: `./gradlew :app:assembleRelease`
- Install on device/emulator: `./gradlew :app:installDebug`
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Android lint: `./gradlew :app:lintDebug`
- Instrumentation tests (needs device): `./gradlew :app:connectedDebugAndroidTest`
- List all tasks: `./gradlew :app:tasks --all`

## Verification Notes
- Only default sample tests exist (`ExampleUnitTest.kt`, `ExampleInstrumentedTest.kt`); do not assume real coverage.
- No ktlint/detekt/spotless; Android lint is the only static check.

## Architecture Notes
- `ChatViewModel` (453 lines) owns chat state, config selection, conversation CRUD, model fetching, and API requests. All HTTP is done via raw OkHttp + manual JSON string building -- no Retrofit, no generated clients.
- `ChatStreamingState` is a global singleton object that holds streaming conversation state outside the ViewModel lifecycle, using its own `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`.
- `ConfigRepository` persists API configs, active config id, conversations, and per-config active conversation ids in Preferences DataStore `ai_chat_config`. Keys: `configs`, `active_config_id`, `conversations`, `active_conv_<configId>`.
- `SshViewModel` owns SSH server CRUD, key generation/install, terminal sizing, connection state, and terminal output.
- `SshRepository` persists SSH servers and terminal font size in Preferences DataStore `ssh_servers`. Keys: `servers`, `terminal_font_size_sp`.
- SSH private keys are stored as files at `filesDir/ssh_keys/<serverId>`, not in DataStore.
- SSH uses `com.github.mwiede:jsch`. Terminal rendering uses a custom `TerminalEmulator`/`TerminalCell` implementation in `data/`.
- Markdown rendering in chat uses `com.github.jeziellago:compose-markdown`.

## API Integration Quirks
- Provider handling is hard-coded in `ApiConfig.kt` / `Providers` object: only `openai` and `anthropic` are first-class providers.
- OpenAI-compatible: `POST <baseUrl>/chat/completions` with `Authorization: Bearer ...`, `stream: false`.
- Anthropic: `POST <baseUrl>/messages` with `x-api-key`, `anthropic-version: 2023-06-01`, `stream: false`. Requires `maxTokens` in config.
- Model discovery (`ChatViewModel.fetchModels()`) always calls `GET <baseUrl>/models` for both providers. Response parsing tries both `data[].id` and `models[].name` fields.
- No streaming support despite the `ChatStreamingState` name -- responses are fetched in full (`stream: false`), then displayed.

## Key Dependencies
- Kotlin 2.2.10, AGP 9.2.0, Compose BOM 2026.02.01, compileSdk 36, minSdk 24.
- Version catalog: `gradle/libs.versions.toml`.
- JitPack repo required (in `settings.gradle.kts`) for `compose-markdown`.
- `kotlin-serialization` plugin applied in `app/build.gradle.kts`; all data models use `@Serializable` with `kotlinx.serialization.json`.

## Build Quirks
- AGP 9.x `compileSdk` uses the new block syntax: `compileSdk { version = release(36) { minorApiLevel = 1 } }`. Do not rewrite it as the old `compileSdk = 36` integer form.
- `android.injected.testOnly=false` is set in `gradle.properties` to allow release APK installs without `adb install -t`.
- No explicit `kotlinOptions` / `jvmTarget` block; Java 11 compatibility is set via `compileOptions` only.

## Change Guidance
- Prefer small edits inside existing view models and screens; most behavior is wired directly there, not through extra layers.
- **Do not rename DataStore keys or `ssh_keys` paths** -- this orphans existing saved configs, conversations, or private keys on user devices.
- API request JSON is built by manual string concatenation in `ChatViewModel`; any new fields must be escaped via the `jsonString()` helper.
- Adding a new provider requires changes in: `Providers` object, `ChatViewModel.sendMessage()` dispatch, a new `request*()` suspend method, and a new `extract*Text()` parser. See existing `requestOpenAI()`/`requestAnthropic()` and `extractOpenAIText()`/`extractAnthropicText()` as templates.
