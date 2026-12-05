package io.github.kinteshi.nookraide.workbench

import io.github.kinteshi.nookraide.IdeTileService
import io.github.kinteshi.nookraide.notebook.NotebookWidgets
import android.content.ClipData
import io.github.kinteshi.nookraide.BuildConfig
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.kinteshi.nookraide.GuestConnectionService
import io.github.kinteshi.nookraide.ai.AcpAuthMethod
import io.github.kinteshi.nookraide.ai.AcpClient
import io.github.kinteshi.nookraide.ai.AcpEvent
import io.github.kinteshi.nookraide.ai.ChatReference
import io.github.kinteshi.nookraide.ai.COPILOT_LOGIN_COMMAND
import io.github.kinteshi.nookraide.ai.GITHUB_SIGN_IN_COMMAND
import io.github.kinteshi.nookraide.ai.stripAnsi
import io.github.kinteshi.nookraide.ai.ChatAgentKind
import io.github.kinteshi.nookraide.ai.parseSignInLink
import io.github.kinteshi.nookraide.document.ContentResolverFileStore
import io.github.kinteshi.nookraide.document.devicePath
import io.github.kinteshi.nookraide.document.isDevicePath
import io.github.kinteshi.nookraide.document.isGuestPath
import io.github.kinteshi.nookraide.document.DeviceTreeFs
import io.github.kinteshi.nookraide.document.OfflineIndex
import io.github.kinteshi.nookraide.document.globMatches
import io.github.kinteshi.nookraide.document.lineMatcher
import io.github.kinteshi.nookraide.document.CopyState
import io.github.kinteshi.nookraide.document.RoutingVfs
import io.github.kinteshi.nookraide.document.isTreePath
import io.github.kinteshi.nookraide.document.treeDisplayPath
import io.github.kinteshi.nookraide.document.treeRoot
import io.github.kinteshi.nookraide.document.treeRootOf
import io.github.kinteshi.nookraide.document.treeUriOf
import com.aardarch.aardink.core.EditorCommand as AardinkCommand
import io.github.kinteshi.nookraide.ai.parseDeviceCodePrompt
import io.github.kinteshi.nookraide.assets.AssetPackGrammarLoader
import io.github.kinteshi.nookraide.assets.AssetPackInstaller
import io.github.kinteshi.nookraide.editor.snippetVariable
import io.github.kinteshi.nookraide.editor.parseSnippet
import io.github.kinteshi.nookraide.editor.indentSnippetBody
import io.github.kinteshi.nookraide.editor.SnippetContext
import io.github.kinteshi.nookraide.editor.ParsedSnippet
import io.github.kinteshi.nookraide.assets.LANGUAGE_PACKS
import io.github.kinteshi.nookraide.assets.LanguagePack
import io.github.kinteshi.nookraide.assets.languagePackFor
import io.github.kinteshi.nookraide.assets.ImportedTheme
import io.github.kinteshi.nookraide.assets.InstalledAssetPack
import io.github.kinteshi.nookraide.assets.VsCodeThemeImporter
import io.github.kinteshi.nookraide.debug.DapClient
import io.github.kinteshi.nookraide.debug.DebugConsoleLine
import io.github.kinteshi.nookraide.debug.DebugFrame
import io.github.kinteshi.nookraide.debug.appendDebugOutput
import io.github.kinteshi.nookraide.debug.DebugState
import io.github.kinteshi.nookraide.debug.DebugVariable
import io.github.kinteshi.nookraide.debug.dapInitializeArguments
import io.github.kinteshi.nookraide.debug.parseScopes
import io.github.kinteshi.nookraide.debug.parseStackFrames
import io.github.kinteshi.nookraide.debug.parseVariables
import io.github.kinteshi.nookraide.debug.BreakpointOptions
import io.github.kinteshi.nookraide.debug.CURRENT_FILE_CONFIGURATION
import io.github.kinteshi.nookraide.debug.DebugConfiguration
import io.github.kinteshi.nookraide.debug.LAUNCH_JSON_TEMPLATE
import io.github.kinteshi.nookraide.debug.NODE_CURRENT_FILE
import io.github.kinteshi.nookraide.debug.NODE_DEBUG_TYPES
import io.github.kinteshi.nookraide.debug.PYTHON_DEBUG_TYPES
import io.github.kinteshi.nookraide.debug.nodeDebugArguments
import io.github.kinteshi.nookraide.debug.builtInDebugConfigurations
import io.github.kinteshi.nookraide.debug.debugVariables
import io.github.kinteshi.nookraide.debug.inlineDebugValues
import io.github.kinteshi.nookraide.debug.C_CURRENT_FILE
import io.github.kinteshi.nookraide.debug.C_SOURCE_EXTENSIONS
import io.github.kinteshi.nookraide.debug.LLDB_DEBUG_TYPES
import io.github.kinteshi.nookraide.debug.RUST_CARGO_PROJECT
import io.github.kinteshi.nookraide.debug.cBuildCommand
import io.github.kinteshi.nookraide.debug.cargoPackageName
import io.github.kinteshi.nookraide.debug.lldbAdapterSettings
import io.github.kinteshi.nookraide.debug.lldbDebugArguments
import io.github.kinteshi.nookraide.debug.movedBreakpointLine
import io.github.kinteshi.nookraide.debug.parseLaunchConfigurations
import io.github.kinteshi.nookraide.debug.pythonDebugArguments
import io.github.kinteshi.nookraide.debug.resolveDebugVariables
import io.github.kinteshi.nookraide.debug.setBreakpointsArguments
import androidx.compose.runtime.mutableStateMapOf
import io.github.kinteshi.nookraide.document.DocumentRepository
import io.github.kinteshi.nookraide.document.DocumentSession
import io.github.kinteshi.nookraide.document.EncryptedDocumentCache
import io.github.kinteshi.nookraide.document.OpenDocument
import io.github.kinteshi.nookraide.document.PagedDocument
import io.github.kinteshi.nookraide.document.SaveResult
import io.github.kinteshi.nookraide.editor.EditorEvent
import io.github.kinteshi.nookraide.editor.LspPosition
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.kinteshi.nookraide.editor.LspRange
import io.github.kinteshi.nookraide.editor.LspTextEdit
import io.github.kinteshi.nookraide.editor.EditorSurfaceHost
import io.github.kinteshi.nookraide.editor.applyLspTextEdits
import io.github.kinteshi.nookraide.editor.positionToOffset
import io.github.kinteshi.nookraide.editor.endAfterInsert
import io.github.kinteshi.nookraide.language.CopilotClient
import io.github.kinteshi.nookraide.language.CopilotSuggestion
import io.github.kinteshi.nookraide.language.JsonRpcException
import io.github.kinteshi.nookraide.language.LanguageClient
import io.github.kinteshi.nookraide.language.LanguageDiagnostic
import io.github.kinteshi.nookraide.language.SettingsResolver
import io.github.kinteshi.nookraide.editor.EditorConfig
import io.github.kinteshi.nookraide.editor.EditorSelection
import io.github.kinteshi.nookraide.editor.EditorSurface
import io.github.kinteshi.nookraide.editor.LineMarks
import io.github.kinteshi.nookraide.editor.VisibleLines
import io.github.kinteshi.nookraide.editor.editorProblems
import io.github.kinteshi.nookraide.editor.problemLines
import io.github.kinteshi.nookraide.editor.selectionStart
import io.github.kinteshi.nookraide.editor.selectionEnd
import io.github.kinteshi.nookraide.language.lspDocumentUri
import io.github.kinteshi.nookraide.language.untitledPathFor
import io.github.kinteshi.nookraide.editor.saveCleanupEdits
import io.github.kinteshi.nookraide.editor.SaveCleanups
import io.github.kinteshi.nookraide.editor.Indentation
import io.github.kinteshi.nookraide.editor.FoldRange
import io.github.kinteshi.nookraide.editor.indentationFoldingRanges
import io.github.kinteshi.nookraide.editor.convertIndentation
import io.github.kinteshi.nookraide.editor.detectIndentation
import io.github.kinteshi.nookraide.language.signatureContext
import io.github.kinteshi.nookraide.language.parseDocumentHighlights
import io.github.kinteshi.nookraide.language.parseSignatureHelp
import io.github.kinteshi.nookraide.language.SignatureHint
import io.github.kinteshi.nookraide.notebook.CellRun
import io.github.kinteshi.nookraide.notebook.clearTiming
import io.github.kinteshi.nookraide.notebook.formatRunDuration
import io.github.kinteshi.nookraide.notebook.recordTiming
import io.github.kinteshi.nookraide.notebook.CellType
import io.github.kinteshi.nookraide.notebook.KernelClient
import io.github.kinteshi.nookraide.notebook.generatedKernelName
import io.github.kinteshi.nookraide.notebook.NotebookCell
import io.github.kinteshi.nookraide.notebook.NotebookDocument
import io.github.kinteshi.nookraide.transport.AccessCredentials
import io.github.kinteshi.nookraide.transport.ConnectionProfileStore
import io.github.kinteshi.nookraide.transport.ConnectionProfile
import io.github.kinteshi.nookraide.transport.FileEntry
import io.github.kinteshi.nookraide.transport.GuestPort
import io.github.kinteshi.nookraide.transport.GuestVfsClient
import io.github.kinteshi.nookraide.transport.GuestVfsException
import io.github.kinteshi.nookraide.transport.GuestRejectedException
import io.github.kinteshi.nookraide.transport.KeystoreSecretCipher
import io.github.kinteshi.nookraide.transport.ProfileRoute
import io.github.kinteshi.nookraide.transport.RoutePreference
import io.github.kinteshi.nookraide.transport.accessHeaders
import io.github.kinteshi.nookraide.transport.GitEvent
import io.github.kinteshi.nookraide.transport.GitFileStatus
import io.github.kinteshi.nookraide.transport.GitOperation
import io.github.kinteshi.nookraide.transport.GitCommit
import io.github.kinteshi.nookraide.transport.StashOperation
import io.github.kinteshi.nookraide.transport.GitResult
import io.github.kinteshi.nookraide.transport.GitStatusEntry
import io.github.kinteshi.nookraide.transport.GuestStats
import io.github.kinteshi.nookraide.transport.PtyEvent
import io.github.kinteshi.nookraide.transport.parseConnectionString
import io.github.kinteshi.nookraide.transport.SearchQuery
import io.github.kinteshi.nookraide.transport.SearchEvent
import io.github.kinteshi.nookraide.transport.SharedPreferencesKeyValueStore
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.connectbot.terminal.TerminalEmulatorFactory
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt
import java.util.concurrent.CompletableFuture
import android.view.HapticFeedbackConstants
import java.util.concurrent.CompletionException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** How long a status bar message stays. */
private const val STATUS_SECONDS = 10L
/** The key of a .py file's Interactive window in the notebooks map (also its title). */
private const val INTERACTIVE_SUFFIX = " · Interactive"
/** A run's source in the Interactive window: the .py file and its first line, in the cell's metadata. */
private const val INTERACTIVE_ORIGIN = "avf_interactive"
/** Next edit suggestions wait at least this long after typing stops. */
private const val NEXT_EDIT_DELAY_MS = 600L
/** Deleted notebook cells kept for Undo, per notebook. */
private const val DELETED_CELLS_KEPT = 20
/** Recently opened workspace folders, newest first. */
private const val RECENT_WORKSPACES_KEY = "recent-workspaces"
private const val OFFLINE_BY_CHOICE_KEY = "offline-workspace-by-choice"
private const val GUEST_STOPPED_AT_KEY = "guest-stopped-at"
private const val RECENT_WORKSPACES_LIMIT = 10
/** Untitled (scratch:) files open at the last stop; their text is in the document cache. */
private const val SESSION_UNTITLED_KEY = "session-untitled"
/** Device files open at the last stop, read again through their content URI. */
private const val SESSION_DEVICE_KEY = "session-device"
private const val KEYBINDINGS_KEY = "user-keybindings"
/** Terminals the guest keeps running: their names and profiles, by session id (the guest knows only their folder). */
private const val TERMINALS_KEY = "terminal-sessions"
private const val KERNEL_PYTHONS_KEY = "kernel-pythons"
/** Built-in terminal profiles whose program is a Debian package of the same name. */
private val INSTALLABLE_SHELLS = setOf("zsh", "fish", "tmux")
private const val LANGUAGES_DECLINED_KEY = "languages-declined"
private const val ONBOARDING_DONE_KEY = "onboarding-done"
/** Built-in language packs are 10-60 KB; anything far bigger isn't one. */
private const val MAX_LANGUAGE_PACK_BYTES = 4 * 1024 * 1024
private val languagePackHttp by lazy { okhttp3.OkHttpClient() }
/** Rows the data viewer asks the kernel for. */
private const val DATA_VIEWER_ROWS = DATA_VIEWER_PAGE
/** The native daemon's default port; hidden in Ports with the connection's own. */
private const val DAEMON_PORT = 19870
/** Commands whose ports are the app's own plumbing (kernels, the Jupyter bridge, the daemon). */
private val INTERNAL_COMMANDS = listOf("ipykernel", "nookra-daemon", "quirecode-daemon", "avf-native-daemon", "avf-jupyter-bridge", "jupyter-bridge")
/** Two taps on the same file this close together keep its preview tab. */
private const val DOUBLE_TAP_MS = 500L
/** Files shared into the workspace are read into memory first; larger ones are refused. */
private const val MAX_SHARED_FILE_BYTES = 256L * 1024 * 1024
/** Sharing copies into the app's cache first: past this, saving to the device is the way (group 9). */
private const val MAX_TRANSFER_SHARE_BYTES = 512L * 1024 * 1024
/** More separate files than this are shared as one zip. */
private const val MAX_SHARED_FILES = 20
/** Reference counts asked for per file at most (one request each when the server has no code lens). */
private const val MAX_CODE_LENSES = 200
/** Symbol kinds that get a reference count: class, method, constructor, enum, interface, function, struct. */
private val CODE_LENS_KINDS = setOf(5, 6, 9, 10, 11, 12, 23)
/** How long Undo stays offered after an Explorer delete or move; the daemon keeps a deleted entry 10 s. */
private const val UNDO_WINDOW_MS = 9_500L
/** A finished action's buzz (CONFIRM since Android 11). */
internal val HAPTIC_CONFIRM = HapticFeedbackConstants.CONFIRM

private val IME_BYPASS_KEYS = setOf(
    AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
    AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT, AndroidKeyEvent.KEYCODE_DPAD_UP, AndroidKeyEvent.KEYCODE_DPAD_DOWN,
    AndroidKeyEvent.KEYCODE_MOVE_HOME, AndroidKeyEvent.KEYCODE_MOVE_END, AndroidKeyEvent.KEYCODE_PAGE_UP, AndroidKeyEvent.KEYCODE_PAGE_DOWN,
)
private val KEYBINDINGS_TEMPLATE = """
    // Keyboard shortcuts, in VS Code's keybindings.json format. A command starting with "-"
    // removes that default shortcut. "when" clauses are kept but not evaluated here.
    [
    ]
""".trimIndent()
/**
 * The tabs a session saves: the open ones, and restored ones not open yet ([waiting]: loading, or waiting for the guest),
 * each restored tab at its old place ([order]), new tabs after them.
 */
internal fun sessionTabs(loaded: List<String>, waiting: List<String>, order: Map<String, Int>): List<String> =
    if (waiting.isEmpty()) loaded
    else (loaded + waiting).withIndex().sortedWith(compareBy({ order[it.value] ?: Int.MAX_VALUE }, { it.index })).map { it.value }

/** Per folder, the guest files this device has a copy of (the document cache), for Explorer offline. */
private const val OFFLINE_FILES_PREFIX = "offline-files:"
private const val OFFLINE_FILES_LIMIT = 200
/** Keeping a folder offline (G29 b): files kept up to this size each, this many, and this much in all. */
private const val MAX_OFFLINE_FILE_BYTES = 2L * 1024 * 1024
private const val MAX_OFFLINE_FILES = 5_000
private const val MAX_OFFLINE_TOTAL_BYTES = 256L * 1024 * 1024

/** Copilot starts again after 3, 6 and 12 s when its server fails to start. */
private const val COPILOT_START_RETRIES = 3

/** Languages an untitled file can take, with the extension that gives it that language. */
val UNTITLED_LANGUAGES = linkedMapOf(
    "Plain text" to "",
    "Python" to "py",
    "TypeScript" to "ts",
    "JavaScript" to "js",
    "TSX" to "tsx",
    "JSX" to "jsx",
)
private const val MAX_IMPORTED_THEME_BYTES = 8 * 1024 * 1024
/** A workspace `.code-snippets` file larger than this is skipped. */
private const val MAX_SNIPPET_FILE_BYTES = 1024 * 1024
private const val MAX_OUTPUT_LINES = 500
/** Longest wait between reconnect attempts while the app is in front. */
private const val FOREGROUND_RECONNECT_CAP_S = 10L
/** How long after a reattach the replayed output may still make the emulator answer old queries. */
private const val TERMINAL_REPLAY_WINDOW_MS = 3000L
private const val MAX_QUICK_OPEN_FILES = 20_000
/** Chat options remembered across sessions; approvals ("permissions") never are. */
private val rememberedChatCategories = setOf("model", "mode")
private const val LINUX_TERMINAL_PACKAGE = "com.android.virtualization.terminal"
private const val TAILSCALE_PACKAGE = "com.tailscale.ipn"
private val skippedDirectories = setOf(
    ".git", "node_modules", "__pycache__", ".venv", "venv", ".mypy_cache", ".ruff_cache", ".pytest_cache",
    ".ipynb_checkpoints", "dist", "build", "target", ".gradle", ".idea", ".tox",
    // A home folder opened as the workspace: environments, not the user's files.
    "miniconda3", "miniforge3", "anaconda3", "mambaforge", "micromamba",
)

/** Hidden folders Quick Open still walks (project configuration, not caches). */
private val walkedHiddenDirectories = setOf(".github", ".vscode", ".devcontainer")

private fun walksIntoForQuickOpen(name: String): Boolean =
    name !in skippedDirectories && (!name.startsWith('.') || name in walkedHiddenDirectories)

/**
 * All workbench state and behaviour. Composables only read this state and call its methods,
 * so callbacks never capture a stale composition and the UI functions stay small.
 * Everything here runs on the main thread; background completions re-enter through [post].
 */
class WorkbenchController(private val context: Context) {
    val vfs = GuestVfsClient()
    val languageClients = mapOf(
        "python" to LanguageClient(vfs),
        "python-format" to LanguageClient(vfs),
        "typescript" to LanguageClient(vfs),
    ) + OtherLanguageServer.entries.associate { it.id to LanguageClient(vfs) }
    private val appVersion =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"
    val copilot = CopilotClient(vfs, appVersion)
    /** The Chat view's agent; switching agents ([selectChatAgent]) replaces it. */
    var chatAgent = AcpClient(vfs)
        private set
    private val defaultSettings =
        JsonParser.parseString("""{"editor":{"fontSize":14,"tabSize":4,"insertSpaces":true}}""").asJsonObject.also { defaults ->
            JsonParser.parseString(DevBuild.defaultSettings).asJsonObject.entrySet().forEach { (key, value) -> defaults.add(key, value) }
        }
    private val preferences = context.getSharedPreferences("native-ide-settings", Context.MODE_PRIVATE)
    private val cache = EncryptedDocumentCache(context)
    /** The guest's files and device folders' (G29), each call sent where its path lives. */
    val files = RoutingVfs(
        vfs,
        DeviceTreeFs(context.contentResolver, Executors.newFixedThreadPool(2)),
        OfflineIndex(java.io.File(context.filesDir, "offline-folders")),
    )
    val repository = DocumentRepository(
        files,
        cache,
        ContentResolverFileStore(context),
        ::cacheScopeForPath,
        { profileStore.legacyCacheOwnerId(profileId) },
    )
    val editorHost = EditorSurfaceHost()
    private val io = Executors.newSingleThreadExecutor()
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val setiIcons by lazy { FileIconTheme.load(context) }

    private val assetPacksDirectory get() = File(context.filesDir, "asset-packs")

    /** Icon themes to choose from: Seti, plain, and those imported VSIX packs contribute. */
    var iconThemeChoices by mutableStateOf(emptyList<IconThemeChoice>())
        private set

    fun refreshIconThemeChoices() {
        io.execute {
            val installed = FileIconTheme.installed(assetPacksDirectory)
            post { iconThemeChoices = installed }
        }
    }

    /** An imported icon theme once loaded (off the main thread): its id and the theme, null if it failed. */
    private var importedIconTheme by mutableStateOf<Pair<String, FileIconTheme?>?>(null)
    private var iconThemeLoading: String? = null

    /** The file icon theme shown (`workbench.iconTheme`), or null for the plain icons. */
    val fileIconTheme: FileIconTheme?
        get() = when (val id = settings.iconTheme) {
            "none" -> null
            FileIconTheme.SETI -> setiIcons
            else -> {
                val loaded = importedIconTheme
                if (loaded?.first == id) {
                    loaded.second ?: setiIcons
                } else {
                    if (iconThemeLoading != id) {
                        iconThemeLoading = id
                        io.execute {
                            val theme = FileIconTheme.loadInstalled(assetPacksDirectory, id)
                            post {
                                iconThemeLoading = null
                                importedIconTheme = id to theme
                                if (theme == null) status = "Icon theme $id could not be loaded; showing Seti"
                            }
                        }
                    }
                    setiIcons
                }
            }
        }

    /** The workbench's view, set while it is shown, for haptic feedback. */
    var hapticView: android.view.View? = null

    /** A short buzz (`avf.haptics`): breakpoints, latched modifier keys, a drag picked up or dropped, Undo offered. */
    fun haptic(kind: Int = HapticFeedbackConstants.CLOCK_TICK) {
        if (settings.haptics) hapticView?.performHapticFeedback(kind)
    }
    private val profileStore = ConnectionProfileStore(SharedPreferencesKeyValueStore(context), KeystoreSecretCipher())
    /** The user's `keybindings.json` (kept on this device, like user settings), as parsed. */
    var keybindingRules by mutableStateOf(
        runCatching { parseKeybindings(preferences.getString(KEYBINDINGS_KEY, "").orEmpty()).rules }.getOrDefault(emptyList()),
    )
        private set
    private var editorDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.editor, keybindingRules))
    /** The editor's keys in a Python file with `# %%` cells: Ctrl+Enter and Shift+Enter run them. */
    private var cellEditorDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.interactive + EditorCommands.editor, keybindingRules))
    private var globalDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.global, keybindingRules))
    private fun notebookDispatcherFor(rules: List<KeybindingRule>) = EditorKeybindingDispatcher(
        applyKeybindings(
            EditorCommands.global +
                EditorCommands.notebook +
                EditorCommands.notebookFind +
                EditorCommands.copilot.filter { it.id == "editor.action.inlineSuggest.acceptNextWord" },
            rules,
        ),
    )

    private var notebookDispatcher = notebookDispatcherFor(keybindingRules)
    private var terminalDispatcher =
        EditorKeybindingDispatcher(applyKeybindings(EditorCommands.terminal + EditorCommands.global, keybindingRules))
    private val consumedKeyDowns = mutableSetOf<Int>()
    private var lastHandledKey: Pair<Long, Int>? = null
    private val scheduledDraftWrites = mutableMapOf<String, ScheduledFuture<*>>()
    private val scheduledOutlineRefreshes = mutableMapOf<String, ScheduledFuture<*>>()
    private var semanticViewport: VisibleLines? = null
    private var semanticRequest: Any? = null
    private var semanticRefreshPending = false
    private val semanticRefresh = Runnable { requestSemanticTokens() }
    private var scheduledServerStop: ScheduledFuture<*>? = null
    private var scheduledChatStop: ScheduledFuture<*>? = null
    private var scheduledAutoSave: ScheduledFuture<*>? = null
    private var scheduledEditRefresh: ScheduledFuture<*>? = null
    private val diagnosticsByClient = mutableMapOf<LanguageClient, MutableMap<String, List<LanguageDiagnostic>>>()

    // Status and output log -------------------------------------------------------------------
    private var statusText by mutableStateOf("Guest disconnected")
    private var statusClear: ScheduledFuture<*>? = null
    /**
     * The status bar's message. Like VS Code's status messages it goes after a few seconds; the
     * Output panel (a tap on the status bar) keeps every one.
     */
    var status: String
        get() = statusText
        set(value) {
            statusText = value
            outputLog.add(value)
            while (outputLog.size > MAX_OUTPUT_LINES) outputLog.removeAt(0)
            statusClear?.cancel(false)
            // After dispose() the timer refuses work; the message just stays then.
            statusClear = runCatching {
                timer.schedule({ post { if (statusText == value) statusText = "" } }, STATUS_SECONDS, TimeUnit.SECONDS)
            }.getOrNull()
        }
    val outputLog = mutableStateListOf<String>()

    // Connection --------------------------------------------------------------------------------
    private var connectedState by mutableStateOf(false)
    @Volatile private var connectedProfileId: String? = null
    var connected: Boolean
        get() = connectedState
        private set(value) {
            connectedState = value
            IdeTileService.update(context, value)
        }
    var busy by mutableStateOf(false)
        private set
    private var keepAliveError: String? = null
    var endpoint by mutableStateOf("")
    var token by mutableStateOf("")
    var profiles by mutableStateOf(profileStore.profiles())
        private set
    private val profileAutoConnect: Boolean
        get() = profiles.firstOrNull { it.id == profileId }?.autoConnect ?: true
    var profileId by mutableStateOf<String?>(null)
    var profileName by mutableStateOf("")
    /** The selected profile's pinned certificate (remote hosts paired with a connection string). */
    private var profileFingerprint: String? = null
    /** Remaining routes for the current profile to try if the active route fails (G37). */
    private var pendingRouteAttempts: List<ProfileRoute> = emptyList()
    /** Route currently connected or being tried (G37). */
    var activeRouteEndpoint by mutableStateOf("")
        private set
    /** Shown above the editor when the last connection attempt failed; null when connected. */
    var guestProblem by mutableStateOf<String?>(null)
        private set
    var setupCommand by mutableStateOf<String?>(null)
        private set
    var setupError by mutableStateOf<String?>(null)
        private set
    var pairingError by mutableStateOf<String?>(null)
        private set
    private var autoConnecting = false
    private var autoConnectFallbacks = emptyList<ConnectionProfile>()
    private var sessionRestored = false
    /** Set by the UI: asks Android for notification permission, then calls [connectGuest]. */
    var requestNotificationPermission: (() -> Unit)? = null

    // Files and documents ---------------------------------------------------------------------
    var roots by mutableStateOf(emptyList<String>())
        private set
    var workspaceRoot by mutableStateOf<String?>(null)
        private set
    var currentDirectory by mutableStateOf("")
        private set
    var entries by mutableStateOf(emptyList<FileEntry>())
        private set
    /** Explorer folders open in place (tree view), and the children loaded for each. */
    val expandedFolders = mutableStateListOf<String>()
    val folderChildren = mutableStateMapOf<String, List<FileEntry>>()
    val documents = mutableStateListOf<DocumentSession>()
    /** Folders opened before, newest first (VS Code's Open Recent). */
    var recentWorkspaces by mutableStateOf(emptyList<RecentWorkspace>())
        private set
    /** The workspace whose tabs [persistSession] records; set as soon as one is chosen. */
    private var sessionWorkspace: String? = null
    /** The guest that owns [sessionWorkspace]; device folders have no connection scope. */
    private var sessionConnectionId: String? = null
    /** A kept guest folder was opened locally by choice, rather than left open by a lost connection. */
    private var offlineWorkspaceByChoice by mutableStateOf(false)
    /** Set when the user opened Linux Terminal from our offline UI, so returning checks once for the booted guest. */
    private var waitingForLinuxTerminal = false
    /** Set while switching: closing the old tabs must not overwrite their saved session. */
    private var switchingWorkspace = false
    private var pendingRecentWorkspace: RecentWorkspace? = null
    /** Set on pairing or explicit host switch so the user intentionally picks a folder once connected. */
    private var askFolderOnConnect = false

    private val closedDocuments = mutableListOf<DocumentSession>()
    private var activePathState by mutableStateOf<String?>(null)
    var activePath: String?
        get() = activePathState
        set(value) {
            val previous = activePathState
            activePathState = value
            if (previous != value) resetSemanticRefresh()
            // files.autoSave onFocusChange: switching tabs saves the one left behind (text or notebook).
            if (previous != null && previous != value && settings.autoSave == AutoSaveMode.OnFocusChange) {
                post { autoSave(previous) }
            }
        }
    var pagedDocument by mutableStateOf<PagedDocument?>(null)
        private set
    /** Bumped when dirty/structural file state changes; avoid per-keystroke bumps so typing stays off UI recomposition. */
    var documentRevision by mutableIntStateOf(0)
        private set
    /** Bumped after typing settles (180 ms debounce) for full-text decorations and Markdown/SVG previews. */
    var editRevision by mutableIntStateOf(0)
        private set
    /** Bumped when status-bar document metadata (encoding, line ending, indentation) changes. */
    var documentMetaRevision by mutableIntStateOf(0)
        private set
    val notebooks = mutableMapOf<String, NotebookSession>()
    val activeDocument: DocumentSession? get() = documents.firstOrNull { it.path == activePath }
    val activeNotebook: NotebookSession? get() = activePath?.let(notebooks::get)

    var quickOpenIndex by mutableStateOf(emptyList<FileEntry>())
        private set
    var quickOpenIndexing by mutableStateOf(false)
    /** The folder has more files than the index holds. */
    var quickOpenTruncated by mutableStateOf(false)
    var remoteQuickOpenFiles by mutableStateOf(emptyList<FileEntry>())
        private set
    var quickOpenRemoteSearching by mutableStateOf(false)
        private set
    var remoteQuickOpenQuery by mutableStateOf("")
        private set
    private var quickOpenWalk: QuickOpenWalk? = null
    private var quickOpenWalkRoot: String? = null
    private var quickOpenIndexPartial = false
    private var scheduledFindFiles: java.util.concurrent.ScheduledFuture<*>? = null
    private var activeFindFiles: Long? = null
    private var findFilesGeneration = 0
    /** The last query's files, whose matching a redraw shouldn't repeat over a large index. */
    private var quickOpenFilesCache: Triple<String, List<FileEntry>, List<QuickOpenItem>>? = null
        private set

    val canSearchAllFilesRemotely: Boolean
        get() {
            val root = workspaceRoot ?: return false
            return quickOpenTruncated &&
                !isTreePath(root) &&
                !files.servesOffline(root) &&
                files.isConnected(root) &&
                vfs.findsFilesRemotely
        }

    // Language intelligence ---------------------------------------------------------------------
    val diagnostics = mutableStateListOf<LanguageDiagnostic>()
    var languageServerIssues by mutableStateOf(emptyList<LanguageServerIssue>())
        private set
    var outlineSymbols by mutableStateOf(emptyList<OutlineSymbol>())
        private set
    var referenceLocations by mutableStateOf(emptyList<LanguageLocation>())
        private set
    /** The open text editor, whichever engine draws it; null while none is shown. */
    var editorSurface by mutableStateOf<EditorSurface?>(null)
        private set
    private var pendingNavigation: EditorNavigationTarget? = null
    /** Copilot's next edit suggestion for a file: a change anywhere in it, drawn over the editor. */
    var nextEdit by mutableStateOf<Pair<String, io.github.kinteshi.nookraide.language.CopilotNextEdit>?>(null)
        private set
    private var scheduledNextEdit: ScheduledFuture<*>? = null
    /** The guest's Copilot server answered that it has no next edits; asked again after a restart. */
    private var nextEditsUnsupported = false
    var cursorPosition by mutableStateOf<LspPosition?>(null)
    private val cursorHistory = ArrayDeque<Pair<String, LspPosition?>>()
    private var restoringCursor = false
        private set
    /** Bumped when the editor scrolls so the inline suggestion follows the cursor. */
    var editorViewportTick by mutableIntStateOf(0)
        private set

    // Settings --------------------------------------------------------------------------------
    var userSettings by mutableStateOf(
        runCatching { JsonParser.parseString(preferences.getString("user-settings", "{}")).asJsonObject }
            .getOrDefault(JsonObject()),
    )
        private set
    private var workspaceSettings by mutableStateOf(JsonObject())
    val settings by derivedStateOf {
        WorkbenchSettings.from(SettingsResolver.merge(defaultSettings, userSettings, workspaceSettings))
    }
    var copilotEnabled by mutableStateOf(preferences.getBoolean("copilot-enabled", false))
        private set
    var copilotStatus by mutableStateOf(if (copilotEnabled) "Disconnected" else "Off")
        private set
    /** Last `didChangeStatus` kind; anything but Normal/InProgress means the user has to act. */
    private var copilotStatusKind by mutableStateOf<String?>(null)

    // Layout ----------------------------------------------------------------------------------
    // The views shown come back on the next launch, as VS Code restores its layout
    // (`avf.session.restore` off starts from the defaults).
    private val restoreLayout = settings.restoreSession
    private val sidebarState = mutableStateOf(
        if (restoreLayout) layoutValue("layout-sidebar", SidebarView.Explorer.name).let { name -> SidebarView.entries.firstOrNull { it.name == name } } else SidebarView.Explorer,
    )
    var sidebar: SidebarView?
        get() = sidebarState.value
        set(value) {
            sidebarState.value = value
            saveLayout("layout-sidebar", value?.name.orEmpty())
        }
    private val panelVisibleState = mutableStateOf(restoreLayout && layoutValue("layout-panel", "") == "shown")
    var panelVisible: Boolean
        get() = panelVisibleState.value
        set(value) {
            panelVisibleState.value = value
            // Opened while typing: it shows, keyboard or not, until the keyboard goes down (G23).
            if (value) panelShownWhileTyping = keyboardUp
            saveLayout("layout-panel", if (value) "shown" else "")
        }

    /** The on-screen keyboard is up, a real one rather than a hardware keyboard's suggestion strip (G23). */
    var keyboardUp by mutableStateOf(false)
        private set
    private var panelShownWhileTyping by mutableStateOf(false)

    /**
     * The panel steps aside while the on-screen keyboard is up and the editor or a notebook has the focus
     * (`avf.panel.hideWhileTyping`, G23): with both, the text being typed was left a few lines.
     */
    val panelMakingRoom: Boolean
        get() = panelVisible && keyboardUp && settings.panelHideWhileTyping && !panelShownWhileTyping &&
            (focusArea == FocusArea.Editor || focusArea == FocusArea.Notebook)

    /** The panel is on screen: open, and not stepping aside for the keyboard. */
    val panelShown: Boolean get() = panelVisible && !panelMakingRoom

    fun onKeyboard(up: Boolean) {
        keyboardUp = up
        if (!up) panelShownWhileTyping = false
    }
    private val panelTabState = mutableStateOf(
        // Docs has nothing to show after a restart.
        PanelTab.entries.firstOrNull { restoreLayout && it != PanelTab.Docs && it.name == layoutValue("layout-panel-tab", "") } ?: PanelTab.Terminal,
    )
    var panelTab: PanelTab
        get() = panelTabState.value
        set(value) {
            panelTabState.value = value
            saveLayout("layout-panel-tab", value.name)
        }
    private val chatVisibleState = mutableStateOf(restoreLayout && layoutValue("layout-chat", "") == "shown")
    var chatVisible: Boolean
        get() = chatVisibleState.value
        set(value) {
            chatVisibleState.value = value
            saveLayout("layout-chat", if (value) "shown" else "")
        }
    /** Pane sizes in dp, kept while the pane is closed and across starts; null until dragged (the layout's default). */
    var panelHeight by mutableStateOf(layoutValue("layout-panel-height", "").toFloatOrNull())
    var sidebarWidth by mutableStateOf(layoutValue("layout-sidebar-width", "").toFloatOrNull())
    var chatWidth by mutableStateOf(layoutValue("layout-chat-width", "").toFloatOrNull())

    /** A drag ended: the pane sizes last until the next one. */
    fun savePaneSizes() {
        panelHeight?.let { saveLayout("layout-panel-height", it.toString()) }
        sidebarWidth?.let { saveLayout("layout-sidebar-width", it.toString()) }
        chatWidth?.let { saveLayout("layout-chat-width", it.toString()) }
    }

    /** Back to the layout's default sizes. */
    fun resetPaneSizes() {
        panelHeight = null
        sidebarWidth = null
        chatWidth = null
        preferences.edit().remove("layout-panel-height").remove("layout-sidebar-width").remove("layout-chat-width").apply()
    }

    /** What's typed in the chat box; it stays when the chat closes. */
    var chatDraft by mutableStateOf("")
    var settingsVisible by mutableStateOf(false)
    var compactDestination by mutableStateOf(CompactDestination.Editor)
    private var focusAreaState by mutableStateOf(FocusArea.Other)
    var focusArea: FocusArea
        get() = focusAreaState
        set(value) {
            val left = focusAreaState in setOf(FocusArea.Editor, FocusArea.Notebook) && value != focusAreaState
            focusAreaState = value
            // files.autoSave onFocusChange: leaving the editor (a panel, the sidebar) saves it.
            if (left && settings.autoSave == AutoSaveMode.OnFocusChange) activePath?.let(::autoSave)
        }

    // Dialogs ---------------------------------------------------------------------------------
    var dialog by mutableStateOf<WorkbenchDialog?>(null)
    var commandFilter by mutableStateOf("")
    var quickOpenFilter by mutableStateOf("")
    var findQuery by mutableStateOf("")
    var replaceQuery by mutableStateOf("")
    var gotoLine by mutableStateOf("")
    var renameValue by mutableStateOf("")
    var settingsDraft by mutableStateOf("")
    /** Set by the UI to open the system file picker for a VSIX ("vsix") or theme JSON ("theme"). */
    var pickAssetPack: ((String) -> Unit)? = null

    // Chat ------------------------------------------------------------------------------------
    val chatEntries = mutableStateListOf<ChatEntry>()
    var chatBusy by mutableStateOf(false)
        private set
    /** Whether the chat agent runs in the guest (its Stop button); the client itself isn't observable. */
    var chatAgentRunning by mutableStateOf(false)
        private set
    var chatAuthMethods by mutableStateOf(emptyList<AcpAuthMethod>())
    /** Which agent [chatAgent] is (`avf.chat.agent`). */
    var chatAgentKind by mutableStateOf(ChatAgentKind.Copilot)
        private set
    /** The agent turned a message down for want of a sign-in; the pane offers one. */
    var chatSignInNeeded by mutableStateOf(false)
    /** Files and excerpts attached to the next chat message. */
    val chatAttachments = mutableStateListOf<ChatReference>()
    /** When set, Quick Open attaches the picked file to chat instead of opening it. */
    var quickOpenAttachesToChat by mutableStateOf(false)
    private var chatLoginTerminal: UUID? = null
        private set

    // Terminals -------------------------------------------------------------------------------
    val terminals = mutableStateListOf<TerminalSession>()
    var activeTerminalId by mutableStateOf<UUID?>(null)
    val activeTerminal: TerminalSession? get() = terminals.firstOrNull { it.id == activeTerminalId }

    private val editorSubscription = editorHost.observe(::onEditorEvent)

    init {
        // Untitled files come back with their text (VS Code's hot exit); saved files reopen once a
        // workspace connects (restoreSession). Nothing opens by default: the empty editor offers
        // folders and files.
        // Installed grammar packs: which files have colours, before any editor opens.
        AssetPackGrammarLoader.loadInstalledOnce(context)
        profileStore.legacyCacheOwnerId(profiles.firstOrNull { it.autoConnect }?.id ?: profiles.firstOrNull()?.id)
        recentWorkspaces = loadRecentWorkspaces()
        offlineWorkspaceByChoice = preferences.getBoolean(OFFLINE_BY_CHOICE_KEY, false)
        refreshLauncherShortcuts()
        restoreUntitledFiles()
        if (settings.chatAgent != ChatAgentKind.Copilot) {
            chatAgent = AcpClient(vfs, settings.chatAgent.tool)
            chatAgentKind = settings.chatAgent
        }
        // Keep the last workspace and its owning connection as primary (G39).
        val plan = planStartupConnection(
            profiles = profiles,
            lastUsedProfileId = profileStore.lastUsedId(),
            lastWorkspace = recentWorkspaces.firstOrNull(),
            offlineByChoice = offlineWorkspaceByChoice,
            autoConnectSetting = settings.autoConnect,
            offlineWorkspaceSetting = settings.offlineWorkspace,
        )
        val initialProfile = profiles.firstOrNull { it.id == plan.selectedProfileId } ?: profiles.firstOrNull()
        initialProfile?.let(::selectProfile)
        files.offline?.migrateLegacyScope(profileStore.legacyCacheOwnerId(initialProfile?.id))
        preferences.getString("grammar-load-errors", null)
            ?.takeIf(String::isNotBlank)?.let { status = "Asset-pack grammar load failed: $it" }
        bindListeners()
        // Once the controller is built: restoring a session touches state declared below this block (pinned tabs),
        // which is still null here. Starting offline, with no connection to retry, crashed the app on launch.
        mainHandler.post {
            plan.openDeviceWorkspace
                ?.takeIf(files.device::hasAccess)
                ?.let(::openWorkspace)
                ?: plan.openOfflineGuestWorkspace?.let { recent ->
                    openOfflineWorkspace(recent.path, recent.connectionId, byChoice = offlineWorkspaceByChoice)
                }
            if (plan.connectProfileId != null && endpoint.isNotBlank() && token.isNotBlank()) {
                autoConnecting = true
                autoConnectFallbacks = plan.fallbackProfileIds.mapNotNull { id -> profiles.firstOrNull { it.id == id } }
                connectGuest()
            }
        }
    }

    fun post(action: () -> Unit) {
        mainHandler.post(action)
    }

    private fun bindListeners() {
        vfs.portListener = { port, open -> post { onGuestPort(port, open) } }
        vfs.connectionStateListener = { isConnected, failure ->
            post {
                connected = isConnected
                if (!isConnected) connectedProfileId = null
                // The daemon lists its open ports again after each handshake.
                guestPorts.clear()
                portsConnectedAt = android.os.SystemClock.uptimeMillis()
                if (!isConnected) {
                    languageClients.values.forEach(LanguageClient::onDisconnected)
                    copilot.language.onDisconnected()
                    notebookMirrors.clear()
                    cellMirrors.clear()
                    notebookServer.onDisconnected()
                    notebooks.values.forEach { session ->
                        session.cellSuggestion = null
                        session.kernel.onDisconnected()
                        session.kernelState = "Disconnected"
                        session.kernelName = null
                        session.busy = false
                        session.widgets.clearLive()
                        val now = System.currentTimeMillis()
                        session.notebook.cells.forEach { cell ->
                            if (cell.running) cell.lastRun = CellRun(failed = true, millis = cell.runStartedAt?.let { now - it }, finishedAt = now)
                            cell.running = false
                            cell.queued = false
                            cell.runStartedAt = null
                        }
                        session.executing.clear()
                    }
                    chatAgent.onDisconnected()
                    chatBusy = false
                    copilotStatus = if (copilotEnabled) "Disconnected" else "Off"
                    debugger.detach(IOException("Connection lost"))
                    childDebugger?.detach(IOException("Connection lost"))
                    if (debugState != DebugState.Idle) endDebugSession("Debug session ended: connection lost")
                }
                if (!isConnected && !busy) {
                    GuestConnectionService.stop(context)
                    if (!failure.isNullOrBlank()) status = "Guest disconnected: $failure"
                }
                // Connected, then gone: the guest stopped or its daemon did. Try one quick reconnect for brief hiccups,
                // unless the user switched connections or chose to work offline (G39).
                if (wasConnected && !isConnected) {
                    if (replacingConnection || offlineWorkspaceByChoice) {
                        replacingConnection = false
                    } else {
                        updateGuestStoppedAt(System.currentTimeMillis())
                        if (!busy) {
                            reconnectAttempt = 0
                            scheduleReconnect()
                        }
                    }
                }
                wasConnected = isConnected
            }
        }
        languageClients.values.forEach(::bindLanguageClient)
        copilot.language.messageListener = { message -> post { status = message } }
        copilot.language.showDocumentHandler = { uri -> openExternal(uri) }
        copilot.statusListener = { copilotState ->
            post {
                copilotStatus = copilotState.message.ifEmpty { copilotState.kind }
                copilotStatusKind = copilotState.kind
                onCopilotSignInState(copilotState)
                if (copilotState.kind == "Error" || copilotState.kind == "Warning") {
                    status = "Copilot: ${copilotState.message.ifEmpty { copilotState.kind }}"
                } else if (copilotState.kind == "Normal" && dialog is WorkbenchDialog.CopilotSignInCode) {
                    dialog = null
                    status = "Copilot signed in"
                    enableCopilot(true)
                }
            }
        }
        bindChatAgent()
    }

    /** A language server's problems, messages and progress reach the workbench. */
    private fun bindLanguageClient(client: LanguageClient) {
        client.diagnosticsListener = { uri, updates ->
            lspLog { "diagnostics $uri: ${updates.size}" }
            post {
                // A notebook's cells, mirrored as one file: their problems go to the cells.
                cellMirrorNotebook(uri)?.let { notebook ->
                    showCellProblems(notebook, updates)
                    return@post
                }
                diagnosticsByClient.getOrPut(client) { mutableMapOf() }[uri] = updates
                diagnostics.clear()
                diagnostics.addAll(diagnosticsByClient.values.flatMap { it.values.flatten() })
                refreshEditorProblems()
            }
        }
        client.messageListener = { message -> post { status = message } }
        client.progressListener = { token, value -> post { onServerProgress(client, token, value) } }
        client.inlayHintRefreshListener = {
            post {
                languageFeaturesRevision++
            }
        }
        client.semanticTokensRefreshListener = {
            post {
                if (activePath?.let(::languageClientFor) === client) scheduleSemanticRefresh()
            }
        }
    }

    private fun bindChatAgent() {
        val agent = chatAgent
        // A silent resume replays the conversation the pane already shows; drop that replay.
        agent.eventListener = { event -> if (!suppressChatReplay) post { appendChat(event) } }
        agent.configListener = { options -> post { if (agent === chatAgent) chatConfigOptions = options } }
        agent.runningListener = { running -> post { if (agent === chatAgent) chatAgentRunning = running } }
        agent.exitListener = { message ->
            post {
                if (agent === chatAgent) {
                    chatBusy = false
                    chatEntries.add(ChatEntry.Notice(message))
                }
            }
        }
    }

    fun dispose() {
        stopStatsPolling()
        resetSemanticRefresh()
        transferCancelled.set(true)
        transfers.shutdownNow()
        editorSubscription.close()
        languageClients.values.forEach(LanguageClient::close)
        copilot.language.close()
        chatAgent.stop()
        notebooks.values.forEach { it.kernel.stop() }
        terminals.forEach { it.emulator.close() }
        documents.forEach { document -> io.execute { repository.persistDraft(document) } }
        vfs.connectionStateListener = null
        vfs.portListener = null
        vfs.close()
        GuestConnectionService.stop(context)
        io.shutdown()
        timer.shutdown()
    }

    fun persistDrafts() {
        documents.forEach { document -> io.execute { repository.persistDraft(document) } }
    }

    /** Opens a web link from the terminal or chat in the Android browser. Guest `localhost` links
     *  work when the Terminal app forwards that port. */
    fun openLink(url: String) {
        val scheme = Uri.parse(url).scheme?.lowercase()
        status = when {
            scheme != "http" && scheme != "https" -> "Not opening $url"
            openExternal(url) -> "Opened $url"
            else -> "No app can open $url"
        }
    }

    private fun openExternal(uri: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    // Settings --------------------------------------------------------------------------------

    fun updateSetting(key: String, value: Any?) {
        applyUserSettings(userSettings.withPath(key, value))
    }

    fun openSettingsJson() {
        settingsDraft = com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(userSettings)
        dialog = WorkbenchDialog.SettingsJson
    }

    fun saveSettingsJson() {
        val parsed = try {
            JsonParser.parseString(settingsDraft).asJsonObject
        } catch (error: RuntimeException) {
            status = "User settings must be a JSON object: ${error.message}"
            return
        }
        applyUserSettings(parsed)
        dialog = null
        status = "User settings saved"
    }

    private fun applyUserSettings(next: JsonObject) {
        if (!preferences.edit().putString("user-settings", next.toString()).commit()) {
            status = "User settings could not be saved"
            return
        }
        val previousServer = settings.pythonLanguageServer
        val previousTypescriptServer = settings.typescriptLanguageServer
        val previousTypeChecking = settings.pythonTypeChecking
        val previousLintRules = settings.pythonLintRules
        val previousInlayHints = settings.inlayHints
        val previousCodeLens = settings.codeLens
        val previousSemanticHighlighting = settings.semanticHighlighting
        userSettings = next
        updateLanguageSettings()
        if (settings.semanticHighlighting != previousSemanticHighlighting) {
            resetSemanticRefresh()
            if (settings.semanticHighlighting) {
                scheduleSemanticRefresh()
            } else {
                activePath?.takeIf(editorHost::isOpen)?.let { editorHost.setDecorations(it, emptyList()) }
            }
        }
        editorSurface?.applyConfig(editorConfig())
        refreshEditorProblems()
        terminals.forEach { /* font size is read by the composable */ }
        // Servers read these at start, so a change restarts them.
        if (settings.pythonLanguageServer != previousServer || settings.pythonTypeChecking != previousTypeChecking) {
            restartLanguageServer("python")
        }
        if (settings.pythonLintRules != previousLintRules) restartLanguageServer("python-format")
        if (settings.typescriptLanguageServer != previousTypescriptServer) restartLanguageServer("typescript")
        if (settings.chatAgent != chatAgentKind) switchChatAgent(settings.chatAgent)
        activePath?.let { scheduleFoldingRanges(it, delayMs = 0) }
        refreshLauncherShortcuts()
    }

    /**
     * Stops [language]'s server and, once it is gone, starts it again for the open documents
     * (starting earlier found it still running and did nothing). Its old problems are dropped;
     * the new server reports again.
     */
    /** A palette restart: a running server stops and starts again; one not running starts for the active file. */
    private fun restartServerCommand(language: String) {
        val tool = languageServerTool(language)
        val client = languageClients.getValue(language)
        if (client.isStarted) {
            status = "Restarting $tool"
            restartLanguageServer(language)
        } else {
            status = "$tool isn't running; it starts with a file it works on"
            activePath?.let(::ensureLanguageServers)
        }
    }

    private fun restartLanguageServer(language: String) {
        val client = languageClients.getValue(language)
        if (!client.isStarted) return
        client.stop().whenComplete { _, _ ->
            post {
                diagnosticsByClient.remove(client)
                diagnostics.clear()
                diagnostics.addAll(diagnosticsByClient.values.flatMap { it.values.flatten() })
                refreshEditorProblems()
                activePath?.let(::ensureLanguageServers)
            }
        }
    }

    /**
     * [document]'s indentation: chosen in the status bar, else found in its text when it opened
     * (`editor.detectIndentation`), else `editor.tabSize` and `editor.insertSpaces`.
     */
    fun indentation(document: DocumentSession? = activeDocument): Indentation {
        val fallback = Indentation(settings.insertSpaces, settings.tabSize)
        if (document == null || document.binary) return fallback
        document.indentation?.let { return it }
        if (!settings.detectIndentation) return fallback
        if (!document.indentationDetected) {
            document.detectedIndentation = detectIndentation(document.text, settings.tabSize)
            document.indentationDetected = true
        }
        return document.detectedIndentation?.let { if (it.insertSpaces) it else it.copy(tabSize = settings.tabSize) } ?: fallback
    }

    /** The editor options from the settings, for [EditorSurface.applyConfig]. */
    fun editorConfig(document: DocumentSession? = activeDocument): EditorConfig = settings.let {
        val indentation = indentation(document)
        EditorConfig(
            fontSizeSp = it.editorFontSize,
            tabSize = indentation.tabSize,
            insertSpaces = indentation.insertSpaces,
            autoIndent = it.autoIndent,
            useTabStops = it.useTabStops,
            wordWrap = it.wordWrap,
            lineNumbers = it.lineNumbers,
            problemUnderlines = it.problemUnderlines,
            showUnused = it.showUnused,
            showDeprecated = it.showDeprecated,
            pinchToZoom = it.pinchToZoom,
            wheelZoom = it.mouseWheelZoom,
            hover = it.editorHover,
            hoverDelayMs = it.editorHoverDelay,
            folding = it.folding,
        )
    }

    /** The Cargo.toml of each open Rust file's crate, for rust-analyzer's `linkedProjects`. */
    private val rustManifests = mutableMapOf<String, String>()
    private val resolvedRustCrates = mutableSetOf<String>()
    private val rustCrateCallbacks = mutableMapOf<String, MutableList<() -> Unit>>()

    private fun needsRustCrateResolution(path: String): Boolean {
        val root = workspaceRoot?.trimEnd('/') ?: return false
        return path.endsWith(".rs") &&
            path.startsWith("$root/") &&
            settings.otherLanguageServers &&
            path !in resolvedRustCrates &&
            languageClients[OtherLanguageServer.Rust.id]?.isStarted != true
    }

    /** An open Rust file: its crate joins rust-analyzer's projects when discovery wouldn't find it. */
    private fun trackRustCrate(path: String, then: () -> Unit = {}) {
        val root = workspaceRoot?.trimEnd('/') ?: return then()
        if (!path.endsWith(".rs") || !path.startsWith("$root/") || !settings.otherLanguageServers) {
            then()
            return
        }
        if (path in resolvedRustCrates) {
            then()
            return
        }
        val callbacks = rustCrateCallbacks[path]
        if (callbacks != null) {
            callbacks.add(then)
            return
        }
        rustCrateCallbacks[path] = mutableListOf(then)
        findCargoManifest(path.substringBeforeLast('/'), root) { manifest ->
            resolvedRustCrates += path
            if (manifest != null && rustManifests[path] != manifest && documents.any { it.path == path }) {
                val before = rustLinkedProjects(root, rustManifests.values)
                rustManifests[path] = manifest
                if (languageClients[OtherLanguageServer.Rust.id]?.isStarted == true &&
                    rustLinkedProjects(root, rustManifests.values) != before
                ) {
                    updateRustSettings()
                }
            }
            val pendingCallbacks = rustCrateCallbacks.remove(path).orEmpty()
            pendingCallbacks.forEach { it() }
        }
    }

    private fun untrackRustCrate(path: String) {
        resolvedRustCrates.remove(path)
        rustCrateCallbacks.remove(path)
        val root = workspaceRoot ?: return
        val before = rustLinkedProjects(root, rustManifests.values)
        if (rustManifests.remove(path) != null && rustLinkedProjects(root, rustManifests.values) != before) updateRustSettings()
    }

    /** rust-analyzer reloads its projects when `linkedProjects` changes (it asks for its settings again). */
    private fun updateRustSettings() {
        val id = OtherLanguageServer.Rust.id
        languageClients[id]?.updateSettings(SettingsResolver.sections(serverSettings(id)))
    }

    private fun updateLanguageSettings() {
        languageClients.forEach { (language, client) ->
            client.updateSettings(SettingsResolver.sections(serverSettings(language)))
        }
    }

    /** The settings a language server sees: settings.json plus what the app's own pickers add. */
    private fun serverSettings(language: String): JsonObject {
        var merged = SettingsResolver.merge(defaultSettings, userSettings, workspaceSettings, language)
        fun fill(path: String, value: Any?) {
            if (value != null && merged.getPath(path) == null) merged = merged.withPath(path, value)
        }
        if (language == "python") {
            // basedpyright reads the interpreter from its settings (ty gets it at start, as env).
            if (settings.pythonInterpreter.isNotBlank()) fill("python.pythonPath", settings.pythonInterpreter)
            fill("basedpyright.analysis.typeCheckingMode", settings.pythonTypeChecking.basedpyrightMode)
            // ty's inline configuration wins over ty.toml; `all` sets every rule's level.
            fill("ty.configuration.rules.all", settings.pythonTypeChecking.tyRulesLevel)
        }
        if (language == "typescript" && settings.codeLens) {
            // vtsls draws reference counts only when asked (VS Code's settings).
            fill("typescript.referencesCodeLens.enabled", true)
            fill("javascript.referencesCodeLens.enabled", true)
        }
        // VS Code's defaults for these servers, which check nothing until told to.
        if (language == OtherLanguageServer.Json.id) {
            fill("json.validate.enable", true)
            fill("json.format.enable", true)
        }
        // sqlint reports its layout rules as errors unless told otherwise (the user's own `lint` wins).
        if (language == OtherLanguageServer.Sql.id && merged.getPath("sqlLanguageServer.lint") == null) {
            fill("sqlLanguageServer.lint.rules", com.google.gson.Gson().toJsonTree(sqlLintRules(settings.sqlStyleRules)))
        }
        if (language == OtherLanguageServer.Yaml.id) {
            fill("yaml.validate", true)
            fill("yaml.hover", true)
            fill("yaml.completion", true)
        }
        if (language == OtherLanguageServer.Rust.id) {
            workspaceRoot?.let { root -> rustLinkedProjects(root, rustManifests.values) }?.let { projects ->
                fill("rust-analyzer.linkedProjects", com.google.gson.JsonArray().apply { projects.forEach(::add) })
            }
        }
        if (language == "python-format" && settings.pythonLintRules.extendSelect.isNotEmpty()) {
            fill("ruff.lint.extendSelect", com.google.gson.JsonArray().apply { settings.pythonLintRules.extendSelect.forEach(::add) })
        }
        return merged
    }

    /** Ruff takes its editor settings at start; rust-analyzer takes `linkedProjects` at start for deep crates. */
    private fun initializationOptions(language: String, tool: String): JsonObject? =
        when (tool) {
            "ruff" -> JsonObject().apply { add("settings", serverSettings(language).getPath("ruff")?.deepCopy() ?: JsonObject()) }
            "rust-analyzer" -> serverSettings(language).getPath("rust-analyzer")
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.deepCopy()
                ?.takeIf { it.size() > 0 }
            else -> null
        }

    private fun loadWorkspaceSettings(root: String): CompletableFuture<JsonObject> {
        val path = "${root.trimEnd('/')}/.vscode/settings.json"
        return files.stat(path).thenCompose { entry ->
            when {
                entry.isDirectory -> CompletableFuture.failedFuture(
                    IllegalStateException("Workspace settings path is a directory: $path"),
                )
                entry.size > 1024L * 1024L -> CompletableFuture.failedFuture(
                    IllegalStateException("Workspace settings exceed the 1 MiB limit: $path"),
                )
                entry.size == 0L -> CompletableFuture.completedFuture(JsonObject())
                else -> repository.readBytes(path, 1024 * 1024).thenApply { bytes ->
                    try {
                        JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
                    } catch (error: RuntimeException) {
                        throw IllegalStateException("Workspace settings are invalid JSON: $path", error)
                    }
                }
            }
        }.exceptionallyCompose { error ->
            val cause = generateSequence(error) { it.cause }.last()
            if (cause is GuestVfsException && cause.code == "NotFound") {
                CompletableFuture.completedFuture(JsonObject())
            } else {
                CompletableFuture.failedFuture(cause)
            }
        }
    }

    // Connection ------------------------------------------------------------------------------

    fun selectProfile(profile: io.github.kinteshi.nookraide.transport.ConnectionProfile) {
        profileId = profile.id
        profileName = profile.name
        endpoint = profile.endpoint
        activeRouteEndpoint = profile.endpoint
        token = profileStore.token(profile.id).orEmpty()
        profileFingerprint = profile.fingerprint
        pendingRouteAttempts = emptyList()
        files.offline?.activeConnectionId = if (workspaceRoot?.let(::isGuestPath) == true) {
            sessionConnectionId ?: profile.id
        } else {
            profile.id
        }
    }

    fun newProfile() {
        profileId = null
        profileName = ""
        endpoint = ""
        activeRouteEndpoint = ""
        token = ""
        profileFingerprint = null
        pendingRouteAttempts = emptyList()
    }

    fun deleteProfile(id: String) {
        profileStore.delete(id)
        profiles = profileStore.profiles()
        recentWorkspaces = recentWorkspaces.filterNot { it.connectionId == id }
        persistRecentWorkspaces()
        refreshLauncherShortcuts()
        if (profileId != id) return
        askFolderOnConnect = false
        connectionCheck = null
        // Its problems go with it; the next saved connection is the one to connect to.
        resetConnectionProblems()
        updateGuestStoppedAt(null)
        updateOfflineByChoice(false)
        val next = profiles.firstOrNull()
        when {
            // Connected through it: that connection closes with it (it went on, under the next connection's name, until
            // batch 69), and the next saved connection is tried as a switch would.
            connected && next != null -> switchConnection(next)
            connected -> {
                replacingConnection = true
                forgetMachineExplorer()
                newProfile()
                vfs.disconnect()
            }
            else -> {
                newProfile()
                next?.let(::selectProfile)
            }
        }
    }

    fun requestGuestConnection() {
        val needsPermission = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val ask = requestNotificationPermission
        if (needsPermission && ask != null) ask() else connectGuest()
    }

    fun connectGuest() = connectGuestWithRoutes(resetRoutes = true)

    private fun connectGuestWithRoutes(resetRoutes: Boolean) {
        updateOfflineByChoice(false)
        val currentProfile = profileId?.let { id -> profiles.firstOrNull { it.id == id } }
        if (resetRoutes) {
            if (currentProfile != null && currentProfile.allRoutes().size > 1) {
                val (hasVpn, hasLocal, _) = probeNetworkFacts()
                val ordered = orderProfileRoutes(currentProfile.allRoutes(), currentProfile.preferredRoute, hasLocal, hasVpn)
                ordered.firstOrNull()?.let { first ->
                    endpoint = first.endpoint
                    profileFingerprint = first.fingerprint
                    pendingRouteAttempts = ordered.drop(1)
                }
            } else {
                pendingRouteAttempts = emptyList()
            }
        }
        activeRouteEndpoint = endpoint.trim()
        busy = true
        guestProblem = null
        status = "Connecting to guest"
        languageServerIssues = emptyList()
        val notificationsAllowed = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        keepAliveError = if (notificationsAllowed) null else {
            "Notification permission denied; Android may hide the background connection notification"
        }
        startKeepAlive("Connecting")
        // A paired remote host's pin only applies to the endpoint it was paired with.
        val pin = profileFingerprint?.takeIf { endpoint.trim().startsWith("wss://") }
        val headers = accessHeaders(profileId?.let(profileStore::accessCredentials))
        runCatching { vfs.connect(endpoint.trim(), token, pin, headers) }
            .getOrElse { CompletableFuture.failedFuture(it) }
            .thenCompose { vfs.roots() }
            .whenComplete { guestRoots, error ->
            post {
                busy = false
                if (error != null) {
                    connected = false
                    GuestConnectionService.stop(context)
                    onConnectFailed(error)
                    return@post
                }
                connected = true
                connectedProfileId = profileId
                pendingRouteAttempts = emptyList()
                roots = guestRoots
                // Only what this machine serves: a folder from another one (a connection switched) is dropped.
                val served = { path: String -> isTreePath(path) || guestRoots.any { isPathWithinRoot(path, it) } }
                if (currentDirectory.isNotEmpty() && !served(currentDirectory)) currentDirectory = ""
                expandedFolders.removeAll { !served(it) }
                folderChildren.keys.filterNot(served).forEach(folderChildren::remove)
                val deviceOpening = workspaceRoot == null && sessionWorkspace?.let(::isTreePath) == true
                val recentTarget = pendingRecentWorkspace?.takeIf { recent ->
                    recent.connectionId == profileId && guestRoots.any { isPathWithinRoot(recent.path, it) }
                }
                pendingRecentWorkspace = null
                val shouldAskFolder = askFolderOnConnect && recentTarget == null && guestRoots.isNotEmpty() && !deviceWorkspace && !deviceOpening
                if (shouldAskFolder) {
                    askFolderOnConnect = false
                    workspaceRoot = null
                } else if (recentTarget == null && !deviceWorkspace && !deviceOpening) {
                    askFolderOnConnect = false
                }
                val savedId = run {
                    // Track id in case profileStore.save runs async below.
                    profileId
                }
                if (dialog == WorkbenchDialog.Connect) dialog = null
                io.execute {
                    val savedProfile = savedId?.let { id -> profiles.firstOrNull { it.id == id } }
                    val persistedEndpoint = savedProfile?.endpoint ?: endpoint
                    val persistedPin = if (savedProfile != null) savedProfile.fingerprint else pin
                    val saved = profileStore.save(
                        savedId,
                        profileName,
                        persistedEndpoint,
                        token,
                        persistedPin,
                        clearFingerprint = persistedPin == null,
                    )
                    profileStore.markUsed(saved.id)
                    post {
                        profileId = saved.id
                        connectedProfileId = saved.id
                        profileName = saved.name
                        profiles = profileStore.profiles()
                        files.offline?.activeConnectionId = saved.id
                        if (shouldAskFolder) {
                            showOpenFolder(guestRoots.first(), WorkbenchDialog.WorkspacePickerSource.RemoteHost(saved.id))
                        }
                    }
                }
                startKeepAlive("Connected")
                startStatsPolling()
                checkGuestTools()
                resetConnectionProblems()
                connectionCheck = null
                connectionBannerHiddenFor = null
                replacingConnection = false
                updateGuestStoppedAt(null)
                waitingForLinuxTerminal = false
                checkDaemonVersion()
                reconnectAttempt = 0
                scheduledReconnect?.cancel(false)
                scheduledReconnect = null
                autoConnectFallbacks = emptyList()
                status = when {
                    keepAliveError != null -> "Connected; background keepalive unavailable: $keepAliveError"
                    guestRoots.isEmpty() -> "Connected; guest has no workspace roots"
                    else -> "Guest connected"
                }
                // A folder opened offline may belong to another guest than this one. A device folder stays (G29): the
                // guest adds terminals, Copilot and the rest, the workspace is still the device's.
                if (workspaceRoot?.let { root -> isGuestPath(root) && guestRoots.none { isPathWithinRoot(root, it) } } == true) workspaceRoot = null
                when {
                    recentTarget != null && (recentTarget.path != workspaceRoot || sessionConnectionId != profileId) ->
                        openWorkspace(recentTarget.path)
                    deviceWorkspace || deviceOpening -> startCopilot()
                    shouldAskFolder -> Unit
                    workspaceRoot == null -> chooseWorkspace(guestRoots, ::onWorkspaceConnected)
                    isGuestPath(workspaceRoot!!) && sessionConnectionId != profileId -> openWorkspace(workspaceRoot!!)
                    else -> onWorkspaceConnected(workspaceRoot!!)
                }
                reattachTerminals()
                documents.filter { it.dirty && isGuestPath(it.path) && it.cacheScope == profileId }.forEach(::reconcileDocument)
                refreshCleanDocuments()
                forgetMissingRecentFolders(guestRoots)
                // Kept folders catch up with what changed in the guest meanwhile (after the queued saves above).
                updateOfflineFolders(guestRoots)
            }
        }
    }

    // Search ------------------------------------------------------------------------------------

    var searchText by mutableStateOf("")
    var searchRegex by mutableStateOf(false)
    var searchCaseSensitive by mutableStateOf(false)
    var searchWholeWord by mutableStateOf(false)
    var searchInclude by mutableStateOf("")
    var searchExclude by mutableStateOf("")
    val searchResults = mutableStateListOf<SearchFileResult>()
    var searchSummary by mutableStateOf<String?>(null)
        private set
    var searchRunning by mutableStateOf(false)
        private set
    /** Bumped to put the keyboard in the search field (Ctrl+Shift+F). */
    var searchFocusRequest by mutableStateOf(0)
        private set
    private var activeSearch: Long? = null
    private var scheduledSearch: ScheduledFuture<*>? = null

    /** Ctrl+Shift+F: show Search, seeded with the editor selection as VS Code does. */
    fun showSearch() {
        editorSurface?.takeIf { focusArea == FocusArea.Editor }?.let { surface ->
            val range = surface.selectionOffsets
            val selected = surface.text.substring(range.first, range.last)
            if (selected.isNotEmpty() && '\n' !in selected) {
                searchText = selected
                scheduleSearch(0)
            }
        }
        sidebar = SidebarView.Search
        compactDestination = CompactDestination.Files
        searchFocusRequest++
    }

    /** Re-runs the search shortly after typing stops; each run cancels the previous one. */
    fun scheduleSearch(delayMs: Long = 350) {
        scheduledSearch?.cancel(false)
        scheduledSearch = timer.schedule({ post { runSearch() } }, delayMs, TimeUnit.MILLISECONDS)
    }

    fun runSearch() {
        scheduledSearch?.cancel(false)
        activeSearch?.let { if (offlineSearches.remove(it)?.set(true) == null && !files.device.cancelSearch(it)) vfs.cancelSearch(it) }
        activeSearch = null
        searchResults.clear()
        val text = searchText
        if (text.isEmpty()) {
            searchRunning = false
            searchSummary = null
            return
        }
        val root = workspaceRoot
        if (root == null || !files.isConnected(root) && !files.servesOffline(root)) {
            searchRunning = false
            searchSummary = "Connect to a guest to search"
            return
        }
        fun globs(value: String) = value.split(',').map(String::trim).filter(String::isNotEmpty)
        val query = SearchQuery(
            query = text,
            roots = listOf(root),
            regex = searchRegex,
            caseSensitive = searchCaseSensitive,
            wholeWord = searchWholeWord,
            include = globs(searchInclude),
            exclude = globs(searchExclude),
        )
        val byFile = HashMap<String, SearchFileResult>()
        searchRunning = true
        searchSummary = "Searching…"
        val searchStarted = android.os.SystemClock.uptimeMillis()
        var requestId: Long? = null
        val onEvent: (SearchEvent) -> Unit = { event ->
            post {
                if (activeSearch != requestId) return@post
                if (searchResults.isEmpty() && event is SearchEvent.Match) Perf.afterNextFrame("search first result", searchStarted)
                if (event is SearchEvent.Done) Perf.log { "search done ${android.os.SystemClock.uptimeMillis() - searchStarted} ms, ${event.total} results" }
                when (event) {
                    is SearchEvent.Match -> byFile.getOrPut(event.path) {
                        SearchFileResult(event.path).also(searchResults::add)
                    }.matches.add(event)
                    is SearchEvent.Done -> {
                        searchRunning = false
                        activeSearch = null
                        searchSummary = when {
                            event.total == 0 -> "No results"
                            else -> "${event.total} result${if (event.total == 1) "" else "s"} in ${searchResults.size} " +
                                "file${if (searchResults.size == 1) "" else "s"}" +
                                if (event.truncated) " (stopped at ${query.maxResults}; refine the search)" else ""
                        }
                    }
                    is SearchEvent.Error -> {
                        searchRunning = false
                        activeSearch = null
                        searchSummary = if (missingDependencyIn(event.message) == GuestDependency.Ripgrep) {
                            "Search needs ripgrep, which isn't installed in the guest"
                        } else {
                            event.message
                        }
                    }
                    is SearchEvent.FilesFound -> Unit
                }
            }
        }
        // A device folder is searched by the app (G29), the guest's by ripgrep in the guest.
        requestId = when {
            isTreePath(root) -> files.device.search(query, ::isExcluded, onEvent)
            // A kept folder while the guest is away (G29 b): its copies, searched here.
            files.servesOffline(root) -> searchOfflineCopies(query, onEvent)
            else -> vfs.search(query, onEvent)
        }
        activeSearch = requestId
        if (requestId == null) {
            searchRunning = false
            searchSummary = "Connect to a guest to search"
        }
    }

    /** Search's replace field (VS Code's toggle beside the search box) and its text. */
    var searchReplaceVisible by mutableStateOf(false)
    var searchReplace by mutableStateOf("")
    var replacing by mutableStateOf(false)
        private set

    private val searchPattern: SearchPattern
        get() = SearchPattern(searchText, searchRegex, searchCaseSensitive, searchWholeWord)

    /** What a match would become with the current replace text, for its preview; null without one. */
    fun replacementPreviewFor(match: SearchEvent.Match): String? =
        if (!searchReplaceVisible) null else replacementPreview(match.preview.trimEnd('\n', '\r'), match.column, searchPattern, searchReplace)

    fun replaceSearchMatch(file: SearchFileResult, match: SearchEvent.Match) =
        replaceInFiles(mapOf(file.path to setOf(MatchPosition(match.line, match.column))))

    fun replaceInSearchFile(file: SearchFileResult) = replaceInFiles(mapOf(file.path to null))

    /** Replace All asks first, with the count, as VS Code does. */
    fun confirmReplaceAll() {
        val total = searchResults.sumOf { it.matches.size }
        if (total == 0) return
        dialog = WorkbenchDialog.ConfirmReplaceAll(total, searchResults.size)
    }

    fun replaceAllSearchResults() {
        dialog = null
        replaceInFiles(searchResults.associate { it.path to null })
    }

    /**
     * Replaces in each file: all matches (null) or only those positions. Open files change in
     * their editor and stay unsaved, as in VS Code; closed ones are read, changed and saved (a
     * file changed in the guest since is left alone and named). Search runs again afterwards.
     */
    private fun replaceInFiles(targets: Map<String, Set<MatchPosition>?>) {
        if (replacing || targets.isEmpty()) return
        val pattern = searchPattern
        val replacement = searchReplace
        if (runCatching { pattern.toRegex() }.isFailure) {
            status = "The search pattern isn't a valid regular expression here"
            return
        }
        var replaced = 0
        val closed = mutableListOf<Pair<String, Set<MatchPosition>?>>()
        targets.forEach { (path, only) ->
            val document = documents.firstOrNull { it.path == path }
            if (document == null || document.binary) {
                closed += path to only
                return@forEach
            }
            val (text, count) = replaceMatches(document.text, pattern, replacement, only)
            if (count == 0) return@forEach
            replaced += count
            val surface = editorSurface?.takeIf { path == activePath }
            if (surface != null) {
                // An edit, as typing makes: undo keeps it, and the editor tells the servers.
                minimalEdit(document.text, text)?.let { surface.applyEdits(listOf(it)) }
            } else {
                document.updateText(text)
                notifyDocumentChanged(path, document.version, text)
            }
            onDocumentEdited(document)
        }
        if (closed.isEmpty()) {
            status = "Replaced $replaced occurrence${if (replaced == 1) "" else "s"}; open files are unsaved"
            runSearch()
            return
        }
        replacing = true
        status = "Replacing…"
        val failures = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val counts = java.util.concurrent.atomic.AtomicInteger(replaced)
        val work = closed.map { (path, only) ->
            repository.open(path).thenCompose { opened ->
                val document = (opened as? OpenDocument.Editable)?.document
                    ?: return@thenCompose CompletableFuture.completedFuture<Unit>(Unit).also { failures += "${path.substringAfterLast('/')} (too large)" }
                val (text, count) = replaceMatches(document.text, pattern, replacement, only)
                if (count == 0) return@thenCompose CompletableFuture.completedFuture(Unit)
                document.updateText(text)
                repository.save(document).thenApply { result ->
                    if (result is SaveResult.Saved) counts.addAndGet(count) else failures += path.substringAfterLast('/')
                    Unit
                }
            }.exceptionally { error ->
                failures += "${path.substringAfterLast('/')} (${error.cause?.message ?: error.message})"
                Unit
            }
        }
        CompletableFuture.allOf(*work.toTypedArray()).whenComplete { _, _ ->
            post {
                replacing = false
                val total = counts.get()
                status = "Replaced $total occurrence${if (total == 1) "" else "s"}" +
                    if (failures.isEmpty()) "" else "; not changed: ${failures.joinToString(", ")}"
                runSearch()
            }
        }
    }

    /** By path, not through a file URI: a device folder's paths (G29) aren't file URIs (opening one crashed the app). */
    fun openSearchMatch(match: SearchEvent.Match) {
        navigateToPosition(match.path, match.line - 1, match.column, preview = true)
    }

    // Guest resources -----------------------------------------------------------------------------

    /** Latest daemon sample; null until connected. */
    var guestStats by mutableStateOf<GuestStats?>(null)
        private set
    /** Recent footprints (MB), oldest first, for the resources panel's graph. */
    val guestFootprintHistory = mutableStateListOf<Long>()
    private var statsPoll: ScheduledFuture<*>? = null
    private var appVisible = true

    /** The activity's visibility: sampling stops while the app is in the background. */
    fun onAppVisibilityChanged(visible: Boolean) {
        appVisible = visible
        if (visible) startStatsPolling() else stopStatsPolling()
        // Files may have changed from Linux Terminal or another app meanwhile.
        if (visible) refreshExplorer()
        if (!visible && settings.autoSave in setOf(AutoSaveMode.OnFocusChange, AutoSaveMode.OnWindowChange)) autoSaveAll()
        // Coming back after opening Linux Terminal tries once for the booted guest (G39).
        if (visible && !connected && !busy && waitingForLinuxTerminal) {
            waitingForLinuxTerminal = false
            scheduledReconnect?.cancel(false)
            scheduledReconnect = null
            reconnectAttempt = 0
            connectGuest()
        }
    }

    private fun startStatsPolling() {
        if (statsPoll != null || !appVisible || !vfs.isConnected()) return
        statsPoll = timer.scheduleWithFixedDelay({ sampleGuest() }, 0, 5, TimeUnit.SECONDS)
    }

    private fun stopStatsPolling() {
        statsPoll?.cancel(false)
        statsPoll = null
    }

    private fun sampleGuest() {
        if (!vfs.isConnected()) {
            post { stopStatsPolling() }
            return
        }
        vfs.ping().whenComplete { stats, error ->
            if (error != null) return@whenComplete
            post {
                guestStats = stats
                guestFootprintHistory.add(stats.footprintMb)
                if (guestFootprintHistory.size > 120) guestFootprintHistory.removeAt(0)
            }
        }
    }

    /** What the guest is running for the app, for the resources panel. */
    val guestComponents: List<String>
        get() = buildList {
            languageClients.filterValues { it.isStarted }.keys.forEach { language ->
                add(if (language == "python") "${settings.pythonLanguageServer} (Python)" else serverName(language))
            }
            if (copilot.language.isStarted) add("Copilot language server (~280 MB)")
            if (chatAgent.isStarted) add("${chatAgentKind.label} chat agent (${chatAgentKind.memoryNote})")
            notebooks.values.count { it.kernel.isStarted }.takeIf { it > 0 }?.let { add("$it Jupyter kernel${if (it == 1) "" else "s"}") }
            if (debugger.isStarted) add(if (debugger.tool == DapClient.JS_DEBUG_TOOL) "Node.js debugger (js-debug)" else "Python debugger")
            terminals.count { !it.exited }.takeIf { it > 0 }?.let { add("$it terminal${if (it == 1) "" else "s"}") }
        }

    /** Stops tools that no open document needs, the chat agent and the debugger. */
    fun stopIdleGuestTools() {
        val needed = documents.filterNot { it.path in notebooks }
            .flatMap { languageClientsFor(it.path) }.toSet()
        languageClients.values.filter { it.isStarted && it !in needed }.forEach(LanguageClient::close)
        if (chatAgent.isStarted && !chatBusy) endChatSession()
        if (debugger.isStarted && debugState == DebugState.Idle) debugger.stop()
        status = "Stopped idle guest tools"
    }

    // Debugging ---------------------------------------------------------------------------------

    /** The session's adapter: debugpy, or js-debug's server for Node.js. */
    private var debugger = DapClient(vfs)
    /** js-debug's session for the program itself (the first one only starts it); requests about the paused program go there. */
    @Volatile private var childDebugger: DapClient? = null
    private val session: DapClient get() = childDebugger ?: debugger
    /** What the adapter said it supports (`initialize`'s answer): setVariable and the like. */
    private var debugCapabilities: JsonObject? = null
    /** 1-based breakpoint lines per guest file, kept across launches. */
    val breakpoints = mutableStateMapOf<String, Set<Int>>().apply {
        runCatching {
            val saved = com.google.gson.JsonParser.parseString(preferences.getString("breakpoints", "{}")).asJsonObject
            saved.entrySet().forEach { (path, lines) -> put(path, lines.asJsonArray.map { it.asInt }.toSet()) }
        }
    }
    /** Conditions, hit counts and log messages of those breakpoints (VS Code's conditional breakpoints and logpoints). */
    val breakpointOptions = mutableStateMapOf<String, Map<Int, BreakpointOptions>>().apply {
        runCatching {
            val saved = com.google.gson.JsonParser.parseString(preferences.getString("breakpoint-options", "{}")).asJsonObject
            saved.entrySet().forEach { (path, lines) ->
                put(path, lines.asJsonObject.entrySet().associate { (line, value) ->
                    val extra = value.asJsonObject
                    fun field(name: String) = extra.get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                    line.toInt() to BreakpointOptions(field("condition"), field("hitCondition"), field("logMessage"))
                })
            }
        }
    }
    var debugState by mutableStateOf<DebugState>(DebugState.Idle)
        private set
    val debugFrames = mutableStateListOf<DebugFrame>()
    var selectedFrameId by mutableStateOf<Int?>(null)
        private set
    val debugVariables = mutableStateListOf<DebugVariable>()
    val debugConsole = mutableStateListOf<DebugConsoleLine>()
    private var debugOutputOpen: String? = null
    /** Where execution is paused (path, 1-based line), drawn in the editor. */
    var executionPoint by mutableStateOf<Pair<String, Int>?>(null)
        private set
    /** Values at the end of the paused function's lines (`debug.inlineValues`): the file and 0-based line → text. */
    var debugInlineValues by mutableStateOf<Pair<String, Map<Int, String>>?>(null)
        private set
    /** Watch expressions, kept across sessions; [watchResults] holds their values for the selected frame. */
    val watchExpressions = mutableStateListOf<String>().apply {
        runCatching {
            com.google.gson.JsonParser.parseString(preferences.getString("debug-watch", "[]")).asJsonArray.forEach { add(it.asString) }
        }
    }
    val watchResults = mutableStateListOf<DebugVariable>().apply {
        watchExpressions.forEach { add(DebugVariable(it, "not available", null, 0, depth = 1)) }
    }
    /** launch.json's configurations (read at connect and when it is saved). */
    var launchConfigurations by mutableStateOf<List<DebugConfiguration>>(emptyList())
        private set
    /** The Debug panel's pick, by name; the first of [debugConfigurations] when unset or gone. */
    var selectedDebugConfigurationName by mutableStateOf<String?>(null)
        private set

    /** What the picker offers: launch.json's, then VS Code's dynamic ones it doesn't redefine. */
    val debugConfigurations: List<DebugConfiguration>
        get() = launchConfigurations + builtInDebugConfigurations().filter { builtIn -> launchConfigurations.none { it.name == builtIn.name } }

    val selectedDebugConfiguration: DebugConfiguration
        get() = debugConfigurations.let { all -> all.firstOrNull { it.name == selectedDebugConfigurationName } ?: all.first() }

    fun toggleBreakpoint(path: String? = activePath, line: Int? = editorSurface?.selectionStart()?.line?.plus(1)) {
        if (path == null || line == null || !isGuestPath(path)) return
        val lines = breakpoints[path].orEmpty()
        val removing = line in lines
        val updated = if (removing) lines - line else lines + line
        haptic(HapticFeedbackConstants.CONTEXT_CLICK)
        if (updated.isEmpty()) breakpoints.remove(path) else breakpoints[path] = updated
        if (removing) {
            val others = breakpointOptions[path].orEmpty() - line
            if (others.isEmpty()) breakpointOptions.remove(path) else breakpointOptions[path] = others
        }
        persistBreakpoints()
        sendBreakpoints(path)
    }

    /** Edit Breakpoint, Add Conditional Breakpoint or Add Logpoint at [line] of [path] (the cursor's by default). */
    fun editBreakpoint(
        path: String? = activePath,
        line: Int? = editorSurface?.selectionStart()?.line?.plus(1),
        focus: BreakpointField = BreakpointField.Condition,
    ) {
        if (path == null || line == null || !isGuestPath(path)) {
            status = "Breakpoints go in files of the workspace"
            return
        }
        val exists = line in breakpoints[path].orEmpty()
        val options = breakpointOptions[path]?.get(line) ?: BreakpointOptions()
        // An existing logpoint opens on its message, as VS Code's editor does.
        val start = if (exists && focus == BreakpointField.Condition && options.isLogpoint) BreakpointField.LogMessage else focus
        dialog = WorkbenchDialog.EditBreakpoint(path, line, options, exists, start)
    }

    fun saveBreakpoint(path: String, line: Int, options: BreakpointOptions) {
        dialog = null
        breakpoints[path] = breakpoints[path].orEmpty() + line
        val others = breakpointOptions[path].orEmpty() - line
        val updated = if (options.isPlain) others else others + (line to options)
        if (updated.isEmpty()) breakpointOptions.remove(path) else breakpointOptions[path] = updated
        persistBreakpoints()
        sendBreakpoints(path)
        status = when {
            options.isLogpoint -> "Logpoint on line $line"
            !options.isPlain -> "Conditional breakpoint on line $line"
            else -> "Breakpoint on line $line"
        }
    }

    fun removeBreakpoint(path: String, line: Int) {
        dialog = null
        if (line in breakpoints[path].orEmpty()) toggleBreakpoint(path, line)
    }

    /** Files whose breakpoints moved with edits; the adapter hears of them on save, as in VS Code. */
    private val movedBreakpointFiles = mutableSetOf<String>()

    /** An edit of [path] (0-based positions): its breakpoints move with the text (see [movedBreakpointLine]). */
    fun moveBreakpoints(path: String, insertion: Boolean, startLine: Int, startColumn: Int, endLine: Int) {
        if (endLine == startLine) return
        val lines = breakpoints[path]?.takeIf { it.isNotEmpty() } ?: return
        fun move(line: Int) = movedBreakpointLine(line, insertion, startLine, startColumn, endLine)
        val moved = lines.map(::move).toSet()
        if (moved == lines) return
        breakpoints[path] = moved
        breakpointOptions[path]?.let { options ->
            // Two breakpoints joined on one line keep the extras of the first.
            val shifted = options.entries.sortedBy { it.key }.fold(mapOf<Int, BreakpointOptions>()) { kept, (line, extra) ->
                val target = move(line)
                if (target in kept) kept else kept + (target to extra)
            }
            breakpointOptions[path] = shifted
        }
        persistBreakpoints()
        movedBreakpointFiles += path
    }

    private fun persistBreakpoints() {
        val gson = com.google.gson.Gson()
        preferences.edit()
            .putString("breakpoints", gson.toJson(breakpoints.mapValues { it.value.sorted() }))
            .putString("breakpoint-options", gson.toJson(breakpointOptions.mapValues { (_, lines) -> lines.mapKeys { it.key.toString() } }))
            .apply()
    }

    private fun sendBreakpoints(path: String, client: DapClient = session): CompletableFuture<JsonObject> =
        if (!client.isStarted) CompletableFuture.completedFuture(JsonObject())
        else client.request("setBreakpoints", setBreakpointsArguments(path, breakpoints[path].orEmpty(), breakpointOptions[path].orEmpty()))

    // Watch expressions -------------------------------------------------------------------------

    fun addWatch(expression: String) {
        val text = expression.trim()
        if (text.isEmpty() || text in watchExpressions) return
        watchExpressions.add(text)
        persistWatches()
        refreshWatches()
    }

    fun removeWatch(expression: String) {
        watchExpressions.remove(expression)
        persistWatches()
        refreshWatches()
    }

    /** Debug: Add to Watch: the selection, else the name at the cursor. */
    fun addSelectionToWatch() {
        val surface = editorSurface ?: return
        val text = surface.text
        val range = surface.selectionOffsets
        val selected = if (range.first < range.last) text.substring(range.first, range.last) else {
            val at = range.first.coerceIn(0, text.length)
            var from = at
            var to = at
            while (from > 0 && (text[from - 1].isLetterOrDigit() || text[from - 1] in "_.")) from--
            while (to < text.length && (text[to].isLetterOrDigit() || text[to] == '_')) to++
            text.substring(from, to).trim('.')
        }
        if (selected.isBlank()) {
            status = "Select an expression to watch"
            return
        }
        addWatch(selected)
        panelVisible = true
        panelTab = PanelTab.Debug
    }

    private fun persistWatches() {
        preferences.edit().putString("debug-watch", com.google.gson.Gson().toJson(watchExpressions.toList())).apply()
    }

    /** Evaluates each watch in the selected frame (VS Code's `watch` context); "not available" while running. */
    private fun refreshWatches() {
        val frame = selectedFrameId
        val results = watchExpressions.map { expression -> DebugVariable(expression, if (frame == null) "not available" else "…", null, 0, depth = 1) }
        watchResults.clear()
        watchResults.addAll(results)
        if (frame == null || !session.isStarted) return
        results.forEach { item ->
            session.request("evaluate", JsonObject().apply {
                addProperty("expression", item.name)
                addProperty("frameId", frame)
                addProperty("context", "watch")
            }).whenComplete { body, error ->
                post {
                    if (error != null) {
                        item.failed = true
                        item.value = (error.cause ?: error).message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: "error"
                    } else {
                        item.value = body.get("result")?.asString.orEmpty()
                        item.reference = body.get("variablesReference")?.asInt ?: 0
                    }
                }
            }
        }
    }

    // Debug configurations (launch.json) ---------------------------------------------------------

    /** Reads `.vscode/launch.json` (at connect, and when it is saved). */
    private fun reloadLaunchConfigurations(root: String) {
        val path = "${root.trimEnd('/')}/.vscode/launch.json"
        selectedDebugConfigurationName = preferences.getString("debug-configuration:$root", null)
        repository.readBytes(path, MAX_SNIPPET_FILE_BYTES).whenComplete { bytes, _ ->
            post { launchConfigurations = bytes?.let { parseLaunchConfigurations(String(it, Charsets.UTF_8)) }.orEmpty() }
        }
    }

    fun selectDebugConfiguration(name: String) {
        selectedDebugConfigurationName = name
        workspaceRoot?.let { root -> preferences.edit().putString("debug-configuration:$root", name).apply() }
    }

    /** Debug: Add Configuration… / Open launch.json: `.vscode/launch.json`, made from a template if missing. */
    fun openLaunchJson() {
        val root = workspaceRoot ?: run {
            status = "Open a folder first"
            return
        }
        val path = "${root.trimEnd('/')}/.vscode/launch.json"
        files.stat(path).whenComplete { _, missing ->
            post {
                if (missing == null) {
                    openPath(path)
                    return@post
                }
                files.create("${root.trimEnd('/')}/.vscode", directory = true).handle { _, _ -> null }
                    .thenCompose { files.create(path, directory = false) }
                    .thenCompose { repository.writeAll(path, LAUNCH_JSON_TEMPLATE.toByteArray(), null) }.whenComplete { _, error ->
                        post {
                            if (error != null) {
                                status = "Couldn't create $path: ${error.cause?.message ?: error.message}"
                            } else {
                                reloadLaunchConfigurations(root)
                                openPath(path)
                            }
                        }
                    }
            }
        }
    }

    // Sessions ----------------------------------------------------------------------------------

    /** F5: continue when paused, otherwise start the Debug panel's configuration. */
    fun startOrContinueDebugging() {
        when (val state = debugState) {
            is DebugState.Stopped -> {
                session.request("continue", JsonObject().apply { addProperty("threadId", state.threadId) })
                return
            }
            DebugState.Running, DebugState.Starting -> return
            DebugState.Idle -> startDebugging(selectedDebugConfiguration)
        }
    }

    /** [built]: the configuration's build (C/C++, Rust) already ran; start the session itself. */
    private fun startDebugging(configuration: DebugConfiguration, built: Boolean = false) {
        val workspace = guestWorkspace
        if (workspace == null || !vfs.isConnected()) {
            status = "Connect to a guest to debug"
            return
        }
        val node = configuration.type in NODE_DEBUG_TYPES
        val lldb = configuration.type in LLDB_DEBUG_TYPES
        if (!node && !lldb && configuration.type !in PYTHON_DEBUG_TYPES) {
            status = "\"${configuration.name}\" is a ${configuration.type.ifEmpty { "typeless" }} configuration; the debuggers here are " +
                "Python's (debugpy), Node.js's (js-debug) and CodeLLDB (lldb) for C, C++ and Rust"
            return
        }
        val document = activeDocument?.takeIf { isGuestPath(it.path) }
        if (configuration.name == C_CURRENT_FILE && document?.languageId !in C_SOURCE_EXTENSIONS) {
            status = "$C_CURRENT_FILE builds C and C++ files; open a .c or .cpp file in the workspace"
            return
        }
        if (configuration.name == RUST_CARGO_PROJECT && !built && document == null) {
            status = "$RUST_CARGO_PROJECT builds the crate of the active file; open a file of a Cargo project"
            return
        }
        if (!built && (configuration.name == C_CURRENT_FILE || configuration.name == RUST_CARGO_PROJECT)) {
            buildForDebugging(configuration, document ?: return)
            return
        }
        if (configuration.name == CURRENT_FILE_CONFIGURATION && document?.languageId != "py") {
            status = "Debugging runs saved Python files; open a .py file in the workspace"
            return
        }
        if (node && configuration.name == NODE_CURRENT_FILE && document?.languageId !in setOf("js", "mjs", "cjs")) {
            status = "Node.js: Current File runs JavaScript files; open a .js file in the workspace"
            return
        }
        if ("\${file" in configuration.arguments.toString() && document == null) {
            status = "\"${configuration.name}\" debugs the active file; open a file in the workspace"
            return
        }
        val attach = configuration.request == "attach"
        val python = settings.pythonInterpreter.ifEmpty {
            if (!node && !lldb && !attach && !configuration.arguments.has("python")) {
                chooseInterpreter(then = ::startOrContinueDebugging)
                return
            }
            "python3"
        }
        if (document?.dirty == true) saveActiveDocument()
        val selection = editorSurface?.let { surface ->
            surface.selectionOffsets.takeIf { it.first < it.last }?.let { surface.text.substring(it.first, it.last) }
        }
        val variables = debugVariables(workspace, document?.path, editorSurface?.selectionStart()?.line?.plus(1), selection, python)
        val resolved = resolveDebugVariables(configuration.arguments, variables).asJsonObject
        val arguments = when {
            node -> nodeDebugArguments(resolved, workspace)
            lldb -> lldbDebugArguments(resolved, workspace)
            else -> pythonDebugArguments(resolved, python, workspace)
        }
        val cwd = arguments.get("cwd")?.takeIf { it.isJsonPrimitive }?.asString ?: workspace
        debugState = DebugState.Starting
        debugConsole.clear()
        debugOutputOpen = null
        val what = if (attach) {
            val connect = arguments.getAsJsonObject("connect")
            "Attaching to ${connect?.get("host")?.asString ?: "localhost"}:${connect?.get("port")?.asString ?: "?"}"
        } else {
            val program = arguments.get("program")?.asString?.substringAfterLast('/') ?: arguments.get("module")?.asString ?: configuration.name
            when {
                node -> "Launching $program with Node.js"
                lldb -> "Launching $program with CodeLLDB"
                else -> "Launching $program with $python"
            }
        }
        debugConsole.add(DebugConsoleLine("${configuration.name}: $what", DebugConsoleLine.Kind.Info))
        panelVisible = true
        panelTab = PanelTab.Debug
        // The compact layout shows the panel's tabs under Terminal.
        compactDestination = CompactDestination.Terminal
        val adapter = DapClient(
            vfs,
            when {
                node -> DapClient.JS_DEBUG_TOOL
                lldb -> DapClient.CODELLDB_TOOL
                else -> DapClient.DEBUGPY_TOOL
            },
        )
        debugger = adapter
        childDebugger = null
        // js-debug is a server: this session starts the program, which then gets a session of its own on the same port.
        val port = (41_000..48_999).random()
        adapter.reverseRequestHandler = if (node) { command, request -> command == "startDebugging" && startProgramSession(port, cwd, request) } else null
        adapter.eventListener = { event, body -> post { onDebugEvent(adapter, event, body) } }
        adapter.exitListener = { message -> post { if (debugState != DebugState.Idle && debugger === adapter) endDebugSession(message) } }
        // Attaching to `debugpy --listen`: the program's own adapter is the server; avf-debugpy joins the app to it.
        val connect = arguments.getAsJsonObject("connect")?.takeIf { !node && attach }
        val adapterArgs = when {
            node -> listOf("serve", port.toString())
            lldb -> listOf("--settings", lldbAdapterSettings(resolved).toString())
            connect != null -> listOf("--connect", connect.get("host")?.asString ?: "localhost", connect.get("port")?.asString ?: "5678")
            else -> emptyList()
        }
        adapter.start(cwd, adapterArgs)
            .thenCompose {
                val adapterId = when {
                    node -> "pwa-node"
                    lldb -> "lldb"
                    else -> "debugpy"
                }
                adapter.request("initialize", dapInitializeArguments(adapterId, startDebugging = node))
            }
            .thenCompose { capabilities ->
                debugCapabilities = capabilities
                // debugpy answers `launch` (and `attach`) only after configurationDone, which `initialized` triggers.
                adapter.request(configuration.request, arguments, timeoutSeconds = null)
            }
            .whenComplete { _, error ->
                post {
                    if (error != null && debugState != DebugState.Idle) {
                        val message = generateSequence(error) { it.cause }.last().message.orEmpty()
                        endDebugSession("${if (attach) "Attach" else "Launch"} failed: $message")
                        // js-debug or CodeLLDB isn't in the guest yet: offer it, then start again.
                        missingDependencyIn(message)?.takeIf { it in GuestDependency.debuggers && dialog == null }?.let { dependency ->
                            val reason = if (dependency == GuestDependency.JsDebug) {
                                "Debugging Node.js needs ${dependency.label}."
                            } else {
                                "Debugging C, C++ and Rust needs CodeLLDB, which isn't in the guest yet."
                            }
                            offerInstall(dependency, reason) { startDebugging(configuration, built) }
                        }
                    } else if (debugState == DebugState.Starting) {
                        debugState = DebugState.Running
                    }
                }
            }
    }

    /**
     * The build a C/C++ or Rust configuration runs first, in a terminal you can follow, as VS
     * Code's pre-launch task: gcc/g++ on the active file, or `cargo build` in its crate. The
     * session starts when it succeeds; the terminal stays open with the errors when it fails.
     */
    private fun buildForDebugging(configuration: DebugConfiguration, document: DocumentSession) {
        if (document.dirty) saveActiveDocument()
        if (configuration.name == C_CURRENT_FILE) {
            runDebugBuild(configuration, cBuildCommand(document.path), configuration)
            return
        }
        val root = workspaceRoot?.trimEnd('/') ?: return
        status = "Looking for the crate's Cargo.toml"
        findCargoManifest(document.path.substringBeforeLast('/'), root) { manifest ->
            if (manifest == null) {
                status = "No Cargo.toml above ${document.path.substringAfterLast('/')} in the workspace; $RUST_CARGO_PROJECT builds Cargo projects"
                return@findCargoManifest
            }
            repository.readBytes(manifest, MAX_SNIPPET_FILE_BYTES).whenComplete { bytes, _ ->
                post {
                    val name = bytes?.let { cargoPackageName(String(it, Charsets.UTF_8)) }
                    if (name == null) {
                        status = "$manifest names no [package]; $RUST_CARGO_PROJECT debugs a package's binary"
                        return@post
                    }
                    val crate = manifest.substringBeforeLast('/')
                    val launch = configuration.arguments.deepCopy().apply {
                        if (!has("program")) addProperty("program", "$crate/target/debug/$name")
                        if (!has("cwd")) addProperty("cwd", crate)
                    }
                    val quoted = "'" + crate.replace("'", "'\\''") + "'"
                    runDebugBuild(configuration, "cd $quoted && cargo build", configuration.copy(arguments = launch))
                }
            }
        }
    }

    private fun runDebugBuild(configuration: DebugConfiguration, command: String, then: DebugConfiguration) {
        status = "Building for ${configuration.name}…"
        newTerminal("$command && exit", onExit = { code ->
            post {
                if (code == 0) {
                    startDebugging(then, built = true)
                } else {
                    status = "The build failed; the terminal shows why"
                }
            }
        })
    }

    /** The closest Cargo.toml from [directory] up to [root]. */
    private fun findCargoManifest(directory: String, root: String, found: (String?) -> Unit) {
        val candidate = "${directory.trimEnd('/')}/Cargo.toml"
        files.stat(candidate).whenComplete { _, missing ->
            post {
                when {
                    missing == null -> found(candidate)
                    directory.trimEnd('/') == root || !directory.startsWith(root) -> found(null)
                    else -> findCargoManifest(directory.substringBeforeLast('/'), root, found)
                }
            }
        }
    }

    /** js-debug's `startDebugging`: the program's own session, on the server's [port]; true when it starts. */
    private fun startProgramSession(port: Int, cwd: String, request: JsonObject): Boolean {
        val configuration = request.getAsJsonObject("configuration") ?: return false
        if (childDebugger != null) return false
        val child = DapClient(vfs, DapClient.JS_DEBUG_TOOL)
        childDebugger = child
        val kind = request.get("request")?.asString ?: "launch"
        child.eventListener = { event, body -> post { onDebugEvent(child, event, body) } }
        child.exitListener = { message -> post { if (childDebugger === child && debugState != DebugState.Idle) endDebugSession(message) } }
        child.start(cwd, listOf("connect", port.toString()))
            .thenCompose { child.request("initialize", dapInitializeArguments("pwa-node", startDebugging = true)) }
            .thenCompose { capabilities ->
                debugCapabilities = capabilities
                child.request(kind, configuration, timeoutSeconds = null)
            }
            .whenComplete { _, error ->
                if (error != null) post { if (childDebugger === child) endDebugSession("The program's session failed: ${generateSequence(error) { it.cause }.last().message}") }
            }
        return true
    }

    private fun onDebugEvent(client: DapClient, event: String, body: JsonObject) {
        if (client !== debugger && client !== childDebugger) return
        when (event) {
            "initialized" -> {
                CompletableFuture.allOf(*breakpoints.keys.toList().map { sendBreakpoints(it, client) }.toTypedArray())
                    .thenCompose {
                        client.request("setExceptionBreakpoints", JsonObject().apply {
                            add("filters", com.google.gson.JsonArray().apply { add("uncaught") })
                        })
                    }
                    .thenCompose { client.request("configurationDone") }
                    .whenComplete { _, error -> if (error != null) post { endDebugSession("Debugger setup failed: ${error.message}") } }
            }
            "stopped" -> {
                val threadId = body.get("threadId")?.asInt ?: return
                debugState = DebugState.Stopped(threadId, body.get("reason")?.asString ?: "pause", body.get("description")?.asString)
                loadStack(threadId)
            }
            "continued" -> clearPausedState(DebugState.Running)
            "output" -> {
                val category = body.get("category")?.asString ?: "console"
                if (category == "telemetry") return
                val text = body.get("output")?.asString ?: return
                val kind = if (category == "stderr") DebugConsoleLine.Kind.Error else DebugConsoleLine.Kind.Output
                debugOutputOpen = appendDebugOutput(debugConsole, text, kind, category, debugOutputOpen)
                if (debugConsole.size > 2_000) debugConsole.removeRange(0, debugConsole.size - 2_000)
            }
            "exited" -> {
                // CodeLLDB says so itself ("Process exited with code 0."); debugpy and js-debug don't.
                val said = debugConsole.takeLast(3).any { it.text.startsWith("Process exited with code") }
                if (!said) debugConsole.add(DebugConsoleLine("Process exited with code ${body.get("exitCode")?.asInt ?: "?"}", DebugConsoleLine.Kind.Info))
            }
            "terminated" -> endDebugSession(null)
        }
    }

    private fun loadStack(threadId: Int) {
        session.request("stackTrace", JsonObject().apply {
            addProperty("threadId", threadId)
            addProperty("startFrame", 0)
            addProperty("levels", 50)
        }).whenComplete { body, error ->
            post {
                if (error != null) {
                    status = "Debugger: ${error.message}"
                    return@post
                }
                debugFrames.clear()
                debugFrames.addAll(parseStackFrames(body))
                debugFrames.firstOrNull { it.path != null }?.let(::selectFrame)
            }
        }
    }

    fun selectFrame(frame: DebugFrame) {
        selectedFrameId = frame.id
        debugInlineValues = null
        frame.path?.let { path ->
            executionPoint = path to frame.line
            navigateToLocation(LanguageLocation(java.net.URI("file", "", path, null).toASCIIString(), lspRange(frame.line - 1, (frame.column - 1).coerceAtLeast(0))))
        }
        refreshWatches()
        session.request("scopes", JsonObject().apply { addProperty("frameId", frame.id) }).whenComplete { body, error ->
            post {
                debugVariables.clear()
                if (error != null || selectedFrameId != frame.id) return@post
                val scopes = parseScopes(body)
                debugVariables.addAll(scopes)
                // Locals open by default, as in VS Code; their values go into the editor too.
                scopes.firstOrNull()?.let { locals ->
                    locals.expanded = true
                    loadChildren(locals) { if (selectedFrameId == frame.id) showInlineValues(frame, locals.children) }
                }
            }
        }
    }

    /** Expands or collapses a scope or variable, loading its children the first time. */
    fun toggleVariable(variable: DebugVariable) {
        if (variable.reference <= 0) return
        variable.expanded = !variable.expanded
        if (variable.expanded && variable.children.isEmpty()) loadChildren(variable)
    }

    private fun loadChildren(variable: DebugVariable, then: (() -> Unit)? = null) {
        val reference = variable.reference
        session.request("variables", JsonObject().apply { addProperty("variablesReference", reference) }).whenComplete { body, error ->
            post {
                if (error != null) return@post
                variable.children.clear()
                variable.children.addAll(parseVariables(body, variable.depth + 1, reference))
                then?.invoke()
            }
        }
    }

    /** `debug.inlineValues`: the frame's locals beside the lines of its function, up to the paused one. */
    private fun showInlineValues(frame: DebugFrame, locals: List<DebugVariable>) {
        val path = frame.path
        if (!settings.debugInlineValues || path == null) {
            debugInlineValues = null
            return
        }
        val lines = documents.firstOrNull { it.path == path }?.text?.lines() ?: return
        debugInlineValues = path to inlineDebugValues(lines, frame.line - 1, locals.associate { it.name to it.value })
    }

    /** Set Value on a variable in the paused frame (the adapter must support setVariable). */
    fun editVariable(variable: DebugVariable) {
        if (variable.parentReference <= 0 || debugState !is DebugState.Stopped) return
        if (debugCapabilities?.get("supportsSetVariable")?.asBoolean != true) {
            status = "This debugger can't change values"
            return
        }
        dialog = WorkbenchDialog.SetVariable(variable)
    }

    fun setVariableValue(variable: DebugVariable, value: String) {
        dialog = null
        session.request("setVariable", JsonObject().apply {
            addProperty("variablesReference", variable.parentReference)
            addProperty("name", variable.name)
            addProperty("value", value)
        }).whenComplete { body, error ->
            post {
                if (error != null) {
                    status = "Couldn't set ${variable.name}: ${(error.cause ?: error).message}"
                    return@post
                }
                variable.value = body.get("value")?.asString ?: value
                variable.reference = body.get("variablesReference")?.asInt ?: 0
                variable.children.clear()
                variable.expanded = false
                status = "${variable.name} = ${variable.value}"
                // Other names may show the same object; watches and inline values read it again.
                refreshWatches()
                val frame = debugFrames.firstOrNull { it.id == selectedFrameId }
                val locals = debugVariables.firstOrNull()
                if (frame != null && locals != null) showInlineValues(frame, locals.children)
            }
        }
    }

    /** Debug console input: evaluated in the selected frame (or globally while running). */
    fun evaluateInDebugConsole(expression: String) {
        if (expression.isBlank()) return
        debugConsole.add(DebugConsoleLine("> $expression", DebugConsoleLine.Kind.Input))
        if (!session.isStarted) {
            debugConsole.add(DebugConsoleLine("Start debugging (F5) to evaluate expressions", DebugConsoleLine.Kind.Info))
            return
        }
        session.request("evaluate", JsonObject().apply {
            addProperty("expression", expression)
            selectedFrameId?.let { addProperty("frameId", it) }
            addProperty("context", "repl")
        }).whenComplete { body, error ->
            post {
                debugConsole.add(
                    if (error != null) {
                        DebugConsoleLine(error.cause?.message ?: error.message ?: "Evaluation failed", DebugConsoleLine.Kind.Error)
                    } else {
                        DebugConsoleLine(body.get("result")?.asString.orEmpty(), DebugConsoleLine.Kind.Result)
                    },
                )
                // An assignment in the console can change what the watches show.
                if (error == null) refreshWatches()
            }
        }
    }

    fun debugStep(command: String) {
        val stopped = debugState as? DebugState.Stopped ?: return
        session.request(command, JsonObject().apply { addProperty("threadId", stopped.threadId) })
    }

    fun pauseDebugging() {
        if (debugState != DebugState.Running) return
        session.request("pause", JsonObject().apply { addProperty("threadId", 0) })
    }

    fun stopDebugging() {
        if (debugState == DebugState.Idle) return
        // An attached program keeps running when the session ends (VS Code's Disconnect).
        val attached = debugConsole.firstOrNull()?.text?.contains(": Attaching to ") == true
        session.request("disconnect", JsonObject().apply { addProperty("terminateDebuggee", !attached) }, timeoutSeconds = 5)
            .whenComplete { _, _ -> post { endDebugSession(null) } }
    }

    fun restartDebugging() {
        if (debugState == DebugState.Idle) {
            startOrContinueDebugging()
            return
        }
        session.request("disconnect", JsonObject().apply { addProperty("terminateDebuggee", true) }, timeoutSeconds = 5)
            .whenComplete { _, _ ->
                post {
                    endDebugSession(null)
                    startOrContinueDebugging()
                }
            }
    }

    private fun clearPausedState(next: DebugState) {
        debugState = next
        debugFrames.clear()
        debugVariables.clear()
        selectedFrameId = null
        executionPoint = null
        debugInlineValues = null
        refreshWatches()
    }

    private fun endDebugSession(message: String?) {
        // Stop ends it, then the adapter's own `terminated` arrives: the session ends once.
        if (debugState == DebugState.Idle && !debugger.isStarted && childDebugger == null) return
        message?.let { debugConsole.add(DebugConsoleLine(it, DebugConsoleLine.Kind.Error)) }
        clearPausedState(DebugState.Idle)
        childDebugger?.stop()
        childDebugger = null
        debugger.stop()
        debugCapabilities = null
        debugConsole.add(DebugConsoleLine("Debug session ended", DebugConsoleLine.Kind.Info))
    }

    /** Lists guest Python environments (via the Jupyter bridge's discovery) and saves the choice. */
    fun chooseInterpreter(then: (() -> Unit)? = null) {
        val workspace = workspaceRoot ?: run {
            status = "Connect to a guest to choose a Python interpreter"
            return
        }
        status = "Looking for Python environments…"
        val discovery = KernelClient(vfs)
        discovery.launch(workspace).thenCompose { discovery.kernelSpecs() }.whenComplete { found, error ->
            discovery.stop()
            post {
                val options = buildList {
                    found?.specs?.forEach { spec -> spec.python?.let { add("${spec.displayName} (${it})" to it) } }
                    found?.installable?.forEach { add("${it.label} (${it.python})" to it.python) }
                    add("python3 on the daemon's PATH" to "python3")
                }.distinctBy { it.second }
                status = if (error != null) "Python discovery failed (${error.message}); pick python3 or set python.defaultInterpreterPath"
                else "Choose a Python interpreter"
                checkGuestTools {
                    val setup = buildList {
                        if (options.none { "/.venv/" in it.second }) add(EnvironmentSetup.CreateVenv)
                        if (guestTool(GuestDependency.Conda) == DependencyState.Missing) add(EnvironmentSetup.Install(GuestDependency.Conda))
                    }
                    dialog = WorkbenchDialog.InterpreterPicker(options, then, setup)
                }
            }
        }
    }

    /** A picker row that adds an environment; the picker opens again once it exists. */
    fun setUpEnvironment(setup: EnvironmentSetup, then: (() -> Unit)?) {
        dialog = null
        when (setup) {
            is EnvironmentSetup.Install -> offerInstall(setup.dependency) { chooseInterpreter(then) }
            EnvironmentSetup.CreateVenv -> {
                status = "Creating ~/.venv…"
                newTerminal(createVenvCommand("python3", guestTool(GuestDependency.Uv) is DependencyState.Found) + " && exit", onExit = { code ->
                    post {
                        if (code == 0) chooseInterpreter(then) else status = "~/.venv wasn't created; the terminal shows why"
                    }
                })
            }
        }
    }

    fun selectInterpreter(path: String, then: (() -> Unit)?) {
        dialog = null
        val changed = path != settings.pythonInterpreter
        updateSetting(WorkbenchSettings.PYTHON_INTERPRETER, path)
        status = "Python interpreter: $path"
        // The language server reads the environment at start, so it starts again with the new one.
        if (changed) restartLanguageServer("python")
        then?.invoke()
    }

    /** Breakpoints, the paused line and problem dots beside the line numbers of [path]'s editor. */
    private var shownLineMarks: LineMarks? = null

    fun refreshLineMarks(path: String? = activePath) {
        if (path == null || path != activePath) return
        val surface = editorSurface ?: return
        val marks = LineMarks(
            breakpoints = breakpoints[path].orEmpty().map { it - 1 }.toSet(),
            conditionalBreakpoints = breakpointOptions[path].orEmpty().filterValues { !it.isPlain && !it.isLogpoint }.keys.map { it - 1 }.toSet(),
            logpoints = breakpointOptions[path].orEmpty().filterValues { it.isLogpoint }.keys.map { it - 1 }.toSet(),
            pausedLine = executionPoint?.takeIf { it.first == path }?.second?.minus(1),
            problems = if (settings.problemUnderlines) editorProblemLines else emptyMap(),
        )
        val changed = marks != shownLineMarks
        shownLineMarks = marks
        surface.setLineMarks(marks)
        // A first mark widens the gutter, which moves the text: the overlays drawn at text positions follow.
        if (changed) mainHandler.postDelayed({ editorViewportTick++ }, 50)
    }

    private fun lspRange(line: Int, character: Int) = JsonObject().apply {
        val position = JsonObject().apply {
            addProperty("line", line)
            addProperty("character", character)
        }
        add("start", position)
        add("end", position)
    }

    // Guest dependencies ------------------------------------------------------------------------

    /** What the guest has of each tool an IDE feature needs; Unknown until checked. */
    var guestTools by mutableStateOf<Map<GuestDependency, DependencyState>>(emptyMap())
        private set

    fun guestTool(dependency: GuestDependency): DependencyState = guestTools[dependency] ?: DependencyState.Unknown

    /** Asks the daemon which tools exist; [then] runs once the answer (or the failure) is in. */
    fun checkGuestTools(then: (() -> Unit)? = null) {
        vfs.probeCommands(GuestDependency.allCommands).whenComplete { paths, error ->
            post {
                guestTools = if (error != null) emptyMap() else dependencyStates(paths)
                then?.invoke()
            }
        }
    }

    /** Asks before installing [dependency]; [reason] says what needs it, [then] runs after a successful install. */
    fun offerInstall(dependency: GuestDependency, reason: String? = null, then: (() -> Unit)? = null) {
        dialog = WorkbenchDialog.InstallDependency(dependency, reason, then)
    }

    /** Installs in a visible terminal, checks the guest again, then continues with [then]. */
    fun installDependency(dependency: GuestDependency, then: (() -> Unit)? = null) {
        if (dialog is WorkbenchDialog.InstallDependency) dialog = null
        status = "Installing ${dependency.label}…"
        newTerminal(installCommand(dependency), onExit = { code ->
            post {
                checkGuestTools {
                    if (code == 0) {
                        status = "${dependency.label} installed"
                        then?.invoke()
                    } else {
                        status = "${dependency.label} wasn't installed; the terminal shows why"
                    }
                }
            }
        })
    }

    /** Asks before removing [dependency] with the catalog's uninstall (Settings → Guest tools → Remove). */
    fun offerRemove(dependency: GuestDependency) {
        val command = dependency.remove ?: return
        dialog = WorkbenchDialog.GuestCommand(
            title = "Remove ${dependency.label}?",
            text = "This removes ${dependency.label} from the guest, with what it installed, and unregisters it. " +
                "${dependency.usedFor} stops working until it is installed again; Nookra IDE offers it then. " +
                "It runs in a new terminal.",
            command = command,
            done = "${dependency.label} removed",
            then = {
                // Its server would keep running from deleted files; the next file of its language offers it again.
                OtherLanguageServer.entries.filter { it.dependency == dependency }.forEach { server ->
                    languageClients[server.id]?.takeIf { it.isStarted }?.stop()
                }
                offeredServerInstalls.remove(dependency)
                checkGuestTools()
            },
        )
    }

    /** Where /tmp lives in the guest, when the daemon reports it. */
    val tmpPlacement: TmpPlacement?
        get() = guestStats?.let { tmpPlacement(it.tmpInMemory, it.tmpMountMasked) }

    /** Offers to keep /tmp on disk (or back in memory) from the next guest restart. */
    fun offerTmpPlacement(toDisk: Boolean) {
        dialog = if (toDisk) {
            WorkbenchDialog.GuestCommand(
                title = "Move /tmp to disk?",
                text = "/tmp is a tmpfs in the guest's memory, so big installs can fail with \"No space left on device\" " +
                    "and its files cost the tablet RAM. This masks systemd's tmp.mount: from the next guest restart " +
                    "/tmp is a folder on the guest's disk. It runs in a new terminal; enter your password if sudo asks.",
                command = TMP_TO_DISK_COMMAND,
                done = "/tmp moves to disk when the guest restarts (close Linux Terminal and open it again)",
            )
        } else {
            WorkbenchDialog.GuestCommand(
                title = "Keep /tmp in memory?",
                text = "This unmasks systemd's tmp.mount, so /tmp is a tmpfs in memory again from the next guest restart. " +
                    "It runs in a new terminal; enter your password if sudo asks.",
                command = TMP_TO_MEMORY_COMMAND,
                done = "/tmp goes back to memory when the guest restarts",
            )
        }
    }

    /** The port forwarding fix's state in the guest, when the daemon reports it. */
    val forwarderFix: ForwarderFix?
        get() = guestStats?.let { forwarderFix(it.forwarderFixInstalled, it.forwarderFixActive) }

    /** Offers to install (or remove) the fix for Linux Terminal's port forwarder. */
    fun offerForwarderFix(install: Boolean) {
        dialog = if (install) {
            WorkbenchDialog.GuestCommand(
                title = "Fix Linux Terminal's port forwarding?",
                text = "Linux Terminal's port forwarder in the guest exits when a program names a process or thread with " +
                    "a space (Python 3.14 names threads like \"Thread-1 (run)\"). From then on the app can't reach the " +
                    "guest until it restarts. This diverts /usr/sbin/tcpstates-libbpf, the tool the forwarder reads, and " +
                    "puts a small wrapper in its place that joins such names with \"_\". It takes effect when the guest " +
                    "restarts, and Undo puts the original back. It runs in a new terminal; enter your password if sudo asks.",
                command = FORWARDER_FIX_COMMAND,
                done = "Port forwarding fix installed; it takes effect when the guest restarts (close Linux Terminal and open it again)",
            )
        } else {
            WorkbenchDialog.GuestCommand(
                title = "Remove the port forwarding fix?",
                text = "This puts the original /usr/sbin/tcpstates-libbpf back from the next guest restart. Linux Terminal's " +
                    "forwarder can then stop again when a thread name has a space. It runs in a new terminal.",
                command = FORWARDER_UNDO_COMMAND,
                done = "Port forwarding fix removed; the original is back when the guest restarts",
            )
        }
    }

    fun runGuestCommand(command: WorkbenchDialog.GuestCommand) {
        if (dialog == command) dialog = null
        newTerminal("${command.command} && exit", onExit = { code ->
            post {
                status = if (code == 0) command.done else "The command didn't finish; the terminal shows why"
                if (code == 0) command.then?.invoke()
            }
        })
    }

    // Source control ----------------------------------------------------------------------------

    var gitStatus by mutableStateOf<GitResult.Status?>(null)
        private set
    /** Set when the workspace isn't a repository (offer Init/Clone) or Git failed to run. */
    var gitProblem by mutableStateOf<String?>(null)
        private set
    var gitNotARepository by mutableStateOf(false)
        private set
    /** Git itself is missing from the guest (the check said so, or Git couldn't be started). */
    val gitMissing: Boolean
        get() = guestTool(GuestDependency.Git) == DependencyState.Missing ||
            gitProblem?.let(::missingDependencyIn) == GuestDependency.Git
    /** Label of the Git operation in flight, shown in the view. */
    var gitBusy by mutableStateOf<String?>(null)
        private set
    var commitMessage by mutableStateOf("")

    private fun runGit(label: String?, operation: GitOperation, then: (GitResult) -> Unit = {}) {
        val repo = guestWorkspace
        if (repo == null || !vfs.isConnected()) {
            // Only when asked for: background refreshes (after a save, offline) stay quiet.
            if (label != null) status = if (deviceWorkspace) "Git runs in the guest; a device folder has no Git here" else "Connect to a guest to use Git"
            return
        }
        if (label != null) gitBusy = label
        vfs.git(repo, operation) { event ->
            post {
                when (event) {
                    is GitEvent.Progress -> status = listOfNotNull(label, event.phase, event.percent?.let { "$it%" }).joinToString(" · ")
                    is GitEvent.Prompt -> dialog = WorkbenchDialog.GitPrompt(event)
                    else -> Unit
                }
            }
        }.whenComplete { result, error ->
            post {
                if (label != null) gitBusy = null
                if (dialog is WorkbenchDialog.GitPrompt) dialog = null
                if (error != null) {
                    val message = generateSequence(error) { it.cause }.last().message ?: "Git failed"
                    if (operation is GitOperation.Status) {
                        gitStatus = null
                        gitNotARepository = "not a git repository" in message.lowercase()
                        gitProblem = if (gitNotARepository) null else message
                    } else {
                        status = "Git: $message"
                    }
                    return@post
                }
                then(result)
                val readOnly = operation is GitOperation.Status || operation is GitOperation.DiffFile || operation is GitOperation.Branches ||
                    operation is GitOperation.Log || operation is GitOperation.Show || operation is GitOperation.ShowCommit ||
                    operation is GitOperation.Blame || (operation is GitOperation.Stash && operation.op == StashOperation.List)
                if (!readOnly) {
                    refreshGitStatus()
                    if (gitHistoryOpen) loadGitHistory()
                    activePath?.let { path -> if (settings.gitBlame) loadBlame(path) }
                }
            }
        }
    }

    // Merge conflicts ---------------------------------------------------------------------------

    /** The conflicts Git left in the active file, for the editor's actions over them. */
    fun activeConflicts(): List<MergeConflict> {
        editRevision
        documentRevision
        val document = activeDocument?.takeUnless { it.binary } ?: return emptyList()
        return conflictsCache.of(document.text) { text -> if ("<<<<<<<" !in text) emptyList() else findConflicts(text) }
    }

    // The overlays ask on every frame while the editor scrolls; the text changes far less often.
    private val conflictsCache = TextCache<List<MergeConflict>>()
    private val pythonCellsCache = TextCache<List<PythonCell>>()

    /** Accept Current, Incoming or Both for one conflict (VS Code's actions above it). */
    fun resolveConflict(conflict: MergeConflict, choice: ConflictChoice) = resolveConflicts(listOf(conflict), choice)

    /** For all conflicts in the file ("Accept All Current/Incoming/Both"). */
    fun resolveAllConflicts(choice: ConflictChoice) = resolveConflicts(activeConflicts(), choice)

    private fun resolveConflicts(conflicts: List<MergeConflict>, choice: ConflictChoice) {
        val document = activeDocument ?: return
        if (conflicts.isEmpty()) {
            status = "No merge conflicts in ${document.path.substringAfterLast('/')}"
            return
        }
        val lines = document.text.split('\n')
        val edits = conflicts.map { conflict ->
            val replacement = conflictResolution(document.text, conflict, choice)
            if (conflict.end + 1 < lines.size) {
                LspTextEdit(LspRange(LspPosition(conflict.start, 0), LspPosition(conflict.end + 1, 0)), replacement.joinToString("") { "$it\n" })
            } else {
                LspTextEdit(LspRange(LspPosition(conflict.start, 0), LspPosition(conflict.end, lines[conflict.end].length)), replacement.joinToString("\n"))
            }
        }
        if (editorHost.isOpen(document.path)) {
            editorHost.applyEdits(document.path, edits)
        } else {
            document.updateText(applyLspTextEdits(document.text, edits))
            onDocumentEdited(document)
        }
        documentRevision++
        val left = findConflicts(document.text).size
        status = if (left == 0) {
            "No conflicts left in ${document.path.substringAfterLast('/')}; save it and stage it in Source Control to mark it resolved"
        } else {
            "$left conflict${if (left == 1) "" else "s"} left"
        }
    }

    /** Moves the cursor to the next (or previous) conflict, wrapping around. */
    fun goToConflict(forward: Boolean) {
        val conflicts = activeConflicts()
        val surface = editorSurface
        if (conflicts.isEmpty() || surface == null) {
            status = "No merge conflicts in this file"
            return
        }
        val line = cursorPosition?.line ?: 0
        val target = if (forward) conflicts.firstOrNull { it.start > line } ?: conflicts.first()
        else conflicts.lastOrNull { it.start < line } ?: conflicts.last()
        surface.moveCursor(LspPosition(target.start, 0))
    }

    /**
     * Explorer's marks by absolute path: Git state (`git.decorations.enabled`) and problems
     * (`problems.decorations.enabled`) on files, and the most important of them on folders.
     */
    val explorerMarks: Map<String, FileDecoration> by derivedStateOf {
        val root = workspaceRoot ?: return@derivedStateOf emptyMap()
        val problems = HashMap<String, Pair<Int, Int>>()
        if (settings.problemDecorations) {
            diagnostics.forEach { diagnostic ->
                val path = runCatching { java.net.URI(diagnostic.uri).path }.getOrNull() ?: return@forEach
                val (errors, warnings) = problems[path] ?: (0 to 0)
                when (diagnostic.severity ?: 1) {
                    1 -> problems[path] = errors + 1 to warnings
                    2 -> problems[path] = errors to warnings + 1
                }
            }
        }
        explorerDecorations(root, gitStatus?.entries.orEmpty(), problems, settings.gitDecorations, settings.problemDecorations)
    }

    fun refreshGitStatus() = runGit(null, GitOperation.Status) { result ->
        gitStatus = result as? GitResult.Status
        gitNotARepository = false
        gitProblem = null
    }

    fun stageFiles(paths: List<String>) {
        if (paths.isNotEmpty()) runGit("Staging", GitOperation.Stage(paths))
    }

    fun unstageFiles(paths: List<String>) {
        if (paths.isNotEmpty()) runGit("Unstaging", GitOperation.Unstage(paths))
    }

    /** Discarding is destructive (untracked files are deleted), so it is confirmed first. */
    fun requestDiscard(entries: List<GitStatusEntry>) {
        if (entries.isEmpty()) return
        dialog = WorkbenchDialog.GitConfirmDiscard(entries.map { it.path }, entries.count { it.status == GitFileStatus.Untracked })
    }

    fun discardFiles(paths: List<String>) {
        dialog = null
        runGit("Discarding", GitOperation.Discard(paths)) { status = "Discarded ${paths.size} file${if (paths.size == 1) "" else "s"}" }
    }

    /** Commits what is staged; with nothing staged it stages every change first (VS Code's smart commit). */
    fun commit() {
        val message = commitMessage.trim()
        val current = gitStatus ?: return
        if (message.isEmpty()) {
            status = "Write a commit message first"
            return
        }
        val doCommit = {
            runGit("Committing", GitOperation.Commit(message)) {
                commitMessage = ""
                status = "Committed: ${message.lineSequence().first()}"
            }
        }
        if (current.entries.none { it.staged }) {
            val all = current.entries.filter { it.unstaged }.map { it.path }
            if (all.isEmpty()) {
                status = "Nothing to commit"
                return
            }
            runGit("Staging", GitOperation.Stage(all)) { doCommit() }
        } else {
            doCommit()
        }
    }

    fun showGitDiff(entry: GitStatusEntry, staged: Boolean, closeIfEmpty: Boolean = false) {
        // A conflicted file opens in the editor, where each conflict has its Accept actions.
        if (entry.status == GitFileStatus.Untracked || entry.status == GitFileStatus.Conflicted) {
            workspaceRoot?.let { openPath("${it.trimEnd('/')}/${entry.path}") }
            return
        }
        runGit(null, GitOperation.DiffFile(entry.path, staged)) { result ->
            val diff = result as? GitResult.Diff ?: return@runGit
            if (diff.patch.isBlank() && closeIfEmpty) {
                if (dialog is WorkbenchDialog.GitDiff) dialog = null
                return@runGit
            }
            dialog = WorkbenchDialog.GitDiff(
                "${entry.path.substringAfterLast('/')} (${if (staged) "staged" else "working tree"})",
                diff.patch.ifBlank { "No textual changes." },
                entry,
                staged,
            )
        }
    }

    // Hunks, stashes, history and blame ----------------------------------------------------------

    enum class HunkAction(val label: String, val done: String) {
        Stage("Staging", "Staged the change"),
        Unstage("Unstaging", "Unstaged the change"),
        Discard("Discarding", "Discarded the change"),
    }

    /**
     * Stages, unstages or discards hunk [index] of [diff] (VS Code's Stage/Revert Selected Ranges
     * for one change), then shows what is left of the file's diff on that side.
     */
    fun applyHunk(diff: WorkbenchDialog.GitDiff, index: Int, action: HunkAction) {
        val entry = diff.entry ?: return
        val patch = singleHunkPatch(diff.patch, index) ?: return
        val (cached, reverse) = when (action) {
            HunkAction.Stage -> true to false
            HunkAction.Unstage -> true to true
            HunkAction.Discard -> false to true
        }
        runGit(action.label, GitOperation.ApplyPatch(patch, cached, reverse)) {
            status = action.done
            showGitDiff(entry, diff.staged, closeIfEmpty = true)
        }
    }

    fun stashChanges(includeUntracked: Boolean) =
        runGit("Stashing", GitOperation.Stash(StashOperation.Push(includeUntracked))) { status = "Stashed the changes" }

    /** Git: Stashes: the list, with Apply, Pop and Drop. */
    fun showStashes() = runGit(null, GitOperation.Stash(StashOperation.List)) { result ->
        val stashes = parseStashList((result as? GitResult.Text)?.text.orEmpty())
        if (stashes.isEmpty()) status = "No stashes" else dialog = WorkbenchDialog.GitStashes(stashes)
    }

    fun popLatestStash() = runGit("Popping stash", GitOperation.Stash(StashOperation.Pop(0))) { status = "Popped the latest stash" }

    fun stashAction(index: Int, operation: StashOperation) {
        dialog = null
        val label = when (operation) {
            is StashOperation.Pop -> "Popping stash"
            is StashOperation.Apply -> "Applying stash"
            is StashOperation.Drop -> "Dropping stash"
            else -> null
        }
        runGit(label, GitOperation.Stash(operation)) {
            status = when (operation) {
                is StashOperation.Drop -> "Dropped stash@{$index}"
                else -> "Applied stash@{$index}"
            }
        }
    }

    /** The Source Control view's History section: open, and the commits it shows (newest first). */
    var gitHistoryOpen by mutableStateOf(false)
        private set
    var gitHistory by mutableStateOf<List<GitCommit>?>(null)
        private set

    fun toggleGitHistory() {
        gitHistoryOpen = !gitHistoryOpen
        if (gitHistoryOpen) loadGitHistory()
    }

    private fun loadGitHistory() = runGit(null, GitOperation.Log(limit = 100)) { result ->
        gitHistory = (result as? GitResult.Commits)?.commits.orEmpty()
    }

    /** A commit's message, files and patch. */
    fun showCommit(commit: GitCommit) = runGit(null, GitOperation.ShowCommit(commit.hash)) { result ->
        dialog = WorkbenchDialog.GitDiff("${commit.hash.take(7)} ${commit.subject}", (result as? GitResult.Text)?.text.orEmpty())
    }

    /** Git: View File History (VS Code's Timeline): the active file's commits. */
    fun showFileHistory(path: String? = activePath) {
        val root = workspaceRoot
        if (path == null || root == null || !path.startsWith(root.trimEnd('/') + "/")) {
            status = "Open a file in the workspace to see its history"
            return
        }
        val relative = path.removePrefix(root.trimEnd('/') + "/")
        runGit(null, GitOperation.Log(limit = 200, path = relative)) { result ->
            val commits = (result as? GitResult.Commits)?.commits.orEmpty()
            if (commits.isEmpty()) status = "${relative.substringAfterLast('/')} has no commits yet" else {
                commandFilter = ""
                dialog = WorkbenchDialog.GitFileHistory(relative, commits)
            }
        }
    }

    /** One commit's change to [path] (a timeline pick). */
    fun showFileAtCommit(path: String, commit: GitCommit) = runGit(null, GitOperation.Show(commit.hash, path)) { result ->
        dialog = WorkbenchDialog.GitDiff("${path.substringAfterLast('/')} · ${commit.hash.take(7)} ${commit.subject}", (result as? GitResult.Text)?.text.orEmpty())
    }

    /** The active file's blame by line, for the cursor line's note (`git.blame.editorDecoration.enabled`). */
    var blameLines by mutableStateOf<Map<Int, BlameLine>>(emptyMap())
        private set
    private var blamePath: String? = null

    fun loadBlame(path: String) {
        val root = workspaceRoot ?: return
        if (!settings.gitBlame || !path.startsWith(root.trimEnd('/') + "/") || path in notebooks) {
            blameLines = emptyMap()
            return
        }
        blamePath = path
        runGit(null, GitOperation.Blame(path.removePrefix(root.trimEnd('/') + "/"))) { result ->
            if (blamePath == path) blameLines = parseBlame((result as? GitResult.Text)?.text.orEmpty())
        }
    }

    /** Git: Toggle Blame Editor Decoration. */
    fun toggleBlame() {
        updateSetting(WorkbenchSettings.GIT_BLAME, !settings.gitBlame)
        if (!settings.gitBlame) blameLines = emptyMap()
    }

    /** A file's text as the Git index has it: the base of the editor's change lane (`scm.diffDecorations`). */
    data class GitBaseline(val path: String, val text: String)

    var gitBaseline by mutableStateOf<GitBaseline?>(null)
        private set
    private var gitBaselinePath: String? = null

    /**
     * Rebuilds the change lane's base for [path] from the saved text and its unstaged `git diff`, so no new daemon
     * request is needed. Untracked files get none, as in VS Code; so does a file the diff no longer fits.
     */
    fun loadGitBaseline(path: String) {
        val root = guestWorkspace?.trimEnd('/')?.plus("/")
        val document = documents.firstOrNull { it.path == path }
        val saved = document?.savedText
        val repo = gitStatus
        val relative = root?.let { path.removePrefix(it) }
        if (!settings.diffDecorations || root == null || !path.startsWith(root) || path in notebooks || document?.binary != false ||
            saved == null || repo == null || repo.entries.any { it.path == relative && it.status == GitFileStatus.Untracked }
        ) {
            gitBaselinePath = null
            gitBaseline = null
            return
        }
        gitBaselinePath = path
        runGit(null, GitOperation.DiffFile(relative!!, false)) { result ->
            if (gitBaselinePath != path) return@runGit
            gitBaseline = (result as? GitResult.Diff)?.let { reversePatch(saved, it.patch) }?.let { GitBaseline(path, it) }
        }
    }

    fun answerGitPrompt(prompt: GitEvent.Prompt, answer: String?) {
        dialog = null
        // An empty answer makes Git fail the credential request instead of hanging.
        vfs.answerGitPrompt(prompt.requestId, prompt.promptId, answer.orEmpty())
    }

    fun showBranches() = runGit(null, GitOperation.Branches) { result ->
        (result as? GitResult.Branches)?.let { dialog = WorkbenchDialog.GitBranches(it.branches) }
    }

    fun checkoutBranch(name: String, create: Boolean) {
        dialog = null
        runGit(if (create) "Creating branch" else "Switching branch", GitOperation.Checkout(name, create)) {
            status = "On branch $name"
        }
    }

    fun gitFetch() = runGit("Fetching", GitOperation.Fetch) { status = "Fetched" }

    fun gitPull() = runGit("Pulling", GitOperation.Pull()) { status = "Pulled" }

    /** Pushes, publishing the branch (set upstream) when it has no upstream yet. */
    fun gitPush() {
        val publish = gitStatus?.upstream == null
        runGit(if (publish) "Publishing branch" else "Pushing", GitOperation.Push(setUpstream = publish)) {
            status = if (publish) "Branch published" else "Pushed"
        }
    }

    /** VS Code's Sync: pull, then push. */
    fun gitSync() = runGit("Pulling", GitOperation.Pull()) { gitPush() }

    fun gitInit() = runGit("Initializing", GitOperation.Init) { status = "Initialized a Git repository" }

    fun gitClone(url: String, folder: String) {
        val root = workspaceRoot ?: return
        dialog = null
        runGit("Cloning", GitOperation.Clone(url.trim(), "${root.trimEnd('/')}/${folder.trim()}")) {
            status = "Cloned into ${folder.trim()}"
            loadDirectory(root)
        }
    }

    // Guest setup, pairing and reset detection ----------------------------------------------


    private var wasConnected = false
    private var guestUnreachable by mutableStateOf(false)
    /** The daemon refused this device's token at the last attempt (G22): pairing again is the way back. */
    var pairingRejected by mutableStateOf(false)
        private set
    /** The last attempt's failure when it was neither unreachable nor a refused token. */
    private var connectFailure by mutableStateOf<String?>(null)
    /** The banner said "Hide" to this state; it comes back when the state changes (G22). */
    var connectionBannerHiddenFor by mutableStateOf<ConnectionState?>(null)

    /** Where the app stands with its connection, for the chip, the banner and the Connections dialog (G22). */
    val connectionFacts: ConnectionFacts
        get() {
            val activeProfile = profileId?.let { id -> profiles.firstOrNull { it.id == id } }
            val currentEndpoint = activeRouteEndpoint.ifBlank { endpoint }
            return ConnectionFacts(
                hasConnections = profiles.isNotEmpty(),
                connected = connected,
                // busy is any operation; without a connection, one with somewhere to connect to is the connecting.
                connecting = busy && !connected && endpoint.isNotBlank(),
                name = profileName.ifBlank { if (isTabletGuestEndpoint(endpoint)) "Linux guest" else endpointHost(endpoint) ?: "the computer" },
                tabletGuest = isTabletGuestEndpoint(currentEndpoint),
                stoppedAt = guestStoppedAt?.let { java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it)) },
                unreachable = guestUnreachable,
                forwardingStuck = guestForwardingSuspected,
                pairingRejected = pairingRejected,
                failure = connectFailure,
                workingOffline = offline,
                workingOnDevice = deviceWorkspace || offlineWorkspaceByChoice,
                activeRoute = currentEndpoint.takeIf { it.isNotBlank() }?.let(::connectionRoute),
                routeCount = activeProfile?.allRoutes()?.size ?: 1,
            )
        }
    val connection: ConnectionSummary get() = connectionSummary(connectionFacts)

    /** The Connections dialog's check of the current connection (G22); null until asked. */
    var connectionCheck by mutableStateOf<ConnectionCheck?>(null)
        private set

    /** Checks Linux Terminal, local network/Tailscale state, TCP port, and daemon `/health` (G31, G38). */
    fun checkConnection() {
        val targetEndpoint = endpoint.ifBlank { GUEST_DAEMON_ENDPOINT }
        val target = endpointHostPort(targetEndpoint)
        val tablet = isTabletGuestEndpoint(targetEndpoint)
        val pin = profileFingerprint
        val route = connectionRoute(targetEndpoint)
        val hasTailscaleApp = tailscaleAvailable()
        val headers = accessHeaders(profileId?.let(profileStore::accessCredentials))
        connectionCheck = ConnectionCheck(
            terminalAvailable = if (tablet) linuxTerminalAvailable() else null,
            daemonAnswers = null,
            target = target?.let { "${it.first}:${it.second}" },
            checking = true,
            portOpen = null,
            route = route,
            tailscaleInstalled = hasTailscaleApp,
        )
        io.execute {
            val (vpnActive, onLocalNetwork, onCellularOnly) = probeNetworkFacts()
            val (portOpen, answers) = if (target != null) {
                probeDaemonPort(targetEndpoint, pin, extraHeaders = headers)
            } else {
                false to false
            }
            post {
                connectionCheck = connectionCheck?.copy(
                    daemonAnswers = if (target != null) answers else null,
                    portOpen = if (target != null) portOpen else null,
                    checking = false,
                    vpnActive = vpnActive,
                    onLocalNetwork = onLocalNetwork,
                    onCellularOnly = onCellularOnly,
                )
                if (tablet && !connected && endpoint.ifBlank { GUEST_DAEMON_ENDPOINT } == targetEndpoint) {
                    guestForwardingSuspected = portOpen && !answers
                }
            }
        }
    }

    private fun probeNetworkFacts(): Triple<Boolean, Boolean, Boolean> {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        var hasVpn = false
        var hasLocal = false
        var hasCellular = false
        val activeCaps = manager?.activeNetwork?.let(manager::getNetworkCapabilities)
        if (activeCaps != null) {
            if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) hasVpn = true
            if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) {
                hasLocal = true
            }
            if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) hasCellular = true
        }
        val hasTailscaleAddress = runCatching {
            java.net.NetworkInterface.getNetworkInterfaces()?.asSequence().orEmpty().any { iface ->
                iface.isUp && iface.inetAddresses.asSequence().any { address ->
                    address is java.net.Inet4Address && address.hostAddress?.ipv4InTailscaleRange() == true
                }
            }
        }.getOrDefault(false)
        return Triple(hasVpn || hasTailscaleAddress, hasLocal, hasCellular && !hasLocal)
    }

    // Paired devices, managed from the app (G30) -------------------------------------------------------

    /** The connected daemon's paired devices, once asked; null before, or when it can't list them. */
    var pairedDevices by mutableStateOf<io.github.kinteshi.nookraide.transport.PairedDevices?>(null)
        private set
    var pairedDevicesProblem by mutableStateOf<String?>(null)
        private set
    var pairedDevicesLoading by mutableStateOf(false)
        private set

    /** Whether the connected daemon can list its devices (it's from this batch or later). */
    val managesDevices: Boolean get() = connected && vfs.managesDevices

    fun loadPairedDevices() {
        if (!managesDevices) {
            pairedDevices = null
            return
        }
        pairedDevicesLoading = true
        vfs.listDevices().whenComplete { info, error -> post { onPairedDevices(info, error) } }
    }

    /** Unpairs [device] at the daemon: it has to pair again to connect (this device too, if it's this one). */
    fun revokePairedDevice(device: io.github.kinteshi.nookraide.transport.PairedDevice) {
        val self = device.id == pairedDevices?.thisDevice
        pairedDevicesLoading = true
        vfs.revokeDevice(device.id).whenComplete { info, error ->
            post {
                onPairedDevices(info, error)
                if (error == null && info?.error == null) {
                    status = if (self) "Revoked this device: it has to pair again to connect" else "Revoked ${device.name}"
                }
            }
        }
    }

    private fun onPairedDevices(info: io.github.kinteshi.nookraide.transport.PairedDevices?, error: Throwable?) {
        pairedDevicesLoading = false
        if (error != null) {
            pairedDevicesProblem = generateSequence(error) { it.cause }.last().message ?: "The daemon didn't answer"
            return
        }
        pairedDevices = info
        pairedDevicesProblem = info?.error
    }

    /** Connects to [profile] instead of the current connection. */
    fun switchConnection(profile: io.github.kinteshi.nookraide.transport.ConnectionProfile) {
        requestConnectionSwitch(profile, recent = null)
    }

    private fun requestConnectionSwitch(
        profile: io.github.kinteshi.nookraide.transport.ConnectionProfile,
        recent: RecentWorkspace?,
        askFolder: Boolean = false,
    ) {
        if (profile.id != profileId) {
            val hasUnsaved = hasGuestUnsavedEdits()
            val hasRunning = hasGuestWorkRunning()
            if (hasUnsaved || hasRunning) {
                if (askFolder) askFolderOnConnect = true
                dialog = WorkbenchDialog.ConfirmConnectionSwitch(profile.id, recent, hasUnsaved, hasRunning)
                return
            }
        }
        performConnectionSwitch(profile, recent, askFolder = askFolder)
    }

    private fun hasGuestUnsavedEdits(): Boolean {
        val scope = sessionConnectionId ?: profileId
        return documents.any { it.dirty && it.cacheScope == scope && isGuestPath(it.path) } ||
            notebooks.values.any { it.document.cacheScope == scope && it.notebook.dirty }
    }

    private fun hasGuestWorkRunning(): Boolean =
        connected && (
            terminals.any { !it.exited } || debugState != DebugState.Idle ||
                chatAgentRunning || notebooks.values.any { it.executing.isNotEmpty() || it.kernelState == "Busy" || it.kernelName != null }
            )

    private fun hasWorkspaceWorkRunning(): Boolean =
        connected && (
            debugState != DebugState.Idle || chatAgentRunning ||
                notebooks.values.any { it.executing.isNotEmpty() || it.kernelState == "Busy" || it.kernelName != null }
            )

    /** Disconnects intentionally so the current workspace stays usable on this device (G39). */
    fun requestWorkOffline() {
        if (!connected) {
            updateOfflineByChoice(true)
            scheduledReconnect?.cancel(false)
            scheduledReconnect = null
            dialog = null
            return
        }
        if (hasGuestWorkRunning()) {
            dialog = WorkbenchDialog.ConfirmWorkOffline(hasGuestUnsavedEdits(), hasRunning = true)
            return
        }
        confirmWorkOffline()
    }

    fun confirmWorkOffline() {
        dialog = null
        replacingConnection = true
        updateOfflineByChoice(true)
        updateGuestStoppedAt(null)
        scheduledReconnect?.cancel(false)
        scheduledReconnect = null
        waitingForLinuxTerminal = false
        if (connected) vfs.disconnect()
        status = "Working offline on this device"
    }

    private fun performConnectionSwitch(
        profile: io.github.kinteshi.nookraide.transport.ConnectionProfile,
        recent: RecentWorkspace?,
        askFolder: Boolean = false,
    ) {
        if (recent != null) pendingRecentWorkspace = recent
        val switchingHost = profile.id != profileId || profile.id != sessionConnectionId
        replacingConnection = connected
        if (profile.endpoint != endpoint) forgetMachineExplorer()
        if (recent == null && switchingHost && !deviceWorkspace) workspaceRoot = null
        askFolderOnConnect = recent == null && (askFolder || askFolderOnConnect || switchingHost || workspaceRoot == null)
        autoConnectFallbacks = emptyList()
        selectProfile(profile)
        resetConnectionProblems()
        updateGuestStoppedAt(null)
        updateOfflineByChoice(false)
        connectionCheck = null
        if (recent == null && askFolderOnConnect) {
            dialog = WorkbenchDialog.OpenFolder(
                path = "",
                source = WorkbenchDialog.WorkspacePickerSource.RemoteHost(profile.id),
            )
        }
        requestGuestConnection()
    }

    /** A switch to another connection closes the current one on purpose: not the guest stopping. */
    private var replacingConnection = false

    /**
     * Another machine's folders mean nothing on the next one: Explorer's folder, its open folders and its roots go, so
     * refreshing them doesn't ask the new machine for paths it doesn't serve ("outside the configured project roots").
     */
    private fun forgetMachineExplorer() {
        roots = emptyList()
        if (deviceWorkspace) return
        currentDirectory = ""
        entries = emptyList()
        roots = emptyList()
        expandedFolders.clear()
        folderChildren.clear()
    }

    private fun resetConnectionProblems() {
        // Another connection, or the same one again: its devices are asked for afresh.
        pairedDevices = null
        pairedDevicesProblem = null
        pairingRejected = false
        connectFailure = null
        guestUnreachable = false
        unreachableFailures = 0
        guestForwardingSuspected = false
    }

    /** Saves a connection's name, URL, routes, token and optional Cloudflare Access token (G22, G32, G37). */
    fun saveConnection(
        id: String?,
        name: String,
        url: String,
        newToken: String,
        connect: Boolean,
        clearFingerprint: Boolean = false,
        extraRoutes: List<ProfileRoute>? = null,
        preferredRoute: RoutePreference? = null,
        accessClientId: String? = null,
        accessClientSecret: String? = null,
        clearAccessToken: Boolean = false,
    ) {
        val keptToken = newToken.ifBlank { id?.let(profileStore::token).orEmpty() }
        val fingerprint = if (clearFingerprint) {
            null
        } else {
            profiles.firstOrNull { it.id == id }?.fingerprint?.takeIf { url.trim().startsWith("wss://") }
        }
        io.execute {
            val saved = profileStore.save(
                id,
                name.trim().ifBlank { endpointHost(url) ?: "Connection" },
                url.trim(),
                keptToken,
                fingerprint,
                clearFingerprint = clearFingerprint || !url.trim().startsWith("wss://"),
                extraRoutes = extraRoutes,
                preferredRoute = preferredRoute,
                accessClientId = accessClientId,
                accessClientSecret = accessClientSecret,
                clearAccessToken = clearAccessToken,
            )
            post {
                profiles = profileStore.profiles()
                if (connect || saved.id == profileId) {
                    profiles.firstOrNull { it.id == saved.id }?.let(::selectProfile)
                }
                dialog = WorkbenchDialog.Connect
                if (connect) {
                    replacingConnection = connected
                    askFolderOnConnect = id == null || id != profileId || workspaceRoot == null
                    resetConnectionProblems()
                    updateGuestStoppedAt(null)
                    updateOfflineByChoice(false)
                    requestGuestConnection()
                }
            }
        }
    }

    fun setPreferredRoute(id: String, route: RoutePreference) {
        profileStore.setPreferredRoute(id, route)
        profiles = profileStore.profiles()
    }

    /** The token typed into the editor, for a connection being edited: the saved one stays unless replaced. */
    fun connectionHasToken(id: String?): Boolean = id != null && profiles.firstOrNull { it.id == id }?.hasToken == true

    fun setConnectionAutoConnect(id: String, enabled: Boolean) {
        profileStore.setAutoConnect(id, enabled)
        profiles = profileStore.profiles()
    }

    fun moveConnection(id: String, delta: Int) {
        val current = profiles.indexOfFirst { it.id == id }
        val target = (current + delta).takeIf { current >= 0 && it in profiles.indices } ?: return
        profileStore.reorder(profiles.map { it.id }.toMutableList().apply { add(target, removeAt(current)) })
        profiles = profileStore.profiles()
    }

    /** Pair again: the tablet's setup for its guest, the connection string for a computer. */
    fun pairAgain(profile: io.github.kinteshi.nookraide.transport.ConnectionProfile? = profiles.firstOrNull { it.id == profileId }) {
        if (profile == null || isTabletGuestEndpoint(profile.endpoint)) {
            beginGuestSetup()
        } else {
            pairingError = null
            dialog = WorkbenchDialog.ComputerPairing
        }
    }
    /** Connection refusals in a row; after two, Linux Terminal itself is the likely culprit. */
    private var unreachableFailures = 0
    /** Set when the guest probably runs but Linux Terminal stopped forwarding its port. */
    var guestForwardingSuspected by mutableStateOf(false)
        private set
    /** The connected daemon's version against the one this app carries, when they differ (R6); null otherwise. */
    var daemonVersionNotice by mutableStateOf<DaemonVersionNotice?>(null)
        private set
    /** A notice "Not now" was said to, for this run of the app. */
    private var daemonVersionDismissed: DaemonVersionNotice? = null

    private fun checkDaemonVersion() {
        val guest = vfs.guestDaemonVersion
        val status = daemonVersionStatus(guest, appVersion)
        val notice = if (guest != null && status in setOf(DaemonVersionStatus.Older, DaemonVersionStatus.Newer)) {
            DaemonVersionNotice(guest, appVersion.substringBefore('-'), status)
        } else {
            null
        }
        daemonVersionNotice = notice?.takeIf { it != daemonVersionDismissed }
    }

    fun dismissDaemonVersionNotice() {
        daemonVersionDismissed = daemonVersionNotice
        daemonVersionNotice = null
    }

    /** Copy Diagnostics (R9): versions, device, guest state and recent messages, to the clipboard for a bug report. */
    fun copyDiagnostics() {
        val packageInfo = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val terminal = runCatching { context.packageManager.getPackageInfo(LINUX_TERMINAL_PACKAGE, 0) }.getOrNull()
        val configuration = context.resources.configuration
        val memoryInfo = android.app.ActivityManager.MemoryInfo().also {
            context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(it)
        }
        fun gigabytes(bytes: Long) = String.format(java.util.Locale.ROOT, "%.1f GB", bytes / 1_073_741_824.0)
        val guestDaemon = vfs.guestDaemonVersion
        val info = DiagnosticsInfo(
            appVersion = appVersion,
            versionCode = packageInfo?.longVersionCode ?: 0,
            debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            editor = "Aardink ${BuildConfig.AARDINK_VERSION}",
            android = android.os.Build.VERSION.RELEASE,
            sdk = android.os.Build.VERSION.SDK_INT,
            securityPatch = android.os.Build.VERSION.SECURITY_PATCH,
            device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            abis = android.os.Build.SUPPORTED_ABIS.toList(),
            linuxTerminal = terminal?.let { "${it.versionName} (${it.longVersionCode})" },
            window = "${configuration.screenWidthDp}×${configuration.screenHeightDp} dp, smallest width ${configuration.smallestScreenWidthDp} dp",
            memory = "${gigabytes(memoryInfo.availMem)} free of ${gigabytes(memoryInfo.totalMem)}" +
                if (memoryInfo.lowMemory) ", low" else "",
            connected = connected,
            endpoint = endpoint,
            daemonVersion = guestDaemon,
            daemonStatus = guestDaemon?.let {
                when (daemonVersionStatus(it, appVersion)) {
                    DaemonVersionStatus.Current -> "matches the app"
                    DaemonVersionStatus.Older -> "older than the app's"
                    DaemonVersionStatus.Newer -> "newer than the app's"
                    DaemonVersionStatus.Unknown -> null
                }
            },
            guestStoppedAt = guestStoppedAt?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) },
            languageServers = languageClients.filterValues { it.isStarted }.map { (id, client) ->
                id to if (client.isReady) "ready" else "starting"
            },
            notebooks = notebooks.map { (path, session) -> path.substringAfterLast('/') to session.kernelState },
            recentMessages = outputLog.toList(),
        )
        val report = diagnosticsReport(info, secrets = listOf(token))
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Nookra IDE diagnostics", report))
        status = "Diagnostics copied: paste them in your bug report (read them first; nothing was sent)"
    }

    /** Update: the setup flow, which installs the daemon this app carries and keeps the pairing. */
    fun updateGuestDaemon() {
        val notice = daemonVersionNotice ?: return
        beginGuestSetup(
            "The guest's daemon is ${notice.guest}; this app carries ${notice.app}. Run the command below in Linux Terminal: " +
                "it replaces the daemon and keeps the pairing, and the app reconnects when the daemon restarts.",
        )
    }

    /** When a connected guest went away (its VM or daemon stopped); null while connected or never connected. */
    var guestStoppedAt by mutableStateOf(preferences.getLong(GUEST_STOPPED_AT_KEY, 0L).takeIf { it > 0L })
        private set
    private var reconnectAttempt = 0
    private var scheduledReconnect: ScheduledFuture<*>? = null

    private fun updateGuestStoppedAt(at: Long?) {
        guestStoppedAt = at
        preferences.edit().apply {
            if (at != null) putLong(GUEST_STOPPED_AT_KEY, at) else remove(GUEST_STOPPED_AT_KEY)
        }.apply()
    }

    private fun updateOfflineByChoice(byChoice: Boolean) {
        offlineWorkspaceByChoice = byChoice
        preferences.edit().putBoolean(OFFLINE_BY_CHOICE_KEY, byChoice).apply()
    }

    /**
     * Retries once after a sudden drop (2 s) for brief hiccups, or up to six times while waiting for
     * Linux Terminal to boot a started VM; otherwise stays in the recoverable offline workspace (G39).
     */
    private fun scheduleReconnect() {
        if (offlineWorkspaceByChoice || endpoint.isBlank() || token.isBlank() || scheduledReconnect != null) return
        if (!waitingForLinuxTerminal && (!settings.autoConnect || !profileAutoConnect)) return
        val maxAttempts = if (waitingForLinuxTerminal) 6 else 1
        if (reconnectAttempt >= maxAttempts) return
        val backoff = listOf(2L, 5L, 10L, 20L, 30L, 60L)[reconnectAttempt.coerceAtMost(5)]
        val delay = if (appVisible) backoff.coerceAtMost(FOREGROUND_RECONNECT_CAP_S) else backoff
        reconnectAttempt++
        status = "Guest disconnected; reconnecting in ${delay}s"
        scheduledReconnect = timer.schedule({
            post {
                scheduledReconnect = null
                if (!connected && !busy && !offlineWorkspaceByChoice) {
                    autoConnecting = true
                    autoConnectFallbacks = emptyList()
                    connectGuest()
                }
            }
        }, delay, TimeUnit.SECONDS)
    }

    private fun onConnectFailed(error: Throwable) {
        val pendingRecent = pendingRecentWorkspace?.takeIf { it.connectionId == profileId }
        if (pendingRecent != null) {
            pendingRecentWorkspace = null
            files.offline?.activeConnectionId = pendingRecent.connectionId
            if (files.offline?.serves(pendingRecent.path, pendingRecent.connectionId) == true) {
                openOfflineWorkspace(pendingRecent.path, pendingRecent.connectionId, byChoice = false)
            }
        } else if (workspaceRoot == null && settings.offlineWorkspace) {
            openOfflineWorkspace(byChoice = false)
        }
        val causes = generateSequence(error) { it.cause }.toList()
        val rejected = causes.filterIsInstance<GuestRejectedException>().firstOrNull()
        val tablet = isTabletGuestEndpoint(endpoint)
        val forwardingDrop = tablet && causes.any {
            it is java.io.EOFException || it.message == "Guest handshake timed out"
        }
        val unreachable = forwardingDrop || causes.any {
            it is java.net.ConnectException ||
                it is java.net.SocketTimeoutException
        }
        val wasAutomatic = autoConnecting
        autoConnecting = false
        // Try remaining routes on the same computer profile before failing over to another profile (G37).
        if (rejected?.reason != "InvalidToken" && pendingRouteAttempts.isNotEmpty()) {
            val nextRoute = pendingRouteAttempts.first()
            pendingRouteAttempts = pendingRouteAttempts.drop(1)
            endpoint = nextRoute.endpoint
            profileFingerprint = nextRoute.fingerprint
            autoConnecting = wasAutomatic
            connectGuestWithRoutes(resetRoutes = false)
            return
        }
        val nextAutoProfile = autoConnectFallbacks.firstOrNull().takeIf {
            wasAutomatic && settings.autoConnect && workspaceRoot == null && sessionWorkspace == null
        }
        if (nextAutoProfile != null) {
            autoConnectFallbacks = autoConnectFallbacks.drop(1)
            selectProfile(nextAutoProfile)
            resetConnectionProblems()
            autoConnecting = true
            connectGuest()
            return
        }
        askFolderOnConnect = false
        when {
            rejected?.reason == "InvalidToken" -> {
                waitingForLinuxTerminal = false
                // Said by the chip and the banner, with Pair again; no dialog opens by itself (G22).
                pairingRejected = true
                guestProblem = (if (tablet) "The guest" else connectionFacts.name) +
                    " no longer accepts this device's pairing. Pair again to reconnect."
                status = guestProblem!!
            }
            unreachable -> {
                guestUnreachable = true
                unreachableFailures++
                // Only flag Linux Terminal forwarding when TCP port 19870 is open without answering /health (G38).
                guestForwardingSuspected = forwardingDrop
                guestProblem = unreachableMessage(tablet, forwardingDrop)
                status = guestProblem!!
                if (tablet && !forwardingDrop) {
                    val failedEndpoint = endpoint
                    val failedPin = profileFingerprint
                    io.execute {
                        val (portOpen, answers) = probeDaemonPort(failedEndpoint, failedPin, timeoutMs = 750)
                        if (portOpen && !answers) {
                            post {
                                if (!connected && endpoint == failedEndpoint && guestUnreachable) {
                                    guestForwardingSuspected = true
                                    guestProblem = unreachableMessage(tablet = true, forwardingSuspected = true)
                                    status = guestProblem!!
                                }
                            }
                        }
                    }
                }
                if (waitingForLinuxTerminal) {
                    scheduleReconnect()
                } else {
                    scheduledReconnect?.cancel(false)
                    scheduledReconnect = null
                }
            }
            else -> {
                waitingForLinuxTerminal = false
                connectFailure = rejected?.message ?: error.cause?.message ?: error.message
                guestProblem = "Connection failed: $connectFailure"
                status = guestProblem!!
            }
        }
    }

    private fun unreachableMessage(tablet: Boolean, forwardingSuspected: Boolean): String {
        val stoppedAt = guestStoppedAt
        return when {
            forwardingSuspected ->
                "Still can't reach the guest daemon. If Linux Terminal is already open, it may have stopped " +
                    "forwarding the connection: Force stop it in App info (this restarts the guest), then open it again."
            stoppedAt != null -> {
                val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(stoppedAt))
                if (tablet) {
                    "The guest stopped at $time. Open Linux Terminal to start it again, then tap Reconnect; edits are kept on this device meanwhile."
                } else {
                    "${connectionFacts.name} stopped at $time. When it's back, tap Reconnect; edits are kept on this device meanwhile."
                }
            }
            tablet -> "Can't reach the guest daemon. Open Linux Terminal so the guest starts, then tap Reconnect; if it was reset, set it up again."
            else -> "Can't reach ${connectionFacts.name}. Check that the computer is on and its daemon runs, then tap Reconnect."
        }
    }

    fun beginGuestSetup(reason: String? = null) {
        pairingError = null
        dialog = WorkbenchDialog.GuestSetup(reason)
        if (setupCommand == null) prepareGuestSetup()
    }

    /** Copies the bundled daemon and installer to Downloads and builds the Linux Terminal command. */
    fun prepareGuestSetup() {
        setupError = null
        io.execute {
            val result = runCatching { exportGuestBundle(context) }
            post {
                result.onSuccess { setupCommand = it }
                result.onFailure { setupError = it.message ?: "Could not write the setup files" }
            }
        }
    }

    fun copySetupCommand() {
        val command = setupCommand ?: return
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Setup command", command))
        status = "Command copied; paste it in Linux Terminal"
    }

    /** Linux Terminal's App info, where Force stop restarts the guest VM. */
    fun openLinuxTerminalAppInfo() {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.fromParts("package", LINUX_TERMINAL_PACKAGE, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { status = "Could not open App info: ${it.message}" }
    }

    /**
     * A panel tab with nothing to show, which its `avf.panel.autoHide.<tab>` setting hides. Reads observable state
     * only (the notebooks map isn't: [documentRevision] moves when a notebook or Interactive window opens or closes).
     */
    fun panelTabEmpty(tab: PanelTab): Boolean = when (tab) {
        PanelTab.Terminal -> terminals.isEmpty()
        PanelTab.Debug -> debugState == DebugState.Idle
        PanelTab.Problems -> diagnostics.isEmpty()
        PanelTab.Output -> outputLog.isEmpty()
        PanelTab.Ports -> guestPorts.isEmpty()
        PanelTab.Variables -> documentRevision.let { notebooks.values.none { it.kernelName != null } }
        PanelTab.Interactive -> documentRevision.let { notebooks.keys.none { it.endsWith(INTERACTIVE_SUFFIX) } }
        PanelTab.Docs -> expandedDocs == null
    }

    /** The panel's tabs to show: a hidden-when-empty tab comes back as soon as it has something, and the shown one stays. */
    val shownPanelTabs: List<PanelTab>
        get() = PanelTab.entries.filter { tab ->
            tab == panelTab && tab != PanelTab.Docs ||
                if (tab == PanelTab.Docs) expandedDocs != null else !(tab in settings.panelAutoHide && panelTabEmpty(tab))
        }

    /** Connect: the profiles dialog, or the setup when nothing is paired yet. */
    fun openConnect() {
        // Nothing paired yet (a first run): setup and pairing are the way in, not a URL and a token.
        // One dialog for every connection question (G22): the status, the connections, adding one, troubleshooting.
        dialog = WorkbenchDialog.Connect
        if (!connected && profiles.isNotEmpty()) checkConnection()
    }

    /**
     * Linux Terminal can be opened: Android has it and it's turned on (Developer options). Asked each time the welcome
     * page draws, since it's turned on outside the app.
     */
    fun linuxTerminalAvailable(): Boolean = context.packageManager.getLaunchIntentForPackage(LINUX_TERMINAL_PACKAGE) != null

    /** Android's Developer options, where Linux Terminal is turned on (Linux development environment). */
    fun openDeveloperOptions() {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            // Developer options are hidden until turned on: Settings > About tablet > Software information > Build number, 7 taps.
            context.startActivity(Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            status = "Turn on Developer options first: tap Build number seven times"
        }
    }

    fun openLinuxTerminal() {
        // The launcher intent brings a running Terminal forward; a bare ACTION_MAIN would start a
        // second Terminal screen that never attaches to the VM.
        val intent = (
            context.packageManager.getLaunchIntentForPackage(LINUX_TERMINAL_PACKAGE)
                ?: Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(LINUX_TERMINAL_PACKAGE, "$LINUX_TERMINAL_PACKAGE.MainActivity")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            status = "Linux Terminal isn't installed; enable it in Developer options"
        } else if (!connected) {
            // The VM takes a few seconds to boot; retry briefly while the user is in Terminal.
            waitingForLinuxTerminal = true
            reconnectAttempt = 0
            scheduleReconnect()
        }
    }

    /** Tailscale app installed on this tablet (`com.tailscale.ipn`), for G38's Troubleshoot action. */
    fun tailscaleAvailable(): Boolean = context.packageManager.getLaunchIntentForPackage(TAILSCALE_PACKAGE) != null

    fun openTailscale() {
        val intent = context.packageManager.getLaunchIntentForPackage(TAILSCALE_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent == null || runCatching { context.startActivity(intent) }.isFailure) {
            status = "Tailscale isn't installed on this tablet"
        }
    }

    /**
     * What the daemon lists this device as when it pairs ("Nookra IDE on Galaxy Tab S11 Ultra"), to tell devices apart and
     * revoke one (`nookra-daemon devices`, G30): the device's own name from Android's settings, else its model.
     */
    private fun pairingDeviceName(): String {
        val named = runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
        return "${DevBuild.appName} on ${named?.takeIf(String::isNotBlank) ?: android.os.Build.MODEL}"
    }

    /** Trades the code the installer printed for the token, saves it in the profile and connects. */
    fun pairAndConnect(code: String) {
        // The tablet's own guest, whatever connection is current: its saved connection is updated, or one is added.
        val existing = profiles.firstOrNull { isTabletGuestEndpoint(it.endpoint) }
        val target = existing?.endpoint ?: GUEST_DAEMON_ENDPOINT
        busy = true
        pairingError = null
        status = "Pairing with the guest"
        // The token used there before, if any: the daemon then replaces that pairing rather than keeping a stale one.
        val previousToken = existing?.let { profileStore.token(it.id) }
        vfs.pair(target, code, deviceName = pairingDeviceName(), previousToken = previousToken).whenComplete { newToken, error ->
            post {
                busy = false
                if (error != null) {
                    val cause = generateSequence(error) { it.cause }.firstOrNull { it is GuestRejectedException } ?: error.cause ?: error
                    pairingError = if (cause is java.net.ConnectException) {
                        "Can't reach the guest. Is the installer finished, and was port 19870 accepted?"
                    } else {
                        cause.message ?: "Pairing failed"
                    }
                    status = pairingError!!
                    return@post
                }
                completeOnboarding()
                if (target != endpoint) {
                    replacingConnection = connected
                    forgetMachineExplorer()
                    if (!deviceWorkspace) workspaceRoot = null
                }
                askFolderOnConnect = existing == null || target != endpoint || workspaceRoot == null
                profileId = existing?.id
                profileName = existing?.name ?: "Linux guest"
                endpoint = target
                token = newToken
                profileFingerprint = null
                resetConnectionProblems()
                dialog = null
                setupCommand = null
                // A first pairing is a first connection: ask for the notification the background connection shows.
                requestGuestConnection()
            }
        }
    }

    /**
     * Pairs with a Linux or WSL host from the string `avf-daemon pair --remote`/`--tunnel`/`--all` printed:
     * tries configured routes in network-appropriate order, saves all routes and optional Access headers (G32, G37).
     */
    fun pairWithConnectionString(text: String, accessClientId: String = "", accessClientSecret: String = "") {
        val parsed = parseConnectionString(text) ?: run {
            pairingError = "That isn't a connection string; it starts with avf:// and has fp= and code="
            return
        }
        val allRoutes = parsed.allRoutes().map { ProfileRoute(it.endpoint, it.fingerprint) }
        val allEndpoints = allRoutes.mapTo(mutableSetOf()) { it.endpoint }
        val existing = profiles.firstOrNull { profile -> profile.allRoutes().any { it.endpoint in allEndpoints } }
        val previousToken = existing?.let { profileStore.token(it.id) }
        val accessCreds = AccessCredentials(accessClientId.trim(), accessClientSecret.trim())
            .takeIf { it.clientId.isNotEmpty() && it.clientSecret.isNotEmpty() }
            ?: existing?.let { profileStore.accessCredentials(it.id) }
        val headers = accessHeaders(accessCreds)
        val (hasVpn, hasLocal, _) = probeNetworkFacts()
        val orderedRoutes = orderProfileRoutes(allRoutes, existing?.preferredRoute ?: RoutePreference.Auto, hasLocal, hasVpn)

        busy = true
        pairingError = null
        status = "Pairing with ${parsed.host}"

        fun attemptPair(remaining: List<ProfileRoute>) {
            val route = remaining.first()
            vfs.pair(route.endpoint, parsed.code, route.fingerprint, pairingDeviceName(), previousToken, headers).whenComplete { newToken, error ->
                post {
                    if (error != null) {
                        val causes = generateSequence(error) { it.cause }.toList()
                        val rejected = causes.firstOrNull { it is GuestRejectedException } as? GuestRejectedException
                        if (rejected == null && remaining.size > 1) {
                            attemptPair(remaining.drop(1))
                            return@post
                        }
                        busy = false
                        pairingError = when {
                            rejected != null -> rejected.message ?: "Pairing failed"
                            causes.any { it is java.security.cert.CertificateException || it is javax.net.ssl.SSLHandshakeException || it is javax.net.ssl.SSLPeerUnverifiedException } ->
                                if (route.fingerprint != null) {
                                    "The host's certificate doesn't match the connection string; run the pair command again"
                                } else {
                                    "Android didn't trust ${parsed.host}'s TLS certificate; use --remote for a self-signed certificate"
                                }
                            causes.any { it is java.net.ConnectException || it is java.net.SocketTimeoutException } ->
                                "Can't reach ${parsed.host}:${parsed.port}. Same network? Firewall open for that port?"
                            else -> causes.last().message ?: "Pairing failed"
                        }
                        status = pairingError!!
                        return@post
                    }
                    busy = false
                    val previousEndpoint = endpoint
                    if (route.endpoint != endpoint) {
                        replacingConnection = connected
                        forgetMachineExplorer()
                    }
                    val mergedExtras = (parsed.alternateRoutes.map { ProfileRoute(it.endpoint, it.fingerprint) } +
                        existing?.extraRoutes.orEmpty().filter { it.endpoint != parsed.endpoint })
                        .distinctBy { it.endpoint }
                    io.execute {
                        val saved = profileStore.save(
                            existing?.id,
                            existing?.name ?: parsed.host,
                            parsed.endpoint,
                            newToken,
                            parsed.fingerprint,
                            clearFingerprint = parsed.fingerprint == null,
                            extraRoutes = mergedExtras,
                            accessClientId = accessCreds?.clientId,
                            accessClientSecret = accessCreds?.clientSecret,
                        )
                        post {
                            completeOnboarding()
                            profiles = profileStore.profiles()
                            selectProfile(saved)
                            endpoint = route.endpoint
                            profileFingerprint = route.fingerprint
                            if (existing == null || route.endpoint != previousEndpoint || workspaceRoot == null) {
                                if (!deviceWorkspace) workspaceRoot = null
                                askFolderOnConnect = true
                            }
                            resetConnectionProblems()
                            dialog = null
                            requestGuestConnection()
                        }
                    }
                }
            }
        }
        attemptPair(orderedRoutes)
    }

    // Session restore ------------------------------------------------------------------------

    /** Remembers open guest files, the active one and the Explorer folder for the next launch. */
    private fun layoutValue(key: String, fallback: String): String = preferences.getString(key, fallback) ?: fallback

    private fun saveLayout(key: String, value: String) {
        if (preferences.getString(key, null) != value) preferences.edit().putString(key, value).apply()
    }

    /** A file of a workspace (the guest's or a device folder's, G29), whose tab the workspace's session keeps. */
    private fun isWorkspaceFile(path: String): Boolean = isGuestPath(path) || isTreePath(path)

    private fun persistSession() {
        val gson = com.google.gson.Gson()
        val untitled = documents.map { it.path }.filter { it.startsWith("scratch:") }
        val device = documents.map { it.path }.filter(::isDevicePath)
        preferences.edit()
            .putString(SESSION_UNTITLED_KEY, gson.toJson(untitled))
            .putString(SESSION_DEVICE_KEY, gson.toJson(device))
            .apply()
        // Before a workspace's tabs are restored the list is partial, and while switching the old
        // tabs close one by one: neither may overwrite what was saved.
        val workspace = sessionWorkspace ?: return
        if (!sessionRestored || switchingWorkspace) return
        val loaded = documents.map { it.path }.filter { isWorkspaceFile(it) && isPathWithinRoot(it, workspace) }
        // Tabs still loading, or waiting for the guest, keep their place.
        val waiting = restorePending.filter { isWorkspaceFile(it) && isPathWithinRoot(it, workspace) && it !in loaded }
        val open = sessionTabs(loaded, waiting, restoreOrder)
        val session = WorkspaceSession(
            open = open,
            active = activePath?.takeIf { isWorkspaceFile(it) && isPathWithinRoot(it, workspace) } ?: restoreActive?.takeIf { it in waiting },
            directory = currentDirectory.ifEmpty { null },
            expanded = expandedFolders.toList(),
            pinned = pinnedTabs.filter { isWorkspaceFile(it) && isPathWithinRoot(it, workspace) },
            preview = previewTab?.takeIf { isWorkspaceFile(it) && isPathWithinRoot(it, workspace) },
        )
        preferences.edit().putString(workspaceSessionKey(workspace, sessionConnectionId), gson.toJson(session)).apply()
    }

    /** Tabs reopening in the background from the last session. */
    private val restoringTabs = mutableSetOf<String>()
    /** The last session's tab order: its files load in any order, each takes its place. */
    private val restoreOrder = mutableMapOf<String, Int>()
    /** Restored tabs not open yet: loading, or waiting for the guest (no copy on this device). Kept in the saved session. */
    private val restorePending = mutableSetOf<String>()
    private var restoreActive: String? = null
    private var restorePreview: String? = null

    private fun restoreSession(workspace: String) {
        if (sessionRestored) {
            // Started offline: the tabs this device had no copy of open now.
            if (files.isConnected(workspace)) reopenPendingTabs(workspace)
            return
        }
        sessionRestored = true
        if (!settings.restoreSession) return
        val gson = com.google.gson.Gson()
        val scopedKey = workspaceSessionKey(workspace, sessionConnectionId)
        val legacyOwner = profileStore.legacyCacheOwnerId(profileId)
        val migrateLegacy = isGuestPath(workspace) && sessionConnectionId != null && sessionConnectionId == legacyOwner
        val scopedJson = preferences.getString(scopedKey, null)
        val legacyJson = if (scopedJson == null && migrateLegacy) preferences.getString(workspaceSessionKey(workspace), null) else null
        val saved = (scopedJson ?: legacyJson)?.let { runCatching { gson.fromJson(it, WorkspaceSession::class.java) }.getOrNull() }
            ?: if (migrateLegacy) legacySession(workspace) else WorkspaceSession()
        if (scopedJson == null && migrateLegacy) {
            preferences.edit()
                .putString(scopedKey, gson.toJson(saved))
                .remove(workspaceSessionKey(workspace))
                .remove("session-open")
                .remove("session-active")
                .remove("session-directory")
                .remove("session-expanded")
                .apply()
        }
        val open = saved.open.orEmpty().filter { isPathWithinRoot(it, workspace) }
        pinnedTabs.addAll(saved.pinned.orEmpty().filter { it in open && it !in pinnedTabs })
        // Only the active tab is shown (and starts its language servers); the rest wait to be shown.
        val active = saved.active?.takeIf { it in open } ?: open.lastOrNull()
        restoreOrder.clear()
        open.forEachIndexed { index, path -> restoreOrder[path] = index }
        restorePending.clear()
        restorePending.addAll(open)
        restoreActive = active
        restorePreview = saved.preview
        open.sortedBy { it == active }.forEach { openPath(it, preview = it == saved.preview, background = it != active) }
        // Offline there is no folder to list (but a kept one's last sync); Explorer shows the files this device has instead.
        if (!files.isConnected(workspace) && !files.servesOffline(workspace)) return
        saved.directory?.takeIf { isPathWithinRoot(it, workspace) && it != workspace }?.let(::loadDirectory)
        saved.expanded.orEmpty().filter { isPathWithinRoot(it, workspace) }.forEach { path ->
            expandedFolders.add(path)
            loadFolderChildren(path)
        }
    }

    /** The last session's tabs that couldn't open offline, opened once the guest is back; its active tab shown if none is. */
    private fun reopenPendingTabs(workspace: String) {
        val waiting = restorePending.filter { path -> isPathWithinRoot(path, workspace) && documents.none { it.path == path } }
        waiting.sortedBy { it == restoreActive }.forEach { path ->
            openPath(path, preview = path == restorePreview, background = path != restoreActive || activePath != null)
        }
    }

    /** The single session earlier versions kept for whichever workspace was open. */
    private fun legacySession(workspace: String): WorkspaceSession {
        val gson = com.google.gson.Gson()
        fun list(key: String) = runCatching {
            gson.fromJson(preferences.getString(key, "[]"), Array<String>::class.java).toList()
        }.getOrDefault(emptyList()).filter { isPathWithinRoot(it, workspace) }
        return WorkspaceSession(
            open = list("session-open"),
            active = preferences.getString("session-active", null),
            directory = preferences.getString("session-directory", null),
            expanded = list("session-expanded"),
        )
    }

    private fun restoreUntitledFiles() {
        if (!settings.restoreSession) return
        val paths = runCatching {
            com.google.gson.Gson().fromJson(preferences.getString(SESSION_UNTITLED_KEY, "[]"), Array<String>::class.java).toList()
        }.getOrDefault(emptyList())
        paths.filter { it.startsWith("scratch:") }.forEach { path ->
            val cached = cache.load(path) ?: return@forEach
            documents.add(DocumentSession(cached.path, cached.text, cached.modifiedTs, cached.dirty, encoding = cached.encoding, eol = cached.eol))
        }
        activePath = documents.lastOrNull()?.path
        runCatching {
            com.google.gson.Gson().fromJson(preferences.getString(SESSION_DEVICE_KEY, "[]"), Array<String>::class.java).toList()
        }.getOrDefault(emptyList()).filter(::isDevicePath).forEach(::openPath)
    }

    // Offline ---------------------------------------------------------------------------------

    /** A folder is open but no guest is connected: tabs come from this device's copies. */
    val offline: Boolean get() = workspaceRoot?.let(::isGuestPath) == true && !connected

    /** A folder on this device is the workspace (G29): Explorer, files, Quick Open and search work without the guest. */
    val deviceWorkspace: Boolean get() = workspaceRoot?.let(::isTreePath) == true

    /** The workspace when it's the guest's: what Git, terminals, language servers, Copilot and debugging run in. */
    val guestWorkspace: String? get() = workspaceRoot?.takeIf(::isGuestPath)

    /** The workspace's files can be listed and changed now: a device folder's always, the guest's while connected. */
    val workspaceAvailable: Boolean get() = deviceWorkspace || connected

    /** Set by the activity: Android's file picker, whose choice comes back as [openDeviceFile]. */
    var pickLocalFile: (() -> Unit)? = null

    /**
     * Without a guest, opens a recent folder ([path], else the last one) from this device's
     * copies: its tabs as they were, editable; saves wait for the guest (the offline queue).
     */
    fun openOfflineWorkspace(path: String? = null, connectionId: String? = null, byChoice: Boolean = true) {
        if (connected) return
        val recent = if (path != null) {
            val owner = connectionId ?: profileId
            recentWorkspaces.firstOrNull { it.path == path && it.connectionId == owner }
                ?: if (connectionId == null && owner == null) recentWorkspaces.firstOrNull { it.path == path } else null
        } else {
            recentWorkspaces.firstOrNull {
                it.isGuestFolder && it.connectionId == profileId && files.offline?.serves(it.path, it.connectionId) == true
            } ?: recentWorkspaces.firstOrNull {
                it.isGuestFolder && files.offline?.serves(it.path, it.connectionId) == true
            }
        } ?: return
        val target = path ?: recent.path
        if (workspaceRoot == target && (!isGuestPath(target) || sessionConnectionId == recent.connectionId)) return
        // Another folder's tabs close as on switching folders: unsaved edits stay as drafts.
        persistSession()
        documents.filter { isGuestPath(it.path) }.forEach { document ->
            io.execute { repository.persistDraft(document) }
            closeDocument(document.path)
        }
        workspaceRoot = target
        sessionWorkspace = target
        sessionConnectionId = recent.connectionId
        updateOfflineByChoice(byChoice)
        files.offline?.activeConnectionId = sessionConnectionId
        rememberWorkspace(target, sessionConnectionId)
        sessionRestored = false
        reloadWorkspaceSnippets(target)
        reloadLaunchConfigurations(target)
        restoreSession(target)
        // A kept folder (G29 b) is listed as of its last sync: Explorer, Quick Open and search work on it.
        if (files.servesOffline(target)) {
            loadDirectory(target)
            quickOpenIndex = emptyList()
            refreshQuickOpenIndex()
        }
        status = "Offline: ${target.substringAfterLast('/')} from this device; saves wait for the guest"
    }

    /** The guest files of [workspace] this device keeps a copy of, for Explorer offline: the ones opened since, and its tabs. */
    fun offlineFiles(workspace: String? = workspaceRoot, connectionId: String? = sessionConnectionId): List<String> {
        if (workspace == null) return emptyList()
        val scopedKey = offlineFilesKey(workspace, connectionId)
        val legacyKey = OFFLINE_FILES_PREFIX + workspace
        val legacyOwner = profileStore.legacyCacheOwnerId(profileId)
        val stored = preferences.getString(scopedKey, null)
            ?: preferences.getString(legacyKey, null)?.takeIf { connectionId != null && connectionId == legacyOwner }?.also {
                if (scopedKey != legacyKey) {
                    preferences.edit().putString(scopedKey, it).remove(legacyKey).apply()
                }
            }
            ?: "[]"
        val remembered = runCatching {
            com.google.gson.Gson().fromJson(stored, Array<String>::class.java).toList()
        }.getOrDefault(emptyList())
        val tabs = runCatching {
            com.google.gson.Gson().fromJson(
                preferences.getString(workspaceSessionKey(workspace, connectionId), null)
                    ?: preferences.getString(workspaceSessionKey(workspace), null)
                        .takeIf { connectionId != null && connectionId == legacyOwner },
                WorkspaceSession::class.java,
            ).open.orEmpty()
        }.getOrDefault(emptyList())
        return (remembered + tabs).distinct().filter { isPathWithinRoot(it, workspace) && repository.hasCopy(it) }
    }

    private fun rememberOfflineFile(path: String) {
        val workspace = workspaceRoot?.takeIf { isPathWithinRoot(path, it) } ?: return
        val files = (listOf(path) + offlineFiles(workspace).filterNot { it == path }).take(OFFLINE_FILES_LIMIT)
        preferences.edit().putString(offlineFilesKey(workspace), com.google.gson.Gson().toJson(files)).apply()
    }

    private fun forgetOfflineFile(path: String, workspace: String? = workspaceRoot) {
        if (workspace == null) return
        val files = offlineFiles(workspace)
        if (path in files) preferences.edit().putString(offlineFilesKey(workspace), com.google.gson.Gson().toJson(files - path)).apply()
    }

    private fun offlineFilesKey(workspace: String, connectionId: String? = sessionConnectionId): String =
        if (isGuestPath(workspace) && connectionId != null) "$OFFLINE_FILES_PREFIX$connectionId:$workspace"
        else OFFLINE_FILES_PREFIX + workspace

    /**
     * After connecting: the offline list's files deleted in the guest meanwhile (in Linux Terminal, say) go from the list,
     * with their copy on this device unless it holds unsaved edits. Asked one at a time, as there can be 200.
     */
    private fun forgetMissingOfflineFiles(workspace: String) {
        val files = offlineFiles(workspace).filterNot { path -> documents.any { it.path == path } }
        fun check(index: Int) {
            val path = files.getOrNull(index) ?: return
            if (!vfs.isConnected()) return
            this.files.stat(path).whenComplete { _, error ->
                post {
                    if (error.isNotFound() && documents.none { it.path == path }) {
                        forgetOfflineFile(path, workspace)
                        repository.forgetCleanCopy(path)
                    }
                    check(index + 1)
                }
            }
        }
        check(0)
    }

    /**
     * After connecting: folders of this guest that no longer exist are forgotten (G5): from Recent, and with them what this
     * device kept for them (their offline list, their copies without unsaved edits, their last session's tabs).
     */
    private fun forgetMissingRecentFolders(guestRoots: List<String>) {
        val connectionId = profileId ?: return
        val kept = files.offline?.folders.orEmpty()
        val recent = recentWorkspaces.filter { it.connectionId == connectionId }
        (recent.map { it.path } + kept).distinct()
            .filter { folder -> guestRoots.any { isPathWithinRoot(folder, it) } }
            .forEach { folder ->
            files.stat(folder).whenComplete { entry, error ->
                post {
                    if (!error.isNotFound() && (error != null || entry.isDirectory)) return@post
                    recent.filter { it.path == folder }
                        .forEach(::forgetRecentWorkspace)
                    offlineFiles(folder, connectionId).filterNot { path -> documents.any { it.path == path } }.forEach(repository::forgetCleanCopy)
                    preferences.edit()
                        .remove(offlineFilesKey(folder, connectionId))
                        .remove(OFFLINE_FILES_PREFIX + folder)
                        .remove(workspaceSessionKey(folder, connectionId))
                        .remove(workspaceSessionKey(folder))
                        .apply()
                }
            }
        }
    }

    /** Whether a guest request failed because the path isn't there. */
    private fun Throwable?.isNotFound(): Boolean {
        val cause = this?.let { generateSequence(it) { failure -> failure.cause }.last() }
        return cause is GuestVfsException && cause.code == "NotFound"
    }

    /** A file picked in Android's picker: kept readable and writable across restarts, then opened. */
    fun openDeviceFile(uri: android.net.Uri) {
        val resolver = context.contentResolver
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(uri, flags) }
            .recoverCatching { resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        openPath(devicePath(uri.toString(), name))
    }

    /**
     * After (re)connecting: clean tabs whose file changed in the guest meanwhile (opened offline
     * from an older copy, or edited elsewhere) are read again. Edited tabs go through
     * [reconcileDocument] and its conflict check instead.
     */
    private fun documentScopeMatchesCurrentConnection(document: DocumentSession): Boolean =
        document.cacheScope == profileId

    private fun refreshCleanDocuments() {
        documents.filter { isGuestPath(it.path) && documentScopeMatchesCurrentConnection(it) && !it.dirty && it.path !in notebooks }.forEach { document ->
            files.stat(document.path).whenComplete { entry, error ->
                if (error != null || entry.isDirectory || entry.modifiedTs == document.baseModifiedTs) return@whenComplete
                repository.open(document.path).whenComplete { result, _ ->
                    val fresh = (result as? OpenDocument.Editable)?.document ?: return@whenComplete
                    post {
                        if (document.dirty || documents.none { it === document } || fresh.text == document.text) return@post
                        document.baseModifiedTs = fresh.baseModifiedTs
                        document.updateText(fresh.text)
                        document.markSaved(fresh.text)
                        if (activePath == document.path) editorSurface?.setText(fresh.text)
                        // A reload isn't an edit the editor reports: the servers are told here.
                        notifyDocumentChanged(document.path, document.version, document.text)
                        documentRevision++
                        status = "Reloaded ${document.path.substringAfterLast('/')}: it changed in the guest"
                    }
                }
            }
        }
    }

    // Workspaces ------------------------------------------------------------------------------

    private fun loadRecentWorkspaces(): List<RecentWorkspace> = runCatching {
        val legacyOwner = profileStore.legacyCacheOwnerId(profileId)
        var migrateLegacyEntries = false
        val recent = JsonParser.parseString(preferences.getString(RECENT_WORKSPACES_KEY, "[]")).asJsonArray.mapNotNull { element ->
            when {
                element.isJsonPrimitive && element.asJsonPrimitive.isString -> {
                    val path = element.asString
                    if (isGuestPath(path)) migrateLegacyEntries = true
                    RecentWorkspace(path, legacyOwner.takeIf { isGuestPath(path) })
                }
                element.isJsonObject -> {
                    val item = element.asJsonObject
                    val path = item.get("path")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
                    val owner = item.get("connectionId")?.takeIf { it.isJsonPrimitive && !it.isJsonNull }?.asString
                        ?: legacyOwner.takeIf { isGuestPath(path) }
                    if (isGuestPath(path) && item.get("connectionId")?.isJsonPrimitive != true) migrateLegacyEntries = true
                    RecentWorkspace(path, owner.takeIf { isGuestPath(path) })
                }
                else -> null
            }
        }.distinctBy { it.connectionId to it.path }.take(RECENT_WORKSPACES_LIMIT)
        if (migrateLegacyEntries) {
            preferences.edit().putString(RECENT_WORKSPACES_KEY, com.google.gson.Gson().toJson(recent)).apply()
        }
        recent
    }.getOrDefault(emptyList())

    private fun persistRecentWorkspaces() {
        preferences.edit().putString(RECENT_WORKSPACES_KEY, com.google.gson.Gson().toJson(recentWorkspaces)).apply()
    }

    private fun cacheScopeForPath(path: String): String? {
        if (!isGuestPath(path)) return null
        if (connected) return connectedProfileId ?: profileId
        sessionWorkspace?.takeIf { isGuestPath(it) && isPathWithinRoot(path, it) }?.let { return sessionConnectionId }
        return recentWorkspaces.firstOrNull { it.isGuestFolder && it.connectionId != null && isPathWithinRoot(path, it.path) }?.connectionId
            ?: profileId
    }

    fun recentWorkspaceOrigin(recent: RecentWorkspace): String {
        if (recent.isDeviceFolder) return "this device"
        val profile = profiles.firstOrNull { it.id == recent.connectionId }
            ?: return "offline copy"
        val kind = if (connectionKind(profile.endpoint) == ConnectionKind.TabletGuest) "Linux guest" else profile.name
        val route = connectionRoute(profile.endpoint)
        return if (route == ConnectionRoute.LinuxTerminal) kind else "$kind over ${route.label}"
    }

    fun openRecentWorkspace(recent: RecentWorkspace) {
        if (recent.isDeviceFolder) {
            requestOpenWorkspace(recent.path)
            return
        }
        val targetProfile = profiles.firstOrNull { it.id == recent.connectionId }
        if (targetProfile == null) {
            if (files.offline?.serves(recent.path, recent.connectionId) != true) {
                status = "This folder's connection was removed and it isn't available offline"
                return
            }
            if (connected) {
                dialog = WorkbenchDialog.ConfirmOfflineWorkspace(recent, hasGuestUnsavedEdits(), hasGuestWorkRunning())
            } else {
                openOfflineRecentWorkspace(recent)
            }
            return
        }
        openRecentWorkspaceNow(recent, targetProfile)
    }

    fun confirmOfflineWorkspace(recent: RecentWorkspace) {
        dialog = null
        if (files.offline?.serves(recent.path, recent.connectionId) != true) {
            status = "This folder isn't available offline"
            return
        }
        openOfflineRecentWorkspace(recent)
    }

    private fun openOfflineRecentWorkspace(recent: RecentWorkspace) {
        files.offline?.activeConnectionId = recent.connectionId
        if (!connected) {
            openOfflineWorkspace(recent.path, recent.connectionId)
            return
        }
        replacingConnection = true
        vfs.disconnect()
        post {
            if (!vfs.isConnected()) {
                connected = false
                openOfflineWorkspace(recent.path, recent.connectionId)
            } else {
                replacingConnection = false
                status = "Could not disconnect from the current guest"
            }
        }
    }

    fun confirmConnectionSwitch(profileId: String, recent: RecentWorkspace?) {
        val targetProfile = profiles.firstOrNull { it.id == profileId }
        dialog = null
        if (targetProfile == null) {
            recent?.let(::openRecentWorkspace)
            return
        }
        performConnectionSwitch(targetProfile, recent)
    }

    private fun openRecentWorkspaceNow(recent: RecentWorkspace, targetProfile: ConnectionProfile) {
        if (targetProfile.id == profileId && connected) {
            requestOpenWorkspace(recent.path)
            return
        }
        if (targetProfile.id != profileId) {
            requestConnectionSwitch(targetProfile, recent)
            return
        }
        if (!connected && recent.connectionId != null) {
            files.offline?.activeConnectionId = recent.connectionId
            if (files.offline?.serves(recent.path, recent.connectionId) == true) {
                openOfflineWorkspace(recent.path, recent.connectionId, byChoice = false)
            }
        }
        if (!connected) {
            pendingRecentWorkspace = recent
            resetConnectionProblems()
            requestGuestConnection()
        }
    }

    /** Recent `(host, folder)` pairs for Recents & the Workspace Picker (deleted hosts excluded). */
    val recentWorkspaceChoices: List<RecentWorkspace>
        get() = visibleRecentWorkspaces(
            recents = recentWorkspaces,
            activeWorkspaceRoot = workspaceRoot,
            activeConnectionId = sessionConnectionId ?: profileId,
            profileIds = profiles.mapTo(mutableSetOf()) { it.id },
        )

    private fun rememberWorkspace(path: String, connectionId: String? = profileId.takeIf { isGuestPath(path) }) {
        val recent = RecentWorkspace(path, connectionId.takeIf { isGuestPath(path) })
        recentWorkspaces = (listOf(recent) + recentWorkspaces.filterNot { it.path == path && it.connectionId == recent.connectionId })
            .take(RECENT_WORKSPACES_LIMIT)
        persistRecentWorkspaces()
        refreshLauncherShortcuts()
    }

    fun forgetRecentWorkspace(path: String) {
        recentWorkspaces.filter { it.path == path }.forEach(::forgetRecentWorkspace)
    }

    fun forgetRecentWorkspace(recent: RecentWorkspace) {
        // A device folder's access grant goes with it (Android keeps a limited number per app).
        if (recent.isDeviceFolder && recent.path != workspaceRoot) {
            treeUriOf(recent.path)?.let { uri ->
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(
                        android.net.Uri.parse(uri),
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
        }
        recentWorkspaces = recentWorkspaces.filterNot { it == recent }
        persistRecentWorkspaces()
        refreshLauncherShortcuts()
    }

    /** The launcher's shortcuts follow the recent folders (`avf.launcher.recentFolders`). */
    private fun refreshLauncherShortcuts() {
        val folders = if (settings.launcherShortcuts) recentWorkspaces else emptyList()
        io.execute { updateLauncherShortcuts(context, folders) }
    }

    /** An intent from [IntentRouter]: "Open with" from another app, or a recent-folder shortcut. */
    fun handleIntent(intent: android.content.Intent) {
        when (intent.action) {
            IntentRouter.ACTION_OPEN_FOLDER -> {
                val path = intent.getStringExtra(IntentRouter.EXTRA_FOLDER) ?: return
                val connectionId = intent.getStringExtra(IntentRouter.EXTRA_CONNECTION)
                val recent = recentWorkspaces.firstOrNull { it.path == path && it.connectionId == connectionId }
                    ?: RecentWorkspace(path, connectionId)
                openRecentWorkspace(recent)
            }
            android.content.Intent.ACTION_VIEW, android.content.Intent.ACTION_EDIT -> {
                val uri = intent.data?.takeIf { it.scheme == "content" } ?: return
                openDeviceFile(uri)
                compactDestination = CompactDestination.Editor
            }
            android.content.Intent.ACTION_SEND, android.content.Intent.ACTION_SEND_MULTIPLE -> receiveShare(intent)
        }
    }

    /**
     * The share sheet: text alone opens as a new untitled file; files are offered for saving
     * into a workspace folder (or, one of them, to open from the device).
     */
    private fun receiveShare(intent: android.content.Intent) {
        @Suppress("DEPRECATION")
        val streams = when (intent.action) {
            android.content.Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM).orEmpty()
            else -> listOfNotNull(intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
        }.filter { it.scheme == "content" || it.scheme == "file" }
        val text = intent.getCharSequenceExtra(android.content.Intent.EXTRA_TEXT)?.toString()
        compactDestination = CompactDestination.Editor
        // The plot viewer's own Share can land here; what comes in shows in the editor behind it.
        closePlotViewer()
        if (streams.isEmpty()) {
            if (text.isNullOrEmpty()) return
            val name = nextUntitledName(documents.map { it.path })
            val document = DocumentSession("scratch:/$name", text, baseModifiedTs = null, dirty = true)
            documents.add(document)
            selectDocument(document.path)
            status = "Shared text opened as $name; save it to keep it"
            return
        }
        val resolver = context.contentResolver
        val names = streams.map { uri ->
            runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "shared"
        }
        val folder = currentDirectory.ifEmpty { workspaceRoot.orEmpty() }
        dialog = WorkbenchDialog.SharedFiles(streams, names, folder)
    }

    /** Saves the shared files into [folder] (a name taken gets " (2)"), then opens the first. */
    fun saveSharedFiles(shared: WorkbenchDialog.SharedFiles, folder: String) {
        if (!connected) {
            dialog = shared.copy(error = "Connect to the guest to save into the workspace")
            return
        }
        dialog = shared.copy(saving = true, error = null)
        val target = folder.trim().trimEnd('/').ifEmpty { workspaceRoot ?: return }
        val saved = mutableListOf<String>()
        fun freeName(name: String, attempt: Int = 1): CompletableFuture<String> {
            val candidate = if (attempt == 1) name else name.substringBeforeLast('.', name) + " ($attempt)" + name.substringAfterLast('.', "").let { if (it.isEmpty() || !name.contains('.')) "" else ".$it" }
            val path = "$target/$candidate"
            return files.stat(path).handle { _, error -> error != null }.thenCompose { free -> if (free) CompletableFuture.completedFuture(path) else freeName(name, attempt + 1) }
        }
        fun next(index: Int) {
            if (index == shared.uris.size) {
                post {
                    dialog = null
                    afterFileSystemChange()
                    saved.firstOrNull()?.let { first -> if (!isImagePath(first) || saved.size == 1) openPath(first) }
                    status = "Saved ${if (saved.size == 1) saved.single().substringAfterLast('/') else "${saved.size} files"} to ${target.substringAfterLast('/')}"
                }
                return
            }
            io.execute {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(shared.uris[index])?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_SHARED_FILE_BYTES) throw java.io.IOException("${shared.names[index]} is over ${MAX_SHARED_FILE_BYTES / (1024 * 1024)} MB")
                            out.write(buffer, 0, count)
                        }
                        out.toByteArray()
                    } ?: throw java.io.IOException("Couldn't read ${shared.names[index]}")
                }
                bytes.fold(
                    onSuccess = { content ->
                        files.create(target, directory = true).handle { _, _ -> }
                            .thenCompose { freeName(shared.names[index].replace('/', '_')) }
                            .thenCompose { path -> files.create(path, directory = false).thenCompose { repository.writeAll(path, content, null) }.thenApply { path } }
                            .whenComplete { path, error ->
                                if (error != null) {
                                    post { dialog = shared.copy(error = "${shared.names[index]}: ${failureMessage(error)}") }
                                } else {
                                    saved += path
                                    next(index + 1)
                                }
                            }
                    },
                    onFailure = { error -> post { dialog = shared.copy(error = error.message ?: "Couldn't read ${shared.names[index]}") } },
                )
            }
        }
        next(0)
    }

    // Device folders as workspaces (G29) ------------------------------------------------------------

    /** Device folders' own names (their roots name only a tree URI), kept for titles and Recent. */
    private val treeNames = mutableStateMapOf<String, String>()

    /** How [path] reads to people: a device folder's as its name and the path below it, a guest path as is. */
    fun displayPath(path: String): String =
        if (isTreePath(path)) treeDisplayPath(path, treeNameOf(path)) else path

    /** A folder's or file's name: a device folder's root by its own name. */
    fun displayName(path: String): String = displayPath(path).trimEnd('/').substringAfterLast('/').ifEmpty { path }

    private fun treeNameOf(path: String): String? {
        val root = treeRootOf(path) ?: return null
        return treeNames[root] ?: preferences.getString("tree-name:$root", null)?.also { treeNames[root] = it }
    }

    /** File > Open Device Folder: a folder on this device (Documents, a USB drive, a synced folder) as the workspace. */
    fun beginOpenDeviceFolder() {
        completeOnboarding()
        treePickedFor = TreePurpose.Workspace
        devicePickers?.openTree?.invoke() ?: run { status = "The folder picker isn't available" }
    }

    private fun openDeviceFolder(uri: android.net.Uri) {
        val resolver = context.contentResolver
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val granted = runCatching { resolver.takePersistableUriPermission(uri, flags) }.isSuccess
        if (!granted) {
            status = "Android didn't let Nookra IDE keep access to that folder; pick another"
            return
        }
        val root = treeRoot(uri.toString())
        io.execute {
            val name = files.device.folderName(root)
            post {
                name?.let {
                    treeNames[root] = it
                    preferences.edit().putString("tree-name:$root", it).apply()
                }
                requestOpenWorkspace(root)
            }
        }
    }

    /** The folder to open on connecting: the last one, if this guest still has it, else its first root. */
    private fun chooseWorkspace(guestRoots: List<String>, then: (String) -> Unit) {
        val last = recentWorkspaces.firstOrNull { recent ->
            recent.connectionId == profileId && guestRoots.any { isPathWithinRoot(recent.path, it) }
        }
        if (last == null) {
            guestRoots.firstOrNull()?.let(then)
            return
        }
        files.stat(last.path).whenComplete { entry, error ->
            post { (if (error == null && entry?.isDirectory == true) last.path else guestRoots.firstOrNull())?.let(then) }
        }
    }

    /** File > Open Workspace: unified `(host, folder)` picker across Recent, This device, and paired hosts. */
    fun showOpenFolder(
        path: String? = null,
        source: WorkbenchDialog.WorkspacePickerSource? = null,
    ) {
        val targetSource = source ?: when {
            path != null && !isTreePath(path) && profileId != null -> WorkbenchDialog.WorkspacePickerSource.RemoteHost(profileId!!)
            connected && profileId != null -> WorkbenchDialog.WorkspacePickerSource.RemoteHost(profileId!!)
            deviceWorkspace -> WorkbenchDialog.WorkspacePickerSource.ThisDevice
            recentWorkspaceChoices.isNotEmpty() -> WorkbenchDialog.WorkspacePickerSource.RecentAll
            profiles.isNotEmpty() -> WorkbenchDialog.WorkspacePickerSource.RemoteHost(profiles.first().id)
            else -> WorkbenchDialog.WorkspacePickerSource.ThisDevice
        }
        when (targetSource) {
            WorkbenchDialog.WorkspacePickerSource.RecentAll -> {
                dialog = WorkbenchDialog.OpenFolder(path = "", source = targetSource)
            }
            WorkbenchDialog.WorkspacePickerSource.ThisDevice -> {
                dialog = WorkbenchDialog.OpenFolder(path = "", source = targetSource)
            }
            is WorkbenchDialog.WorkspacePickerSource.RemoteHost -> {
                val active = connected && profileId == targetSource.profileId
                if (!active) {
                    dialog = WorkbenchDialog.OpenFolder(path = "", source = targetSource)
                    return
                }
                val start = path
                    ?: workspaceRoot?.substringBeforeLast('/')?.takeIf { parent -> roots.any { isPathWithinRoot(parent, it) } }
                    ?: roots.firstOrNull()
                if (start == null) {
                    dialog = WorkbenchDialog.OpenFolder(
                        path = "",
                        error = "This host has no workspace folders configured",
                        source = targetSource,
                    )
                    return
                }
                dialog = WorkbenchDialog.OpenFolder(start, source = targetSource)
                files.listDir(start).whenComplete { result, error ->
                    post {
                        val shown = dialog as? WorkbenchDialog.OpenFolder ?: return@post
                        if (shown.source != targetSource || shown.path != start) return@post
                        dialog = shown.copy(
                            folders = result?.let { sortedEntries(it).filter(FileEntry::isDirectory) },
                            error = error?.let { it.cause?.message ?: it.message ?: "Could not list the folder" },
                        )
                    }
                }
            }
        }
    }

    /** Switches to [profile] (or connects if needed) and opens the Workspace Picker scoped to its folders. */
    fun openHostWorkspacePicker(profile: io.github.kinteshi.nookraide.transport.ConnectionProfile) {
        if (connected && profile.id == profileId) {
            showOpenFolder(source = WorkbenchDialog.WorkspacePickerSource.RemoteHost(profile.id))
            return
        }
        requestConnectionSwitch(profile, recent = null, askFolder = true)
    }

    /** Creates [name] inside the folder the Open Folder dialog shows, then shows the new folder. */
    fun createFolderToOpen(parent: String, name: String) {
        val clean = name.trim().trim('/')
        if (clean.isEmpty() || clean.contains('/')) {
            (dialog as? WorkbenchDialog.OpenFolder)?.let { dialog = it.copy(error = "Type a folder name without slashes") }
            return
        }
        val target = "${parent.trimEnd('/')}/$clean"
        files.create(target, directory = true).whenComplete { _, error ->
            post {
                if (error != null) {
                    (dialog as? WorkbenchDialog.OpenFolder)?.let { dialog = it.copy(error = error.cause?.message ?: error.message) }
                } else {
                    showOpenFolder(target)
                }
            }
        }
    }

    /**
     * Makes [path] the workspace, as VS Code's Open Folder does in its window. Tabs close with
     * their drafts kept, so unsaved work comes back with its folder; language servers, Copilot and
     * the chat agent restart in the new folder. Terminals keep running where they are.
     */
    /** Asks before switching workspaces on the same connection or to a device folder when guest work is running (G39). */
    fun requestOpenWorkspace(path: String) {
        askFolderOnConnect = false
        val target = (if (isTreePath(path)) path.trimEnd('/') else normalizeGuestPath(path)) ?: return
        if (workspaceRoot != null && target != workspaceRoot && (isTreePath(target) || (connected && sessionConnectionId == profileId))) {
            val hasUnsaved = hasGuestUnsavedEdits()
            val hasRunning = hasWorkspaceWorkRunning()
            if (hasUnsaved || hasRunning) {
                dialog = WorkbenchDialog.ConfirmWorkspaceSwitch(target, hasUnsaved, hasRunning)
                return
            }
        }
        openWorkspace(target)
    }

    fun confirmWorkspaceSwitch(path: String) {
        dialog = null
        openWorkspace(path)
    }

    fun openWorkspace(path: String) = openWorkspace(path, checked = false)

    private fun openWorkspace(path: String, checked: Boolean) {
        val target = (if (isTreePath(path)) path.trimEnd('/') else normalizeGuestPath(path)) ?: return
        if (dialog is WorkbenchDialog.OpenFolder) dialog = null
        if (isTreePath(target)) {
            // A device folder (G29): no guest needed, only the folder's grant.
            if (!files.device.hasAccess(target)) {
                status = "Nookra IDE no longer has access to ${displayName(target)}; open it again with Open Device Folder"
                forgetRecentWorkspace(target)
                return
            }
            // Deleted or moved by another app since: say so and drop it from Recent, instead of an empty Explorer.
            if (!checked) {
                files.stat(target).whenComplete { entry, error ->
                    post {
                        if (error != null || entry?.isDirectory != true) {
                            status = "${displayName(target)} is no longer on this device"
                            forgetRecentWorkspace(target)
                        } else {
                            openWorkspace(target, checked = true)
                        }
                    }
                }
                return
            }
        } else {
            if (!connected) {
                status = "Connect to a guest to open a folder"
                return
            }
            if (roots.none { isPathWithinRoot(target, it) }) {
                status = "$target is outside the folders the guest daemon serves"
                return
            }
        }
        if (target == workspaceRoot && (!isGuestPath(target) || sessionConnectionId == profileId)) return
        persistSession()
        switchingWorkspace = true
        documents.map { it.path }.filter { isGuestPath(it) || isTreePath(it) }.forEach { open ->
            notebooks[open]?.takeIf { it.notebook.dirty }?.let { session -> session.document.updateText(session.notebook.toJson()) }
            documents.firstOrNull { it.path == open }?.let { document -> io.execute { repository.persistDraft(document) } }
            closeDocument(open)
        }
        switchingWorkspace = false
        languageClients.values.filter { it.isStarted }.forEach(LanguageClient::close)
        copilot.language.close()
        newChat()
        chatAgent.stop()
        if (debugState != DebugState.Idle) stopDebugging()
        diagnostics.clear()
        rustManifests.clear()
        resolvedRustCrates.clear()
        rustCrateCallbacks.clear()
        languageServerIssues = emptyList()
        expandedFolders.clear()
        folderChildren.clear()
        entries = emptyList()
        currentDirectory = ""
        quickOpenWalk?.cancel()
        quickOpenWalk = null
        cancelQuickOpenFileSearch()
        quickOpenIndexing = false
        quickOpenTruncated = false
        quickOpenIndexPartial = false
        deletedFiles.clear()
        quickOpenIndex = emptyList()
        searchResults.clear()
        searchSummary = null
        gitStatus = null
        gitProblem = null
        gitNotARepository = false
        workspaceRoot = null
        sessionRestored = false
        onWorkspaceConnected(target)
        status = "Opened ${displayName(target)}"
    }

    private fun startKeepAlive(state: String) {
        try {
            GuestConnectionService.start(context, endpoint.trim(), state)
        } catch (error: SecurityException) {
            keepAliveError = error.message ?: "Android denied the foreground service request"
        } catch (error: IllegalStateException) {
            keepAliveError = error.message ?: "Android does not allow a foreground service at this time"
        }
    }

    private fun onWorkspaceConnected(workspace: String) {
        autoConnecting = false
        sessionWorkspace = workspace
        sessionConnectionId = profileId.takeIf { isGuestPath(workspace) }
        offlineWorkspaceByChoice = false
        files.offline?.activeConnectionId = sessionConnectionId
        rememberWorkspace(workspace)
        loadDirectory(workspace)
        restoreSession(workspace)
        if (isGuestPath(workspace)) forgetMissingOfflineFiles(workspace)
        loadWorkspaceSettings(workspace).whenComplete { loaded, settingsError ->
            post {
                if (settingsError != null) {
                    status = "Guest connected; could not load workspace settings: " +
                        (settingsError.cause?.message ?: settingsError.message)
                } else {
                    workspaceSettings = loaded
                    updateLanguageSettings()
                }
                workspaceRoot = workspace
                reloadWorkspaceSnippets(workspace)
                reloadLaunchConfigurations(workspace)
                refreshGitStatus()
                // Only the shown file's servers: restored tabs start theirs when shown (VS Code
                // loads them then too), so a dozen tabs don't start a dozen servers at once.
                activePath?.let(::ensureLanguageServers)
                startCopilot()
                notebooks.values.forEach { session ->
                    session.kernelState = "No kernel"
                    session.kernelName = null
                }
            }
        }
    }

    private fun reconcileDocument(document: DocumentSession) {
        repository.reconcile(document).whenComplete { result, error ->
            post {
                when {
                    error != null -> status = "Reconnect save failed: ${error.message}"
                    result is SaveResult.Conflict -> {
                        dialog = WorkbenchDialog.Conflict(document)
                        status = "Reconnect found external edits in ${document.path}"
                    }
                    result is SaveResult.Saved -> {
                        documentRevision++
                        status = "Reconnected and saved ${document.path}"
                    }
                }
            }
        }
    }

    // Explorer and documents -----------------------------------------------------------------

    fun loadDirectory(path: String) {
        if (!files.isConnected(path) && !files.servesOffline(path)) {
            status = "Connect to a guest to browse files"
            return
        }
        files.listDir(path).whenComplete { result, error ->
            post {
                if (error != null) {
                    status = "Explorer error: ${error.message ?: "request failed"}"
                } else {
                    currentDirectory = path
                    entries = sortedEntries(result)
                    persistSession()
                }
            }
        }
    }

    /** Walks the workspace for Quick Open, skipping dependency and cache folders. */
    fun refreshQuickOpenIndex() {
        val root = workspaceRoot ?: return
        if (quickOpenIndexing && quickOpenWalkRoot == root) return
        if (!files.isConnected(root) && !files.servesOffline(root)) return
        quickOpenWalk?.cancel()
        quickOpenIndexing = true
        quickOpenWalkRoot = root
        lateinit var walk: QuickOpenWalk
        walk = QuickOpenWalk(
            list = files::listDir,
            isExcluded = { isExcluded(it.path) },
            walksInto = { walksIntoForQuickOpen(it.name) },
            maxFiles = MAX_QUICK_OPEN_FILES,
            // The first index of a folder shows what it has so far, so typing finds files at once.
            onProgress = { files -> post { if (quickOpenWalk === walk && (quickOpenIndex.isEmpty() || quickOpenIndexPartial)) { quickOpenIndex = files; quickOpenIndexPartial = true } } },
            onDone = { files, truncated ->
                io.execute {
                    val sorted = files.sortedBy { it.path }
                    post {
                        if (quickOpenWalk === walk) {
                            quickOpenIndex = sorted
                            quickOpenIndexPartial = false
                            quickOpenTruncated = truncated
                            quickOpenIndexing = false
                        }
                    }
                }
            },
        )
        quickOpenWalk = walk
        walk.start(root)
    }

    /** A folder row in the tree: opens or closes it in place, loading its children the first time. */
    fun toggleFolder(path: String) {
        if (path in expandedFolders) {
            expandedFolders.remove(path)
            persistSession()
            return
        }
        expandedFolders.add(path)
        persistSession()
        loadFolderChildren(path)
    }

    private fun loadFolderChildren(path: String) {
        files.listDir(path).whenComplete { result, error ->
            post {
                if (error != null) {
                    expandedFolders.remove(path)
                    folderChildren.remove(path)
                    status = "Explorer error: ${error.message ?: "request failed"}"
                } else {
                    val children = sortedEntries(result)
                    folderChildren[path] = children
                    // Compact folders: a folder holding one folder opens through to the first with more.
                    val only = children.filterNot { isExcluded(it.path) }.singleOrNull()?.takeIf { it.isDirectory }
                    if (settings.compactFolders && settings.explorerTree && only != null && only.path !in expandedFolders && path in expandedFolders) {
                        expandedFolders.add(only.path)
                        loadFolderChildren(only.path)
                    }
                }
            }
        }
    }

    /** Collapses every folder open in the tree (VS Code's Collapse Folders). */
    fun collapseFolders() {
        expandedFolders.clear()
        persistSession()
    }

    fun navigateToDirectory(path: String) {
        sidebar = SidebarView.Explorer
        compactDestination = CompactDestination.Files
        loadDirectory(path)
    }

    /**
     * Opens [path] in a tab, or selects its tab. With [preview] (a single tap in Explorer or on a
     * search match) it is a preview tab that the next such open replaces; a second tap within
     * [DOUBLE_TAP_MS] keeps it, like a double click in VS Code.
     */
    /** [background]: a restored tab that opens without being shown. */
    fun openPath(path: String, preview: Boolean = false, background: Boolean = false) {
        // Offline, a guest file opens from this device's copy if there is one.
        if (!vfs.isConnected() && isGuestPath(path) && !repository.hasCopy(path)) {
            status = "Connect to a guest before opening files"
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        val doubleTap = preview && lastPreviewOpen?.let { (last, time) -> last == path && now - time < DOUBLE_TAP_MS } == true
        lastPreviewOpen = if (preview && !doubleTap) path to now else null
        documents.firstOrNull { it.path == path }?.let {
            if (doubleTap || !preview) keepTab(path)
            selectDocument(path)
            return
        }
        if (preview && !doubleTap && settings.enablePreview && !path.endsWith(".ipynb", ignoreCase = true)) {
            previewRequests += path
        } else {
            previewRequests -= path
        }
        if (background) restoringTabs += path else restoringTabs -= path
        // Images open in the viewer, which reads the file itself; there is no text to load.
        if (isImagePath(path)) {
            if (isGuestPath(path) && vfs.isConnected()) rememberOfflineFile(path)
            addTab(DocumentSession(path, "", null, dirty = false, binary = true), asPreview = previewRequests.remove(path))
            if (!restoringTabs.remove(path)) selectDocument(path)
            return
        }
        busy = true
        status = "Opening $path"
        val openStarted = now
        repository.open(path).whenComplete { result, error ->
            post {
                // A restored tab that can't open (deleted meanwhile) isn't kept for later.
                if (error != null) restorePending.remove(path)
                Perf.log { "open ${path.substringAfterLast('/')}: content after ${android.os.SystemClock.uptimeMillis() - openStarted} ms" }
                Perf.afterNextFrame("open ${path.substringAfterLast('/')}", openStarted)
                if (generateSequence(error) { it.cause }.any { it is io.github.kinteshi.nookraide.document.BinaryFileException }) {
                    busy = false
                    openHex(path)
                } else {
                    showOpenResult(result, error)
                }
            }
        }
    }

    // Hex view ----------------------------------------------------------------------------------

    /** Binary files open in a read-only hex view (VS Code offers its Hex Editor for them). */
    val hexFiles = mutableStateMapOf<String, HexFile>()
    private val hexPageLoads = mutableSetOf<Pair<String, Int>>()

    private fun openHex(path: String) {
        if (isGuestPath(path) && vfs.isConnected()) rememberOfflineFile(path)
        addTab(DocumentSession(path, "", null, dirty = false, binary = true), asPreview = previewRequests.remove(path))
        selectDocument(path)
        status = "${path.substringAfterLast('/')} is binary: shown in the hex view"
        if (isDevicePath(path) || !files.isConnected(path)) {
            // Device files (and offline cached copies) come whole, then split into pages.
            repository.readBytes(path, MAX_HEX_DEVICE_BYTES).whenComplete { bytes, error ->
                post {
                    if (error != null || bytes == null) {
                        status = "Hex view failed: ${error?.cause?.message ?: error?.message}"
                        return@post
                    }
                    hexFiles[path] = HexFile(path, bytes.size.toLong()).also { file ->
                        (0..(bytes.size - 1) / HEX_PAGE_BYTES).forEach { page ->
                            file.pages[page] = bytes.copyOfRange(page * HEX_PAGE_BYTES, minOf(bytes.size, (page + 1) * HEX_PAGE_BYTES))
                        }
                    }
                }
            }
            return
        }
        vfs.stat(path).whenComplete { entry, error ->
            post {
                if (error != null || entry == null) {
                    status = "Hex view failed: ${error?.cause?.message ?: error?.message}"
                } else {
                    hexFiles[path] = HexFile(path, entry.size)
                    // A small file is kept so it reopens offline; read again only when it changed since the last copy.
                    if (isGuestPath(path) && entry.size <= MAX_OFFLINE_FILE_BYTES) {
                        repository.refreshBytesCopy(path, entry.size, entry.modifiedTs)
                    }
                }
            }
        }
    }

    /** Reads the page holding byte [offset] once it is about to show. */
    fun loadHexPage(file: HexFile, page: Int) {
        if (file.pages.containsKey(page) || !hexPageLoads.add(file.path to page)) return
        val offset = page.toLong() * HEX_PAGE_BYTES
        val length = minOf(HEX_PAGE_BYTES.toLong(), file.size - offset).toInt().coerceAtLeast(1)
        repository.readRange(file.path, offset, length).whenComplete { bytes, _ ->
            post {
                hexPageLoads.remove(file.path to page)
                if (bytes != null) file.pages[page] = bytes
            }
        }
    }

    private fun showOpenResult(result: OpenDocument?, error: Throwable?) {
        busy = false
        if (error != null) {
            status = "Open failed: ${error.cause?.message ?: error.message ?: "unknown error"}"
            return
        }
        when (result) {
            is OpenDocument.Editable -> {
                if (isGuestPath(result.document.path) && vfs.isConnected()) rememberOfflineFile(result.document.path)
                val existing = documents.firstOrNull { it.path == result.document.path }
                val session = existing ?: result.document.also { addTab(it, asPreview = previewRequests.remove(it.path)) }
                if (session.path.endsWith(".ipynb", ignoreCase = true) && !openNotebook(session)) {
                    documents.remove(session)
                    return
                }
                // An SVG opens drawn (avf.svg.openAsImage); the breadcrumb's buttons show its source.
                if (existing == null && isSvgPath(session.path) && settings.svgAsImage) markdownPreviews[session.path] = MarkdownPreviewMode.Only
                val background = restoringTabs.remove(session.path)
                if (!background) selectDocument(session.path)
                status = if (session.conflict != null) "Remote changes detected; choose how to resolve" else "Opened ${session.path.substringAfterLast('/')}"
                // A tab restored from this device's copy may be all that's left of the file.
                checkFileExists(session.path)
                fetchLanguagePackIfWanted(session.path)
                notifyDocumentOpened(session)
                trackRustCrate(session.path) {
                    if (!background && (activePath == session.path || documents.any { it.path == session.path })) {
                        ensureLanguageServers(session.path)
                    }
                }
                if (lspLanguageId(session.path) != null) refreshOutline(session)
                if (session.conflict != null) dialog = WorkbenchDialog.Conflict(session)
            }
            is OpenDocument.Paged -> {
                activePath = null
                pagedDocument = result.document
                compactDestination = CompactDestination.Editor
                status = "Large file is read-only and paged"
            }
            null -> status = "Open returned no document"
        }
    }

    fun selectDocument(path: String) {
        activePath = path
        checkFileExists(path)
        persistSession()
        pagedDocument = null
        compactDestination = CompactDestination.Editor
    }

    fun pageLargeFile(direction: Int) {
        val current = pagedDocument ?: return
        repository.page(current.path, current, direction).whenComplete { page, error ->
            post {
                if (error == null) pagedDocument = page else status = "Page load failed: ${error.message}"
            }
        }
    }

    /** Tabs closed by "Save" once their save completes. */
    private val closeAfterSave = mutableSetOf<String>()

    private fun hasUnsavedChanges(path: String): Boolean =
        notebooks[path]?.notebook?.dirty ?: (documents.firstOrNull { it.path == path }?.dirty == true)

    /** The tab's close button and Ctrl+W: asks first when the tab has unsaved changes. */
    fun requestCloseDocument(path: String) {
        if (hasUnsavedChanges(path)) dialog = WorkbenchDialog.ConfirmClose(path) else closeDocument(path)
    }

    /** Tabs still to close after the current Save / Don't save prompt (Close Other Editors). */
    private val closeQueue = ArrayDeque<String>()

    /** Closes [paths], asking about each one with unsaved changes in turn; Cancel stops. */
    fun requestCloseDocuments(paths: List<String>) {
        closeQueue.clear()
        closeQueue.addAll(paths)
        continueClosing()
    }

    private fun continueClosing() {
        while (closeQueue.isNotEmpty()) {
            val path = closeQueue.removeFirst()
            if (hasUnsavedChanges(path)) {
                dialog = WorkbenchDialog.ConfirmClose(path)
                return
            }
            closeDocument(path)
        }
    }

    fun saveAndClose(path: String) {
        dialog = null
        activePath = path
        closeAfterSave += path
        saveActiveDocument()
        continueClosing()
    }

    fun closeDiscarding(path: String) {
        dialog = null
        closeDocument(path)
        repository.forget(path)
        forgetOfflineFile(path)
        continueClosing()
    }

    fun cancelClosing() {
        dialog = null
        closeQueue.clear()
    }

    private fun closeIfPendingAfterSave(path: String) {
        if (closeAfterSave.remove(path)) closeDocument(path)
    }

    fun closeDocument(path: String) {
        deletedFiles.remove(path)
        if (previewTab == path) previewTab = null
        pinnedTabs.remove(path)
        documents.firstOrNull { it.path == path }?.let { closed ->
            closedDocuments.add(closed)
            while (closedDocuments.size > 8) closedDocuments.removeAt(0)
        }
        notifyDocumentClosed(path)
        notebooks.remove(path)?.kernel?.stop()
        markdownPreviews.remove(path)
        hexFiles.remove(path)
        closeNotebookMirror(path)
        documents.removeAll { it.path == path }
        if (documents.isEmpty()) {
            conflictsCache.clear()
            pythonCellsCache.clear()
        }
        if (activePath == path) activePath = documents.lastOrNull()?.path
        persistSession()
        scheduleIdleServerStop()
    }

    // Ports -------------------------------------------------------------------------------------

    /** TCP ports listening in the guest, from the daemon's scan (IPv4 and IPv6 apart). */
    val guestPorts = mutableStateListOf<GuestPort>()
    private var portsConnectedAt = 0L
    /**
     * Ports the view hides unless asked: the daemon's own, Jupyter kernels', the app's bridges,
     * and other users' (the guest's services: ssh, DNS, Linux Terminal's ttyd), whose command
     * the daemon can't read.
     */
    var showInternalPorts by mutableStateOf(false)

    /** One row per port number; the command comes from whichever socket had one. */
    val listedPorts: List<GuestPort>
        get() = guestPorts.groupBy { it.port }.map { (port, sockets) ->
            GuestPort(port, sockets.all { it.ipv6 }, sockets.firstNotNullOfOrNull { it.command })
        }.sortedBy { it.port }

    val visiblePorts: List<GuestPort> get() = listedPorts.filterNot(::isInternalPort)

    fun isInternalPort(port: GuestPort): Boolean {
        val daemonPort = runCatching { Uri.parse(endpoint.replaceFirst("ws", "http")).port }.getOrDefault(-1)
        val command = port.command.orEmpty()
        return port.command == null || port.port == daemonPort || port.port == DAEMON_PORT ||
            INTERNAL_COMMANDS.any { it in command }
    }

    private fun onGuestPort(port: GuestPort, open: Boolean) {
        guestPorts.removeAll { it.port == port.port && it.ipv6 == port.ipv6 }
        if (!open) return
        val known = guestPorts.any { it.port == port.port }
        guestPorts.add(port)
        // The list sent on connecting is not news; a server started since is.
        val settled = android.os.SystemClock.uptimeMillis() - portsConnectedAt > 3_000
        if (settled && !known && settings.portNotifications && !isInternalPort(port)) {
            status = "A server is listening on port ${port.port}${port.command?.let { " (${it.take(40)})" }.orEmpty()}; open it from Ports"
        }
    }

    /** Opens a guest port in the browser; Linux Terminal forwards it to this tablet once allowed. */
    fun openPort(port: GuestPort) = openLink("http://localhost:${port.port}")

    fun copyPortAddress(port: GuestPort) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Address", "http://localhost:${port.port}"))
        status = "Copied http://localhost:${port.port}"
    }

    // Tabs --------------------------------------------------------------------------------------

    /** The preview tab (italic): the next file opened with a single tap replaces it (`workbench.editor.enablePreview`). */
    var previewTab by mutableStateOf<String?>(null)
        private set
    /** Pinned tabs: first in the strip, left open by Close Other Editors, and saved with the folder. */
    val pinnedTabs = mutableStateListOf<String>()
    /** Files being opened as the preview tab. */
    private val previewRequests = mutableSetOf<String>()
    private var lastPreviewOpen: Pair<String, Long>? = null

    /** Puts a newly opened tab in the strip: pinned ones after the other pinned, a preview in place of the old preview. */
    private fun addTab(document: DocumentSession, asPreview: Boolean) {
        val oldPreview = previewTab?.takeIf { asPreview }?.let { path -> documents.firstOrNull { it.path == path } }
        when {
            document.path in pinnedTabs -> documents.add(documents.count { it.path in pinnedTabs }, document)
            oldPreview != null && !oldPreview.dirty -> {
                val index = documents.indexOf(oldPreview)
                closeDocument(oldPreview.path)
                documents.add(index.coerceIn(0, documents.size), document)
            }
            else -> {
                // A restored tab goes before the first restored tab that came after it.
                val place = restoreOrder[document.path]
                val before = if (place == null) -1 else documents.indexOfFirst { (restoreOrder[it.path] ?: -1) > place }
                if (before >= 0) documents.add(before, document) else documents.add(document)
            }
        }
        if (restorePending.remove(document.path) && restorePending.isEmpty()) restoreOrder.clear()
        if (asPreview) previewTab = document.path
    }

    /** The preview tab stays open: edited, double-tapped, pinned, or Keep Editor Open. */
    fun keepTab(path: String) {
        if (previewTab == path) {
            previewTab = null
            persistSession()
        }
    }

    fun pinTab(path: String) {
        if (path in pinnedTabs) return
        keepTab(path)
        val document = documents.firstOrNull { it.path == path } ?: return
        documents.remove(document)
        documents.add(documents.count { it.path in pinnedTabs }, document)
        pinnedTabs.add(path)
        persistSession()
    }

    fun unpinTab(path: String) {
        if (!pinnedTabs.remove(path)) return
        val document = documents.firstOrNull { it.path == path } ?: return
        documents.remove(document)
        documents.add(documents.count { it.path in pinnedTabs }, document)
        persistSession()
    }

    /** Close Other Editors leaves [path] and the pinned tabs. */
    fun closeOtherTabs(path: String) {
        requestCloseDocuments(documents.map { it.path }.filter { it != path && it !in pinnedTabs })
    }

    /** Close All Editors; pinned tabs stay, as in VS Code. */
    fun closeAllTabs() {
        requestCloseDocuments(documents.map { it.path }.filter { it !in pinnedTabs })
    }

    // Files in and out of the app (group 9) ----------------------------------------------------------

    /** The device's pickers (Android's file picker), set by the workbench: save a file or a zip, pick a folder, pick files. */
    var devicePickers: DevicePickers? = null
    /** A transfer's progress for the banner; null when none runs. */
    var transfer by mutableStateOf<TransferProgress?>(null)
        private set
    private val transferCancelled = java.util.concurrent.atomic.AtomicBoolean(false)
    private val transfers = Executors.newSingleThreadExecutor()
    private val fileTransfers by lazy { FileTransfers(files, context.contentResolver, transferCancelled) }
    /** What the next save picker's answer is for. */
    private var pendingSave: PendingSave? = null
    /** Where the next import picker's answer goes (a guest folder). */
    private var pendingImportFolder: String? = null
    /** What the folder picker's answer is for. */
    private var treePickedFor = TreePurpose.Import

    private enum class TreePurpose { Save, Import, Workspace }

    private data class PendingSave(val paths: List<String>, val plan: TransferPlan, val zip: Boolean)

    fun cancelTransfer() {
        transferCancelled.set(true)
    }

    /**
     * Runs [work] on the transfer thread with the progress banner: [title] while it runs, [done] said after.
     * One at a time; a cancel or failure is said in the status bar.
     */
    private fun runTransfer(title: String, work: (progress: (files: Int, totalFiles: Int, bytes: Long, totalBytes: Long) -> Unit) -> String) {
        if (transfer != null) {
            status = "Another transfer is running; wait for it or cancel it"
            return
        }
        transferCancelled.set(false)
        transfer = TransferProgress(title, 0, 0, 0, 0)
        var lastPost = 0L
        transfers.execute {
            val result = runCatching {
                work { files, totalFiles, bytes, totalBytes ->
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastPost > 120 || files == totalFiles) {
                        lastPost = now
                        post { transfer = TransferProgress(title, files, totalFiles, bytes, totalBytes) }
                    }
                }
            }
            post {
                transfer = null
                result.onSuccess { status = it }
                result.onFailure { error ->
                    val message = failureMessage(error)
                    status = when {
                        error is TransferCancelled -> "$title: cancelled"
                        // Older daemons read at most 256 MiB of a file, even in chunks (lifted in batch 62's check).
                        "paging limit" in message -> "$title failed: the guest's daemon can't send files over 256 MB yet; update it (Set up the guest again)"
                        else -> "$title failed: $message"
                    }
                }
            }
        }
    }

    /** A counter for [runTransfer]'s progress over [plan]. */
    private class Counter(val plan: TransferPlan, val report: (Int, Int, Long, Long) -> Unit) {
        var files = 0
        var bytes = 0L
        fun file() { files++; report(files, plan.files.size, bytes, plan.totalBytes) }
        fun bytes(count: Int) { bytes += count; report(files, plan.files.size, bytes, plan.totalBytes) }
    }

    private fun needsGuest(paths: List<String>): Boolean {
        if (paths.any(::isGuestPath) && !connected) {
            status = "Connect to the guest to carry its files; offline, only the open files' copies are here"
            return true
        }
        return false
    }

    /**
     * Share (G25): one file as itself, several files as several, anything with a folder as one zip; through Android's
     * share sheet, from a copy in the app's cache (`cache/shared`, emptied before each share).
     */
    fun shareEntries(paths: List<String>) {
        if (paths.isEmpty() || needsGuest(paths)) return
        runTransfer("Preparing to share") { progress ->
            val plan = fileTransfers.plan(paths)
            if (plan.totalBytes > MAX_TRANSFER_SHARE_BYTES) {
                throw java.io.IOException("${formatBytes(plan.totalBytes)} is more than sharing takes (${formatBytes(MAX_TRANSFER_SHARE_BYTES)}); save it to the device instead")
            }
            val folder = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
            folder.listFiles()?.forEach { it.deleteRecursively() }
            val counter = Counter(plan, progress)
            val made = if (plan.hasFolders || plan.files.size > MAX_SHARED_FILES) {
                val archive = java.io.File(folder, archiveName(paths))
                archive.outputStream().use { fileTransfers.zip(plan, it, counter::file, counter::bytes) }
                listOf(archive)
            } else {
                plan.files.map { file ->
                    java.io.File(folder, file.name.substringAfterLast('/')).also { target ->
                        target.outputStream().use { fileTransfers.copyOut(file, it, counter::bytes) }
                        counter.file()
                    }
                }
            }
            post { sendFiles(made) }
            "Shared ${made.singleOrNull()?.name ?: "${made.size} files"}"
        }
    }

    /** Hands [files] (in `cache/shared`) to the share sheet. */
    private fun sendFiles(files: List<java.io.File>) {
        val uris = files.map { androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
        val types = files.map { mimeTypeFor(it.name) }.toSet()
        val send = if (uris.size == 1) {
            android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = types.single()
                putExtra(android.content.Intent.EXTRA_STREAM, uris.single())
            }
        } else {
            android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
                type = types.singleOrNull() ?: "*/*"
                putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val title = if (files.size == 1) "Share ${files.single().name}" else "Share ${files.size} files"
        runCatching {
            context.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { status = "Share failed: ${it.message}" }
    }

    /** Share [text] (G26: the editor's selection, an output) through the share sheet. */
    fun shareText(text: String, title: String = "Share selection") {
        if (text.isEmpty()) {
            status = "Select some text to share"
            return
        }
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { status = "Share failed: ${it.message}" }
    }

    /** The selected text where the focus is: the editor, or a notebook's selected cell. */
    fun focusedSelection(): String {
        val notebook = activeNotebook
        if (notebook != null && focusArea != FocusArea.Editor) {
            val state = notebook.selectedCell?.let { notebook.cellEditors[it] } ?: return ""
            val range = state.selection
            return state.text.substring(minOf(range.start, range.end), maxOf(range.start, range.end))
        }
        return runCatching { editorSurface?.selectedText.orEmpty() }.getOrDefault("")
    }

    /** Share the active file: what's in the editor (unsaved changes too) for a text file; the file itself otherwise. */
    fun shareActiveFile() {
        val document = activeDocument
        val path = activePath ?: return
        if (document == null || !isWorkspaceFile(path) && !path.startsWith("scratch:")) {
            if (isWorkspaceFile(path)) shareEntries(listOf(path)) else status = "Only workspace and untitled files can be shared from here"
            return
        }
        val name = path.substringAfterLast('/').let { if (path.startsWith("scratch:") && !it.contains('.')) "$it.txt" else it }
        io.execute {
            val result = runCatching {
                val folder = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
                folder.listFiles()?.forEach { it.deleteRecursively() }
                java.io.File(folder, name).apply { writeText(document.text) }
            }
            post { result.onSuccess { sendFiles(listOf(it)) }.onFailure { status = "Share failed: ${it.message}" } }
        }
    }

    /** Save to the device (G27): walks [paths] for their size, then asks how (one file as itself, or a zip, or a folder). */
    fun beginSaveToDevice(paths: List<String>) {
        if (paths.isEmpty() || needsGuest(paths)) return
        dialog = WorkbenchDialog.SaveToDevice(paths)
        transfers.execute {
            transferCancelled.set(false)
            val plan = runCatching { fileTransfers.plan(paths) }
            post {
                val shown = dialog as? WorkbenchDialog.SaveToDevice ?: return@post
                if (shown.paths != paths) return@post
                dialog = plan.fold({ shown.copy(plan = it) }, { shown.copy(error = failureMessage(it)) })
            }
        }
    }

    /** The save dialog's choice: as itself or a zip through the save picker, or into a device folder. */
    fun chooseSaveTarget(save: WorkbenchDialog.SaveToDevice, how: SaveHow) {
        val plan = save.plan ?: return
        val pickers = devicePickers ?: return
        dialog = null
        when (how) {
            SaveHow.Folder -> {
                pendingSave = PendingSave(save.paths, plan, zip = false)
                treePickedFor = TreePurpose.Save
                pickers.openTree()
            }
            SaveHow.Zip -> {
                pendingSave = PendingSave(save.paths, plan, zip = true)
                pickers.createZip(archiveName(save.paths))
            }
            SaveHow.File -> {
                pendingSave = PendingSave(save.paths, plan, zip = false)
                pickers.createFile(plan.files.single().name)
            }
        }
    }

    /** The save picker's answer: [uri] to write the file or the zip to. */
    fun onSaveDocumentPicked(uri: android.net.Uri?) {
        val save = pendingSave.also { pendingSave = null } ?: return
        if (uri == null) return
        runTransfer("Saving to the device") { progress ->
            val counter = Counter(save.plan, progress)
            try {
                (context.contentResolver.openOutputStream(uri, "w") ?: throw java.io.IOException("Couldn't write there")).use { out ->
                    if (save.zip) fileTransfers.zip(save.plan, out, counter::file, counter::bytes) else {
                        fileTransfers.copyOut(save.plan.files.single(), out, counter::bytes)
                        counter.file()
                    }
                }
            } catch (error: Exception) {
                // Cancelled or failed: no half-written file left where it was saved.
                runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
                throw error
            }
            "Saved ${if (save.zip) archiveName(save.paths) else save.plan.files.single().name} to the device"
        }
    }

    /** The folder picker's answer: a device folder to save into, or to import from. */
    fun onTreePicked(uri: android.net.Uri?) {
        if (treePickedFor == TreePurpose.Workspace) {
            treePickedFor = TreePurpose.Import
            uri?.let(::openDeviceFolder)
            return
        }
        if (treePickedFor == TreePurpose.Save) {
            treePickedFor = TreePurpose.Import
            val save = pendingSave.also { pendingSave = null } ?: return
            if (uri == null) return
            runTransfer("Saving to the device") { progress ->
                val counter = Counter(save.plan, progress)
                fileTransfers.saveToTree(save.plan, uri, counter::file, counter::bytes)
                "Saved ${if (save.plan.files.size == 1) save.plan.files.single().name else "${save.plan.files.size} files"} to the device"
            }
            return
        }
        val folder = pendingImportFolder.also { pendingImportFolder = null } ?: return
        if (uri == null) return
        val name = runCatching {
            context.contentResolver.query(
                android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, android.provider.DocumentsContract.getTreeDocumentId(uri)),
                arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "Imported"
        dialog = WorkbenchDialog.Import(listOf(DeviceItem(uri, name, folder = true, size = 0)), folder)
    }

    /** Import (G28): files from the device into [folder] (the current Explorer folder by default). */
    fun beginImportFiles(folder: String = importFolder()) {
        if (needsGuest(listOf(folder))) return
        pendingImportFolder = folder
        devicePickers?.openFiles?.invoke()
    }

    /** Import (G28): a whole folder from the device into [folder]. */
    fun beginImportFolder(folder: String = importFolder()) {
        if (needsGuest(listOf(folder))) return
        pendingImportFolder = folder
        treePickedFor = TreePurpose.Import
        devicePickers?.openTree?.invoke()
    }

    private fun importFolder(): String = currentDirectory.ifEmpty { workspaceRoot ?: roots.firstOrNull().orEmpty() }

    fun onImportFilesPicked(uris: List<android.net.Uri>) {
        val folder = pendingImportFolder.also { pendingImportFolder = null } ?: return
        if (uris.isEmpty()) return
        val items = uris.map { uri ->
            val (name, size) = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) to (if (it.isNull(1)) 0L else it.getLong(1)) else null }
            }.getOrNull() ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "file") to 0L
            DeviceItem(uri, name.replace('/', '_'), folder = false, size = size)
        }
        dialog = WorkbenchDialog.Import(items, folder)
    }

    /** The import dialog's Import: each item into [folder], a taken name kept beside it or replaced. */
    fun runImport(import: WorkbenchDialog.Import, folder: String, replace: Boolean) {
        val target = folder.trim().trimEnd('/').ifEmpty { importFolder() }
        dialog = null
        runTransfer("Importing") { progress ->
            fileTransfers.makeFolder(target)
            // Each picked item's files, with the names they get under the target.
            val work = mutableListOf<Pair<DeviceItem, String>>()
            val folders = mutableListOf<String>()
            import.items.forEach { item ->
                val top = if (replace) item.name else fileTransfers.freeName(target, item.name)
                if (item.folder) {
                    val (_, files, subfolders) = fileTransfers.deviceTree(item.uri)
                    folders += top
                    folders += subfolders.map { "$top/$it" }
                    work += files.map { (file, relative) -> file to "$top/$relative" }
                } else {
                    work += item to top
                }
            }
            val total = work.sumOf { it.first.size }
            var files = 0
            var bytes = 0L
            folders.forEach { fileTransfers.makeFolder("$target/$it") }
            work.forEach { (item, name) ->
                try {
                    (context.contentResolver.openInputStream(item.uri) ?: throw java.io.IOException("Couldn't read ${item.name}")).use { input ->
                        fileTransfers.copyIn(input, "$target/$name") { count -> bytes += count; progress(files, work.size, bytes, total) }
                    }
                } catch (error: Exception) {
                    // The file it was partway through goes (to the daemon's trash); the finished ones stay.
                    runCatching { this.files.delete("$target/$name").get(30, java.util.concurrent.TimeUnit.SECONDS) }
                    post { afterFileSystemChange() }
                    throw if (error is TransferCancelled) TransferCancelled() else error
                }
                files++
                progress(files, work.size, bytes, total)
            }
            post {
                afterFileSystemChange()
                work.singleOrNull()?.let { (_, name) -> openPath("$target/$name") }
            }
            "Imported ${work.singleOrNull()?.second?.substringAfterLast('/') ?: "${work.size} files"} into ${displayName(target)}"
        }
    }

    // Folders kept available offline (G29 b) -----------------------------------------------------------

    private val offlineSearches = java.util.concurrent.ConcurrentHashMap<Long, java.util.concurrent.atomic.AtomicBoolean>()
    private val offlineSearchIds = java.util.concurrent.atomic.AtomicLong(2_000_000_000L)

    /** Find in files over a kept folder's copies, streamed as the daemon's search is (same results panel). */
    private fun searchOfflineCopies(query: io.github.kinteshi.nookraide.transport.SearchQuery, listener: (SearchEvent) -> Unit): Long {
        val requestId = offlineSearchIds.incrementAndGet()
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        offlineSearches[requestId] = cancelled
        val root = query.roots.first().trimEnd('/')
        Thread({
            val started = System.currentTimeMillis()
            var total = 0
            var truncated = false
            runCatching {
                val matcher = lineMatcher(query)
                for (file in offlineIndex.filesUnder(root).sortedBy { it.path }) {
                    if (cancelled.get() || truncated) break
                    val relative = file.path.removePrefix("$root/")
                    if (isExcluded(file.path)) continue
                    if (query.include.isNotEmpty() && query.include.none { globMatches(it, relative) }) continue
                    if (query.exclude.any { globMatches(it, relative) }) continue
                    val text = repository.copyText(file.path) ?: continue
                    text.lineSequence().forEachIndexed { index, line ->
                        if (truncated) return@forEachIndexed
                        matcher(line).forEach { (column, length) ->
                            if (total >= query.maxResults) { truncated = true; return@forEach }
                            total++
                            listener(SearchEvent.Match(requestId, file.path, index + 1, column, length, line.take(2_048)))
                        }
                    }
                }
            }.onFailure { error -> if (!cancelled.get()) listener(SearchEvent.Error(requestId, error.message ?: "Search failed")) }
            if (!cancelled.get()) listener(SearchEvent.Done(requestId, total, truncated, (System.currentTimeMillis() - started).toInt()))
            offlineSearches.remove(requestId)
        }, "offline-search").start()
        return requestId
    }

    private val offlineIndex get() = files.offline!!

    /** Bumped when a folder is kept or dropped, so Explorer's marks and menus redraw. */
    var offlineFoldersRevision by mutableStateOf(0)
        private set

    /** A kept folder's last sync, for Settings. */
    fun offlineTree(folder: String): OfflineIndex.Tree? = offlineFoldersRevision.let { offlineIndex.tree(folder) }

    fun isKeptOffline(folder: String): Boolean = offlineFoldersRevision.let { offlineIndex.isKept(folder) }

    /** The kept folders of the open workspace's guest, for Settings. */
    val keptOfflineFolders: List<String> get() = offlineFoldersRevision.let { offlineIndex.folders }

    /** Explorer and Quick Open are served from a kept folder's last sync: the workspace is the guest's, which is away. */
    val offlineServed: Boolean get() = offlineFoldersRevision.let { workspaceRoot?.let(files::servesOffline) == true }

    /** Explorer's "Keep available offline" on [folder]: its text files copied to this device and its listing kept. */
    fun keepOffline(folder: String) {
        if (!connected || !isGuestPath(folder)) {
            status = "Connect to the guest to keep its files on this device"
            return
        }
        runTransfer("Keeping ${folder.substringAfterLast('/')} offline") { progress -> syncOfflineFolder(folder, progress) }
    }

    /** Stops keeping [folder]: its listing goes, and its copies without unsaved edits (open tabs keep theirs). */
    fun stopKeepingOffline(folder: String) {
        val tree = offlineIndex.tree(folder) ?: return
        offlineIndex.remove(folder)
        offlineFoldersRevision++
        val open = documents.map { it.path }.toSet()
        io.execute { tree.entries.filter { !it.isDirectory && it.path !in open }.forEach { repository.forgetCleanCopy(it.path) } }
        status = "${folder.substringAfterLast('/')} is no longer kept offline"
    }

    /** After connecting: each kept folder of this guest syncs, one after the other, in one progress card. */
    private fun updateOfflineFolders(guestRoots: List<String>) {
        val kept = offlineIndex.folders.filter { folder -> guestRoots.any { isPathWithinRoot(folder, it) } }
        if (kept.isEmpty() || transfer != null) return
        runTransfer("Updating offline copies") { progress ->
            kept.joinToString("; ") { folder -> syncOfflineFolder(folder, progress) }
        }
    }

    /**
     * Walks [folder] in the guest, keeps a copy of each text file that changed since (up to the limits), drops the copies
     * of files gone from it, and saves its listing. Unsaved edits are never touched. Blocking, on the transfer thread.
     */
    private fun syncOfflineFolder(folder: String, progress: (Int, Int, Long, Long) -> Unit): String {
        fun cancelled() { if (transferCancelled.get()) throw TransferCancelled() }
        val entries = mutableListOf<FileEntry>()
        val queue = ArrayDeque(listOf(folder))
        while (queue.isNotEmpty()) {
            cancelled()
            val dir = queue.removeFirst()
            files.listDir(dir).get(2, TimeUnit.MINUTES).sortedBy { it.name }.forEach { entry ->
                if (isExcluded(entry.path)) return@forEach
                entries += entry
                if (entry.isDirectory && walksIntoForQuickOpen(entry.name)) queue.addLast(entry.path)
            }
        }
        val candidates = entries.filter { !it.isDirectory }
        val skipped = mutableListOf<String>()
        var total = 0L
        val kept = candidates.filter { file ->
            val fits = file.size <= MAX_OFFLINE_FILE_BYTES && total + file.size <= MAX_OFFLINE_TOTAL_BYTES
            if (fits) total += file.size else skipped += file.path
            fits
        }.let { list -> list.take(MAX_OFFLINE_FILES).also { skipped += list.drop(MAX_OFFLINE_FILES).map(FileEntry::path) } }
        var done = 0
        var bytes = 0L
        var binary = 0
        kept.forEach { file ->
            cancelled()
            val state = repository.copyState(file.path)
            val current = state is CopyState.Edited ||
                (state as? CopyState.Clean)?.modifiedTs == file.modifiedTs
            if (!current && !repository.storeCopy(file.path, file.size, file.modifiedTs).get(2, TimeUnit.MINUTES)) {
                skipped += file.path
                binary++
            }
            done++
            bytes += file.size
            progress(done, kept.size, bytes, total)
        }
        // Files gone from the guest since the last sync: their copies go too (unless edited here).
        val present = candidates.map { it.path }.toSet()
        val open = documents.map { it.path }.toSet()
        offlineIndex.tree(folder)?.entries?.filter { !it.isDirectory && it.path !in present && it.path !in open }
            ?.forEach { repository.forgetCleanCopy(it.path) }
        offlineIndex.save(OfflineIndex.Tree(folder, entries, System.currentTimeMillis(), skipped, total))
        post { offlineFoldersRevision++ }
        val name = folder.substringAfterLast('/')
        return "$name kept offline: ${kept.size - binary} files, ${formatBytes(total)}" +
            if (skipped.isNotEmpty()) " (${skipped.size} left out: binary or too large)" else ""
    }

    /** Copy the paths of [paths] (the selection bar), one per line. */
    fun copyPaths(paths: List<String>) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Paths", paths.joinToString("\n")))
        status = if (paths.size == 1) "Copied ${paths.single()}" else "Copied ${paths.size} paths"
    }

    fun copyPath(path: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Path", path))
        status = "Copied $path"
    }

    // Markdown preview ----------------------------------------------------------------------------

    /** Markdown files shown with their preview, beside the editor or instead of it. */
    val markdownPreviews = mutableStateMapOf<String, MarkdownPreviewMode>()

    /** Ctrl+Shift+V and Ctrl+K V; the same again goes back to the editor alone. */
    fun toggleMarkdownPreview(mode: MarkdownPreviewMode, path: String? = activePath) {
        if (path == null || !hasPreview(path)) {
            status = "The preview is for Markdown and SVG files"
            return
        }
        if (markdownPreviews[path] == mode) markdownPreviews.remove(path) else markdownPreviews[path] = mode
    }

    /**
     * A link tapped in the preview. Relative links resolve against the file's folder under
     * [MARKDOWN_BASE_HOST]: guest files open in the editor (folders in Explorer); web links open
     * in the browser.
     */
    fun openMarkdownLink(url: String) {
        val path = markdownUrlPath(url)
        if (path != null) {
            val allowed = isTreePath(path) ||
                roots.any { isPathWithinRoot(path, it) } ||
                (workspaceRoot != null && isPathWithinRoot(path, workspaceRoot!!)) ||
                repository.hasCopy(path)
            if (!allowed) {
                status = "$path is outside the guest's folders"
                return
            }
            if (!files.isConnected(path) && !files.servesOffline(path) && repository.hasCopy(path)) {
                openPath(path)
                return
            }
            files.stat(path).whenComplete { entry, error ->
                post {
                    when {
                        error != null -> status = "No file at $path"
                        entry.isDirectory -> navigateToDirectory(path)
                        else -> openPath(path)
                    }
                }
            }
            return
        }
        val uri = android.net.Uri.parse(url)
        if (uri.scheme in setOf("http", "https", "mailto")) {
            openLink(url)
        }
    }

    /** Links and images of a notebook's Markdown, relative to [notebookPath]'s folder. */
    internal fun markdownSource(notebookPath: String, attachments: JsonObject?): MarkdownSource =
        MarkdownSource(
            markdownBaseUrl(notebookPath.substringBeforeLast('/', "")),
            attachments,
            { url -> post { openMarkdownLink(url) } },
            ::readPreviewImage,
        )

    /** Markdown and SVG files have a preview beside or instead of their text. */
    fun hasPreview(path: String): Boolean = isMarkdownPath(path) || isSvgPath(path)

    /** The image viewer's file, read on its loader thread (guest, offline copy or device; up to [MAX_PREVIEW_IMAGE_BYTES]). */
    fun readImageBytes(path: String): ByteArray {
        if (isGuestPath(path) && !vfs.isConnected() && !repository.hasCopy(path)) {
            throw java.io.IOException("Connect to the guest to show this image")
        }
        if (!isGuestPath(path) || !vfs.isConnected()) return repository.readBytes(path, MAX_PREVIEW_IMAGE_BYTES).get(30, TimeUnit.SECONDS)
        // A copy as of the guest's modification time is shown as is: no download, and nothing stored again. Otherwise
        // the image is read and, when small, kept so it shows offline.
        val cacheScope = connectedProfileId ?: profileId
        val entry = vfs.stat(path).get(30, TimeUnit.SECONDS)
        if (cacheScopeForPath(path) != cacheScope) throw java.io.IOException("Connection changed while reading $path")
        repository.currentCopyBytes(path, entry.modifiedTs)?.let { return it }
        val bytes = repository.readBytes(path, MAX_PREVIEW_IMAGE_BYTES).get(30, TimeUnit.SECONDS)
        if (bytes.size <= MAX_OFFLINE_FILE_BYTES && cacheScopeForPath(path) == cacheScope) {
            runCatching { repository.storeBytesCopy(path, bytes, entry.modifiedTs, cacheScope) }
        }
        return bytes
    }

    /** Ctrl+= and Ctrl+- on an image tab: the viewer zooms by [ImageZoomRequest.step]. */
    var imageZoomRequest by mutableStateOf<ImageZoomRequest?>(null)
        private set

    private fun zoomEditorOrImage(step: Int) {
        val path = activePath
        if (path != null && (isImagePath(path) || (isSvgPath(path) && markdownPreviews[path] == MarkdownPreviewMode.Only))) {
            imageZoomRequest = ImageZoomRequest(path, step, (imageZoomRequest?.id ?: 0) + 1)
        } else {
            zoomEditor(step.toFloat())
        }
    }

    /** An image the preview shows, read from the guest, this device's folder or an offline copy (on the loader thread). */
    fun readPreviewImage(path: String): ByteArray? {
        if (isGuestPath(path)) {
            val allowed = roots.any { isPathWithinRoot(path, it) } ||
                (workspaceRoot != null && isPathWithinRoot(path, workspaceRoot!!)) ||
                repository.hasCopy(path)
            if (!allowed) return null
            if (!files.isConnected(path) && !repository.hasCopy(path)) return null
        }
        return runCatching { repository.readBytes(path, MAX_PREVIEW_IMAGE_BYTES).get(15, TimeUnit.SECONDS) }.getOrNull()
    }

    fun onDocumentEdited(document: DocumentSession, dirtyChanged: Boolean = true) {
        if (dirtyChanged || previewTab == document.path) documentRevision++
        if (previewTab == document.path) keepTab(document.path)
        scheduledEditRefresh?.cancel(false)
        scheduledEditRefresh = timer.schedule({ post { editRevision++ } }, 180, TimeUnit.MILLISECONDS)
        synchronized(scheduledDraftWrites) {
            scheduledDraftWrites.remove(document.path)?.cancel(false)
            scheduledDraftWrites[document.path] = timer.schedule(
                {
                    io.execute {
                        // The draft is a crash copy; failing to write one (a full disk) must not crash the app.
                        runCatching { repository.persistDraft(document) }.onFailure { error ->
                            android.util.Log.w("NookraIDE", "Draft of ${document.path} not saved", error)
                        }
                        synchronized(scheduledDraftWrites) { scheduledDraftWrites.remove(document.path) }
                    }
                },
                350,
                TimeUnit.MILLISECONDS,
            )
        }
        scheduleAutoSave(document.path)
    }

    private fun scheduleAutoSave(path: String) {
        if (settings.autoSave != AutoSaveMode.AfterDelay || path.startsWith("scratch:")) return
        scheduledAutoSave?.cancel(false)
        scheduledAutoSave = timer.schedule({ post { autoSave(path) } }, settings.autoSaveDelayMs.toLong(), TimeUnit.MILLISECONDS)
    }

    /** Saves [path] if it has unsaved changes; scratch files stay local (saving them asks for a name). */
    private fun autoSave(path: String) {
        if (path.startsWith("scratch:")) return
        val session = notebooks[path]
        when {
            session != null -> if (session.notebook.dirty) saveNotebook(session)
            else -> documents.firstOrNull { it.path == path }?.takeIf { it.dirty }?.let { saveDocument(it, automatic = true) }
        }
    }

    private fun autoSaveAll() = documents.map { it.path }.forEach(::autoSave)

    fun saveActiveDocument() {
        activeNotebook?.let {
            saveNotebook(it)
            return
        }
        val document = activeDocument?.takeUnless { it.binary } ?: return
        if (document.path.startsWith("scratch:")) {
            if (workspaceAvailable) {
                beginSaveAs(document)
                return
            }
            document.markSaved(document.text)
            repository.persistDraft(document)
            documentRevision++
            status = "Saved locally; connect to save it to the guest"
            return
        }
        if (settings.formatOnSave && formattingClientFor(document.path)?.isReady == true) {
            formatActiveDocument { saveDocument(document) }
        } else {
            saveDocument(document)
        }
    }

    /** [automatic]: an auto save, which leaves the cursor's line untrimmed (as VS Code does). */
    private fun saveDocument(document: DocumentSession, automatic: Boolean = false) {
        if (document.path in deletedFiles) {
            // Only an asked-for save brings a deleted file back: auto-save would undo the deletion.
            if (!automatic) restoreDeletedFile(document) { saveDocument(document) }
            return
        }
        applySaveCleanups(document, automatic)
        status = "Saving ${displayName(document.path)}"
        repository.save(document).whenComplete { result, error ->
            post {
                documentRevision++
                if (error != null) {
                    status = "Save failed: ${error.cause?.message ?: error.message}"
                    return@post
                }
                when (result) {
                    is SaveResult.Saved -> {
                        status = "Saved ${displayPath(document.path)}"
                        if (document.path.endsWith(".code-snippets")) workspaceRoot?.let(::reloadWorkspaceSnippets)
                        if (document.path.endsWith("/.vscode/launch.json")) workspaceRoot?.let(::reloadLaunchConfigurations)
                        if (movedBreakpointFiles.remove(document.path)) sendBreakpoints(document.path)
                        if (settings.gitBlame && document.path == activePath) loadBlame(document.path)
                        refreshGitStatus()
                        closeIfPendingAfterSave(document.path)
                    }
                    SaveResult.QueuedOffline -> {
                        status = "Saved locally; queued until guest reconnects"
                        if (document.path.endsWith(".code-snippets")) workspaceRoot?.let(::reloadWorkspaceSnippets)
                        if (document.path.endsWith("/.vscode/launch.json")) workspaceRoot?.let(::reloadLaunchConfigurations)
                        closeIfPendingAfterSave(document.path)
                    }
                    is SaveResult.Conflict -> {
                        closeAfterSave.remove(document.path)
                        dialog = WorkbenchDialog.Conflict(document)
                        status = "Save conflict: remote file changed"
                    }
                }
            }
        }
    }

    fun keepLocalAfterConflict(document: DocumentSession) {
        repository.keepLocalAfterConflict(document).whenComplete { _, error ->
            post {
                dialog = null
                documentRevision++
                status = if (error != null) "Save failed: ${error.message}" else "Saved local draft over guest version"
            }
        }
    }

    fun loadRemoteAfterConflict(document: DocumentSession) {
        repository.discardLocalForRemote(document).whenComplete { _, error ->
            post {
                dialog = null
                documentRevision++
                if (activePath == document.path) editorSurface?.setText(document.text)
                notifyDocumentChanged(document.path, document.version, document.text)
                status = if (error == null) (if (isTreePath(document.path)) "Loaded the changed file" else "Loaded guest version") else "Reload failed: ${error.message}"
            }
        }
    }

    /** Ctrl+N: a plain-text scratch editor; saving it asks where to put it. */
    fun newUntitledFile() {
        val name = nextUntitledName(documents.map { it.path })
        val document = DocumentSession("scratch:/$name", "", baseModifiedTs = null, dirty = false)
        documents.add(document)
        selectDocument(document.path)
        status = "Created $name"
    }

    /** Onboarding launchpad: opens a syntax-highlighted Kotlin scratch buffer usable with zero setup. */
    fun openSamplePlayground() {
        completeOnboarding()
        val path = "scratch:/Welcome.kt"
        val existing = documents.firstOrNull { it.path == path }
        if (existing != null) {
            selectDocument(existing.path)
            return
        }
        val sample = buildString {
            appendLine("// Welcome to Nookra IDE — edit here, try Ctrl+P (Quick Open),")
            appendLine("// or open Settings > Appearance to switch between Classic and Material You themes.")
            appendLine()
            appendLine("data class Mode(val name: String, val highlightedBuiltIn: Boolean)")
            appendLine()
            appendLine("fun main() {")
            appendLine("    val mode = Mode(\"This device\", highlightedBuiltIn = true)")
            appendLine("    println(\"Ready to code in \${mode.name}!\")")
            appendLine("}")
        }
        documents.add(DocumentSession(path, sample, baseModifiedTs = null, dirty = false))
        selectDocument(path)
        status = "Opened Welcome.kt sample — works offline with built-in highlighting"
    }

    /**
     * The status bar's language for an untitled file. The language follows the name's extension
     * (as it does for saved files), so "Python" makes `Untitled-1` into `Untitled-1.py`.
     */
    fun setUntitledLanguage(label: String) {
        dialog = null
        val document = activeDocument?.takeIf { it.path.startsWith("scratch:") } ?: return
        val extension = UNTITLED_LANGUAGES[label] ?: return
        val name = document.path.substringAfterLast('/')
        val base = if (document.languageId.isEmpty()) name else name.substringBeforeLast('.')
        val target = "scratch:/" + if (extension.isEmpty()) base else "$base.$extension"
        if (target == document.path) return
        if (documents.any { it.path == target }) {
            status = "${target.removePrefix("scratch:/")} is already open"
            return
        }
        notifyDocumentClosed(document.path)
        forgetDiagnostics(diagnosticUri(document.path))
        val renamed = document.copy(path = target)
        documents[documents.indexOf(document)] = renamed
        selectDocument(target)
        notifyDocumentOpened(renamed)
        ensureLanguageServers(target)
        status = "Language set to $label"
    }

    /** Drops what servers reported for a document that no longer exists under that URI. */
    private fun forgetDiagnostics(uri: String) {
        diagnosticsByClient.values.forEach { it.remove(uri) }
        diagnostics.removeAll { it.uri == uri }
    }

    // File operations -------------------------------------------------------------------------

    /** Folder that New File/Folder and Save As start from: the Explorer's, else the workspace. */
    private fun explorerParent(): String? = currentDirectory.ifEmpty { null } ?: workspaceRoot

    fun beginNewEntry(folder: Boolean, parent: String? = explorerParent()) {
        if (parent == null || !files.isConnected(parent)) {
            status = "Connect to a guest to create files"
            return
        }
        dialog = WorkbenchDialog.PathPrompt(if (folder) PathAction.NewFolder(parent) else PathAction.NewFile(parent), "")
    }

    fun beginRenameEntry(path: String? = activePath) {
        if (path == null || !isWorkspaceFile(path)) {
            status = "Open or select a saved file to rename"
            return
        }
        dialog = WorkbenchDialog.PathPrompt(PathAction.Rename(path), path.substringAfterLast('/'))
    }

    fun beginDeleteEntry(path: String? = activePath, isDirectory: Boolean = false) {
        if (path == null || !(isGuestPath(path) || isTreePath(path))) {
            status = "Open or select a saved file to delete"
            return
        }
        beginDeleteEntries(listOf(path), isDirectory)
    }

    /** Asks first (`explorer.confirmDelete`); Undo is offered either way. */
    fun beginDeleteEntries(paths: List<String>, isDirectory: Boolean = false) {
        // A folder and something inside it: deleting the folder covers both.
        val roots = paths.distinct().filter { path -> paths.none { other -> other != path && path.startsWith("$other/") } }
        if (roots.isEmpty()) return
        // A device folder has no trash to undo from (G29): it always asks.
        if (settings.confirmDelete || roots.any(::isTreePath)) dialog = WorkbenchDialog.ConfirmDelete(roots, isDirectory) else deleteEntries(roots)
    }

    fun beginSaveAs(document: DocumentSession? = activeDocument) {
        val parent = explorerParent()
        if (document == null || parent == null || !files.isConnected(parent)) {
            status = "Connect to a guest to save files"
            return
        }
        dialog = WorkbenchDialog.PathPrompt(
            PathAction.SaveAs(document.path),
            resolveEntryPath(parent, document.path.removePrefix("scratch:/").substringAfterLast('/')),
        )
    }

    fun submitPathPrompt(prompt: WorkbenchDialog.PathPrompt, value: String) {
        val action = prompt.action
        val name = if (action is PathAction.SaveAs) value.trim() else value
        val problem = if (action is PathAction.Move) {
            // Empty is the workspace itself.
            name.trim().trim('/').takeIf(String::isNotEmpty)?.let { entryNameProblem(it, allowSubpath = true) }
        } else {
            entryNameProblem(name, allowSubpath = action !is PathAction.Rename)
        }
        problem?.let { problem ->
            dialog = prompt.copy(error = problem)
            return
        }
        fun fail(error: Throwable) = post { dialog = prompt.copy(error = failureMessage(error)) }
        when (action) {
            is PathAction.NewFile, is PathAction.NewFolder -> {
                val parent = (action as? PathAction.NewFile)?.parent ?: (action as PathAction.NewFolder).parent
                val folder = action is PathAction.NewFolder
                val target = resolveEntryPath(parent, name)
                val targetParent = target.substringBeforeLast('/')
                val parentReady = if (folder || targetParent == parent.trimEnd('/')) {
                    CompletableFuture.completedFuture(Unit)
                } else {
                    files.create(targetParent, directory = true).thenApply { }
                }
                parentReady.thenCompose { files.create(target, folder) }.whenComplete { _, error ->
                    if (error != null) return@whenComplete fail(error)
                    post {
                        dialog = null
                        afterFileSystemChange()
                        if (folder) status = "Created ${target.substringAfterLast('/')}" else openPath(target)
                    }
                }
            }
            is PathAction.Rename -> renameEntry(action.path, resolveEntryPath(action.path.substringBeforeLast('/'), name), ::fail)
            is PathAction.Move -> {
                val root = workspaceRoot ?: action.paths.first().substringBeforeLast('/')
                val folder = name.trim().trim('/').let { if (it.isEmpty()) root else resolveEntryPath(root, it) }
                files.create(folder, directory = true).handle { _, _ -> }.whenComplete { _, _ ->
                    post {
                        dialog = null
                        moveEntries(action.paths, folder)
                    }
                }
            }
            is PathAction.SaveAs -> saveDocumentAs(action.documentPath, resolveEntryPath(explorerParent() ?: "/", name), ::fail)
        }
    }

    private fun renameEntry(from: String, to: String, fail: (Throwable) -> Unit) {
        val affected = documents.filter { renamedPath(it.path, from, to) != null }
        affected.firstOrNull { it.dirty }?.let { document ->
            fail(IllegalStateException("Save ${document.path.substringAfterLast('/')} before renaming"))
            return
        }
        files.rename(from, to).whenComplete { _, error ->
            if (error != null) return@whenComplete fail(error)
            post {
                dialog = null
                val wasActive = activePath
                affected.forEach { document ->
                    closeDocument(document.path)
                    repository.forget(document.path)
                }
                // Reopen what was open under the old name; the previously active file last, so it stays in front.
                affected.sortedBy { it.path == wasActive }.forEach { document ->
                    renamedPath(document.path, from, to)?.let(::openPath)
                }
                afterFileSystemChange()
                status = "Renamed to ${to.substringAfterLast('/')}"
            }
        }
    }

    /** The last delete or move in Explorer, while Undo can still take it back (the daemon keeps deletes 10 s). */
    data class ExplorerUndo(val message: String, val undo: () -> Unit)

    var explorerUndo by mutableStateOf<ExplorerUndo?>(null)
        private set
    private val clearExplorerUndo = Runnable { explorerUndo = null }

    private fun offerUndo(message: String, undo: () -> Unit) {
        mainHandler.removeCallbacks(clearExplorerUndo)
        explorerUndo = ExplorerUndo(message, undo)
        mainHandler.postDelayed(clearExplorerUndo, UNDO_WINDOW_MS)
    }

    fun undoExplorerChange() {
        val undo = explorerUndo ?: return
        mainHandler.removeCallbacks(clearExplorerUndo)
        explorerUndo = null
        undo.undo()
    }

    fun dismissExplorerUndo() {
        mainHandler.removeCallbacks(clearExplorerUndo)
        explorerUndo = null
    }

    fun deleteEntry(path: String) = deleteEntries(listOf(path))

    /** Moves [paths] to the daemon's trash one after another, then offers Undo for the daemon's 10 s window. */
    fun deleteEntries(paths: List<String>) {
        dialog = null
        val trashIds = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        fun next(index: Int) {
            if (index == paths.size) return finishDelete(deleted, trashIds, null)
            files.delete(paths[index]).whenComplete { ack, error ->
                if (error != null) return@whenComplete finishDelete(deleted, trashIds, error)
                deleted += paths[index]
                ack?.trashId?.let(trashIds::add)
                next(index + 1)
            }
        }
        next(0)
    }

    private fun finishDelete(deleted: List<String>, trashIds: List<String>, error: Throwable?) = post {
        val reopen = mutableListOf<String>()
        deleted.forEach { path ->
            documents.filter { renamedPath(it.path, path, path) != null }.toList().forEach { document ->
                if (!document.dirty) reopen += document.path
                closeDocument(document.path)
                repository.forget(document.path)
            }
        }
        explorerSelection.removeAll { selected -> deleted.any { renamedPath(selected, it, it) != null } }
        if (deleted.isNotEmpty()) afterFileSystemChange()
        val names = entryNames(deleted)
        status = when {
            error != null && deleted.isEmpty() -> "Delete failed: ${failureMessage(error)}"
            error != null -> "Deleted $names; then failed: ${failureMessage(error)}"
            trashIds.isEmpty() && deleted.any(::isTreePath) -> "Deleted $names"
            else -> "Moved $names to the trash"
        }
        if (trashIds.isEmpty()) return@post
        haptic(HAPTIC_CONFIRM)
        offerUndo("Deleted $names") {
            val results = trashIds.map { id -> vfs.restore(id).handle { _, failure -> failure } }
            CompletableFuture.allOf(*results.toTypedArray()).whenComplete { _, _ ->
                val failure = results.firstNotNullOfOrNull { it.getNow(null) }
                post {
                    afterFileSystemChange()
                    reopen.forEach(::openPath)
                    status = if (failure == null) "Restored $names" else "Couldn't restore everything: ${failureMessage(failure)}"
                }
            }
        }
    }

    private fun entryNames(paths: List<String>) =
        if (paths.size == 1) paths.single().substringAfterLast('/') else "${paths.size} items"

    // Explorer selection, moves and hidden files ------------------------------------------------

    /** Explorer's multi-selection (Ctrl+tap, Shift+tap, or Select in a row's menu); taps toggle while it isn't empty. */
    val explorerSelection = mutableStateListOf<String>()
    /** Explorer's Open Editors section is open. */
    var openEditorsExpanded by mutableStateOf(true)
    private var explorerAnchor: String? = null

    fun toggleExplorerSelection(path: String) {
        if (path in explorerSelection) explorerSelection.remove(path) else explorerSelection.add(path)
        explorerAnchor = path
        haptic()
    }

    /** Shift+tap: everything between the last tapped row and [path], in the order Explorer shows them. */
    fun selectExplorerRange(path: String, shown: List<String>) {
        val anchor = explorerAnchor?.let(shown::indexOf)?.takeIf { it >= 0 } ?: return toggleExplorerSelection(path)
        val target = shown.indexOf(path).takeIf { it >= 0 } ?: return
        val range = shown.subList(minOf(anchor, target), maxOf(anchor, target) + 1)
        range.filterNot(explorerSelection::contains).forEach(explorerSelection::add)
    }

    fun clearExplorerSelection() {
        explorerSelection.clear()
        explorerAnchor = null
    }

    /**
     * Moves [paths] into [folder] (a drag onto a folder, or Move to…), keeping open tabs on the
     * moved files. Undo moves them back.
     */
    fun moveEntries(paths: List<String>, folder: String, undoable: Boolean = true) {
        val target = folder.trimEnd('/')
        val moves = paths.distinct()
            .filter { path -> paths.none { other -> other != path && path.startsWith("$other/") } }
            .filter { path -> path.substringBeforeLast('/') != target && target != path && !target.startsWith("$path/") }
            .map { it to "$target/${it.substringAfterLast('/')}" }
        if (moves.isEmpty()) {
            status = if (paths.any { target == it || target.startsWith("$it/") }) "A folder can't go inside itself" else "Already in ${target.substringAfterLast('/')}"
            return
        }
        documents.firstOrNull { document -> document.dirty && moves.any { (from, _) -> renamedPath(document.path, from, from) != null } }?.let { document ->
            status = "Save ${document.path.substringAfterLast('/')} before moving it"
            return
        }
        val done = mutableListOf<Pair<String, String>>()
        fun finish(error: Throwable?) = post {
            val wasActive = activePath
            val affected = documents.filter { document -> done.any { (from, to) -> renamedPath(document.path, from, to) != null } }.toList()
            affected.forEach { document ->
                closeDocument(document.path)
                repository.forget(document.path)
            }
            affected.sortedBy { it.path == wasActive }.forEach { document ->
                done.firstNotNullOfOrNull { (from, to) -> renamedPath(document.path, from, to) }?.let(::openPath)
            }
            clearExplorerSelection()
            if (done.isNotEmpty()) afterFileSystemChange()
            val names = entryNames(done.map { it.first })
            status = when {
                error != null && done.isEmpty() -> "Move failed: ${failureMessage(error)}"
                error != null -> "Moved $names; then failed: ${failureMessage(error)}"
                else -> "Moved $names to ${target.substringAfterLast('/')}"
            }
            if (done.isNotEmpty() && undoable) {
                haptic(HAPTIC_CONFIRM)
                val back = done.toList()
                offerUndo("Moved $names") {
                    back.forEach { (from, to) -> moveEntries(listOf(to), from.substringBeforeLast('/'), undoable = false) }
                }
            }
        }
        fun next(index: Int) {
            if (index == moves.size) return finish(null)
            val (from, to) = moves[index]
            files.rename(from, to).whenComplete { _, error ->
                if (error != null) return@whenComplete finish(error)
                done += from to to
                next(index + 1)
            }
        }
        next(0)
    }

    /** Move to…: asks for the folder, relative to the workspace. */
    fun beginMoveEntries(paths: List<String>) {
        if (paths.isEmpty()) return
        val start = paths.first().substringBeforeLast('/')
        val root = workspaceRoot?.trimEnd('/')
        dialog = WorkbenchDialog.PathPrompt(PathAction.Move(paths), if (root != null && start.startsWith(root)) start.removePrefix(root).trimStart('/') else start)
    }

    private var excludeCache: Pair<List<String>, List<Regex>> = emptyList<String>() to emptyList()

    /** `files.exclude`: hidden in Explorer and Quick Open. Patterns are relative to the workspace. */
    fun isExcluded(path: String): Boolean {
        val patterns = settings.filesExclude
        if (patterns.isEmpty()) return false
        if (excludeCache.first != patterns) excludeCache = patterns to patterns.mapNotNull { runCatching { globRegex(it) }.getOrNull() }
        val root = (workspaceRoot ?: currentDirectory).trimEnd('/')
        val relative = if (root.isNotEmpty() && path.startsWith("$root/")) path.removePrefix("$root/") else path.substringAfterLast('/')
        return excludeCache.second.any { it.matches(relative) }
    }

    /** Writes [sourcePath]'s text to a new file [target] (never overwriting) and switches to it. */
    private fun saveDocumentAs(sourcePath: String, target: String, fail: (Throwable) -> Unit) {
        val source = documents.firstOrNull { it.path == sourcePath } ?: return
        val copy = DocumentSession(target, source.text, baseModifiedTs = null, dirty = true, encoding = source.encoding, eol = source.eol)
        files.create(target, directory = false)
            .thenCompose { repository.save(copy) }
            .whenComplete { result, error ->
                if (error != null) return@whenComplete fail(error)
                if (result !is SaveResult.Saved) return@whenComplete fail(IllegalStateException("The guest did not confirm the save"))
                post {
                    dialog = null
                    closeDocument(sourcePath)
                    if (sourcePath.startsWith("scratch:")) repository.forget(sourcePath)
                    afterFileSystemChange()
                    openPath(target)
                }
            }
    }

    /** Open guest files that no longer exist (deleted outside the app): their tabs say so, as VS Code's do. */
    val deletedFiles = mutableStateListOf<String>()

    private fun checkFileExists(path: String) {
        if (!(isGuestPath(path) || isTreePath(path)) || !files.isConnected(path)) return
        files.stat(path).whenComplete { _, error ->
            post {
                when {
                    error == null -> deletedFiles.remove(path)
                    error.isNotFound() && documents.any { it.path == path } && path !in deletedFiles -> deletedFiles.add(path)
                }
            }
        }
    }

    /** Saving a deleted file brings it back, with its folders; a null base time because there's nothing to conflict with. */
    private fun restoreDeletedFile(document: DocumentSession, then: () -> Unit) {
        deletedFiles.remove(document.path)
        document.baseModifiedTs = null
        val root = roots.firstOrNull { isPathWithinRoot(document.path, it) }?.trimEnd('/')
        var ready: CompletableFuture<*> = CompletableFuture.completedFuture(Unit)
        if (root != null) {
            var folder = root
            document.path.removePrefix(root).trim('/').split('/').dropLast(1).forEach { name ->
                folder += "/$name"
                val next = folder
                // Folders that exist answer AlreadyExists; a real problem shows when the file is written.
                ready = ready.thenCompose { files.create(next, directory = true).handle { _, _ -> Unit } }
            }
        }
        ready.whenComplete { _, _ -> post(then) }
    }

    /** Lists Explorer's folder and the folders open in it again, and checks the open files are still there. */
    fun refreshExplorer() {
        if (!workspaceAvailable && !offlineServed) return
        documents.forEach { checkFileExists(it.path) }
        currentDirectory.takeIf(String::isNotEmpty)?.let(::loadDirectory)
        // Reload open folders; ones that went away (deleted, renamed) close.
        folderChildren.keys.toList().forEach { path ->
            if (path in expandedFolders) loadFolderChildren(path) else folderChildren.remove(path)
        }
    }

    private fun afterFileSystemChange() {
        refreshExplorer()
        quickOpenIndex = emptyList()
        refreshQuickOpenIndex()
    }

    private fun failureMessage(error: Throwable): String {
        val cause = generateSequence(error) { it.cause }.last()
        return when ((cause as? GuestVfsException)?.code) {
            "AlreadyExists" -> "That name is already taken"
            "NotFound" -> "The file no longer exists"
            "PermissionDenied" -> "Permission denied"
            else -> cause.message ?: error.message ?: "Request failed"
        }
    }

    // Editor binding ----------------------------------------------------------------------------

    fun editorReady(surface: EditorSurface) {
        Perf.editorShown()
        val newlyBound = editorSurface !== surface
        editorSurface = surface
        val target = pendingNavigation
        // The view is made empty and gets its text right after; a jump waits for the text.
        if (target != null && target.path == activePath && surface.text == activeDocument?.text) {
            surface.moveCursor(LspPosition(target.line, target.character))
            pendingNavigation = null
        }
        if (newlyBound) {
            resetSemanticRefresh()
            scheduleSemanticRefresh()
            refreshEditorProblems()
        }
    }

    private var editorProblemLines: Map<Int, Int> = emptyMap()

    /** Redraws the active file's problems in the editor (underlines, tooltips, faded code, marks). */
    fun refreshEditorProblems() {
        val surface = editorSurface ?: return
        val uri = activePath?.let(::diagnosticUri)
        val lineLengths = (0 until surface.lineCount).map { surface.lineText(it).length }
        val problems = editorProblems(diagnostics.filter { it.uri == uri }, lineLengths)
        surface.setProblems(problems, editorConfig()) { position ->
            surface.moveCursor(position, reveal = false)
            showCodeActions()
        }
        editorProblemLines = problemLines(problems)
        refreshLineMarks()
        // A problem dot can widen the gutter, which moves the text: the overlays drawn at text
        // positions (inlay hints, ghost text) follow once the editor has laid it out again.
        mainHandler.postDelayed({ editorViewportTick++ }, 50)
    }

    /** The URI a language server reports a document's diagnostics under. */
    fun diagnosticUri(path: String): String = lspDocumentUri(path, guestWorkspace)

    /** Maps a path from a language server back to the open document, untitled ones included. */
    fun documentPathFor(lspPath: String): String = untitledPathFor(lspPath, guestWorkspace) ?: lspPath

    private fun onEditorEvent(event: EditorEvent) {
        when (event) {
            is EditorEvent.SelectionChanged -> post {
                // A click or a key moves the cursor; the card at the old place goes (not one just asked for there).
                hoverCard?.let { card -> if (card.position != event.selection.active || event.selection.anchor != event.selection.active) hideHoverCard() }
                if (event.uri == activePath) {
                    if (!restoringCursor && cursorPosition != null && cursorPosition != event.selection.active) {
                        cursorHistory.addLast(event.uri to cursorPosition)
                        if (cursorHistory.size > 64) cursorHistory.removeFirst()
                    }
                    restoringCursor = false
                    cursorPosition = event.selection.active
                }
                if (event.uri == activePath) {
                    scheduleSymbolHighlights(event.uri, event.selection)
                    // The cursor left the call, or moved to another argument.
                    if (signatureHint != null) requestSignature(event.uri, trigger = null, delayMs = 80)
                }
            }
            is EditorEvent.ContentChanged -> run {
                notifyDocumentChanged(event.uri, event.version, event.text)
                post {
                    hideHoverCard()
                    if (activePath == event.uri) {
                        scheduleOutlineRefresh(event.uri)
                        scheduleNextEdit()
                        scheduleFindRefresh()
                        afterEditForHints(event.uri)
                        scheduleFoldingRanges(event.uri)
                    }
                }
            }
            is EditorEvent.ViewportChanged -> post {
                editorViewportTick++
                hideHoverCard()
                if (activePath == event.uri && settings.semanticHighlighting &&
                    languageClientFor(event.uri)?.let { it.isReady && it.supportsSemanticTokensRange } == true
                ) {
                    val viewport = editorHost.viewport(event.uri)
                    if (viewport != semanticViewport) {
                        semanticViewport = viewport
                        scheduleSemanticRefresh()
                    }
                }
            }
            is EditorEvent.FocusChanged -> post {
                if (event.focused) focusArea = FocusArea.Editor else if (focusArea == FocusArea.Editor) focusArea = FocusArea.Other
            }
            is EditorEvent.PointerRested -> post { if (event.left) scheduleHoverHide() else onPointerRested(event.uri, event.position) }
            is EditorEvent.Zoomed -> post {
                editorViewportTick++
                // Saved once the fingers stop, rounded like the Settings slider.
                val size = event.fontSizeSp.roundToInt().coerceIn(8, 40)
                scheduledZoomSave?.cancel(false)
                scheduledZoomSave = timer.schedule({
                    post {
                        if (size.toFloat() != settings.editorFontSize) {
                            updateSetting(WorkbenchSettings.EDITOR_FONT_SIZE, size)
                            status = "Editor font size $size"
                        }
                    }
                }, 600, TimeUnit.MILLISECONDS)
            }
        }
    }

    private var scheduledZoomSave: ScheduledFuture<*>? = null

    // Language servers ------------------------------------------------------------------------

    /** A file only this device has (a picked file, or a device folder's, G29): the guest's servers can't see it. */
    private fun onDevice(path: String): Boolean = isDevicePath(path) || isTreePath(path)

    fun languageClientFor(path: String): LanguageClient? =
        if (onDevice(path)) null else when (path.substringAfterLast('.', "").lowercase()) {
            "py", "pyi" -> languageClients["python"]
            "ts", "tsx", "js", "jsx", "mts", "cts", "mjs", "cjs" -> languageClients["typescript"]
            else -> otherLanguageServer(path)?.let { languageClients[it.first.id] }
        }

    /** [path]'s server among the other languages', while `avf.languageServers.others` is on. */
    private fun otherLanguageServer(path: String): Pair<OtherLanguageServer, String>? =
        if (settings.otherLanguageServers) OtherLanguageServer.forPath(path) else null

    private fun languageClientsFor(path: String): List<LanguageClient> =
        if (onDevice(path)) emptyList() else listOfNotNull(
            languageClientFor(path),
            if (path.substringAfterLast('.', "").lowercase() in setOf("py", "pyi")) languageClients["python-format"] else null,
        ).distinct()

    private fun formattingClientFor(path: String): LanguageClient? =
        if (path.substringAfterLast('.', "").lowercase() in setOf("py", "pyi")) {
            languageClients["python-format"]
        } else {
            languageClientFor(path)
        }

    fun lspLanguageId(path: String): String? =
        when (path.substringAfterLast('.', "").lowercase()) {
            "py", "pyi" -> "python"
            "ts", "mts", "cts" -> "typescript"
            "tsx" -> "typescriptreact"
            "js", "mjs", "cjs" -> "javascript"
            "jsx" -> "javascriptreact"
            else -> otherLanguageServer(path)?.second
        }

    private fun languageServerTool(language: String): String =
        when (language) {
            "python" -> settings.pythonLanguageServer
            "python-format" -> "ruff"
            "typescript" -> settings.typescriptLanguageServer
            else -> language
        }

    private fun copilotLanguageId(path: String): String =
        lspLanguageId(path) ?: when (path.substringAfterLast('.', "").lowercase()) {
            "rs" -> "rust"
            "kt", "kts" -> "kotlin"
            "go" -> "go"
            "java" -> "java"
            "c", "h" -> "c"
            "cpp", "cc", "hpp" -> "cpp"
            "sh", "bash" -> "shellscript"
            "md" -> "markdown"
            "json" -> "json"
            "toml" -> "toml"
            "yaml", "yml" -> "yaml"
            "html" -> "html"
            "css" -> "css"
            else -> "plaintext"
        }

    private fun notifyDocumentOpened(document: DocumentSession) {
        // Device files have no guest path for the servers (or Copilot) to know them by.
        if (document.path in notebooks || onDevice(document.path) || document.binary) return
        lspLanguageId(document.path)?.let { languageId ->
            languageClientsFor(document.path).filter { it.isReady }.forEach { client ->
                lspLog { "didOpen ${document.path} v${document.version} (${document.text.length} chars) in ${languageClients.entries.firstOrNull { it.value === client }?.key}" }
                client.didOpen(document.path, languageId, document.version, document.text)
            }
        }
        if (copilot.language.isReady) {
            copilot.language.didOpen(document.path, copilotLanguageId(document.path), document.version, document.text)
        }
    }

    private fun notifyDocumentChanged(path: String, version: Long, text: String) {
        if (onDevice(path)) return
        languageClientsFor(path).filter { it.isReady }.forEach { client -> client.didChange(path, version, text) }
        if (copilot.language.isReady) copilot.language.didChange(path, version, text)
        post { if (activePath == path) scheduleSemanticRefresh(delayMs = 500) }
    }

    private fun notifyDocumentClosed(path: String) {
        untrackRustCrate(path)
        if (onDevice(path) || isImagePath(path)) return
        languageClientsFor(path).forEach { it.didClose(path) }
        copilot.language.didClose(path)
    }

    private fun reportLanguageServer(language: String, error: Throwable?) {
        val others = languageServerIssues.filterNot { it.server == language }
        languageServerIssues = if (error == null) {
            others
        } else {
            others + LanguageServerIssue(language, error.cause?.message ?: error.message ?: "server not ready")
        }
    }

    /** Language servers already offered for install this session (declining isn't asked again until a restart). */
    private val offeredServerInstalls = mutableSetOf<GuestDependency>()

    /** Starts the servers a document needs, so idle languages cost no guest memory. */
    private fun ensureLanguageServers(path: String) {
        val workspace = guestWorkspace ?: return
        if (!vfs.isConnected() || path in notebooks) return
        if (needsRustCrateResolution(path)) {
            trackRustCrate(path) {
                if (activePath == path || documents.any { it.path == path }) ensureLanguageServers(path)
            }
            return
        }
        val starting = languageClients.filterValues { it in languageClientsFor(path) && !it.isStarted }
        if (starting.isEmpty()) return
        scheduledServerStop?.cancel(false)
        starting.forEach { (language, client) ->
            val tool = languageServerTool(language)
            status = "Starting $tool"
            // ty finds the chosen interpreter's environment through CONDA_PREFIX / VIRTUAL_ENV.
            val env = if (language == "python" && tool == "ty") pythonEnvironmentVariables(settings.pythonInterpreter) else emptyList()
            client.updateSettings(SettingsResolver.sections(serverSettings(language)))
            client.start(workspace, tool, env, initializationOptions(language, tool)).whenComplete { _, error ->
                post {
                    reportLanguageServer(language, error)
                    if (error != null) {
                        val message = error.cause?.message ?: error.message.orEmpty()
                        status = "$tool: $message"
                        // Joined a server an earlier connection still holds (the app crashed and
                        // restarted): the daemon drops that connection within a minute of silence.
                        if (alreadyInitialized(message)) {
                            status = "$tool is still held by an earlier connection; starting it again in a minute"
                            timer.schedule({ post { activePath?.let(::ensureLanguageServers) } }, 65, TimeUnit.SECONDS)
                            return@post
                        }
                        // A server the guest doesn't have yet (TypeScript 7, gopls…): offer it once a session, then start it.
                        (missingDependencyIn(message) ?: OtherLanguageServer.missingIn(message)?.dependency)
                            ?.takeIf { dialog == null && offeredServerInstalls.add(it) }
                            ?.let { dependency ->
                                offerInstall(dependency, "${dependency.label} isn't installed in the guest.") { ensureLanguageServers(path) }
                            }
                        return@post
                    }
                    status = "$tool ready"
                    OtherLanguageServer.byId(language)?.let(::offerToolchain)
                    documents.filter { client in languageClientsFor(it.path) }.forEach { document ->
                        notifyDocumentOpened(document)
                        if (activePath == document.path) {
                            refreshOutline(document)
                            if (client === languageClientFor(document.path)) {
                                resetSemanticRefresh()
                                scheduleSemanticRefresh()
                            }
                            scheduleFoldingRanges(document.path, delayMs = 0)
                            languageFeaturesRevision++
                        }
                    }
                }
            }
        }
    }

    /** A server that runs without the toolchain it works through (gopls without go): offered once a session. */
    private fun offerToolchain(server: OtherLanguageServer) {
        val toolchain = server.toolchain ?: return
        checkGuestTools {
            if (guestTool(toolchain) != DependencyState.Missing || dialog != null || !offeredServerInstalls.add(toolchain)) return@checkGuestTools
            offerInstall(toolchain, "The ${server.label} is running, but it needs the ${toolchain.label} to understand your code.") {
                restartLanguageServer(server.id)
            }
        }
    }

    /** Shuts down language servers that no open document uses after the configured delay. */
    private fun scheduleIdleServerStop() {
        scheduledServerStop?.cancel(false)
        scheduledServerStop = timer.schedule(
            {
                post {
                    val needed = documents.filterNot { it.path in notebooks }
                        .flatMap { languageClientsFor(it.path) }.toSet() +
                        notebooks.values.filter { settings.notebookLanguageServer }.map(::cellServer)
                    languageClients.values.filter { it.isStarted && it !in needed }.forEach(LanguageClient::close)
                }
            },
            settings.languageServerIdleSeconds.toLong(),
            TimeUnit.SECONDS,
        )
    }

    private fun refreshOutline(document: DocumentSession) {
        val client = languageClientFor(document.path)
        if (client?.isReady != true) {
            if (activePath == document.path) outlineSymbols = emptyList()
            return
        }
        client.documentSymbols(document.path).whenComplete { response, error ->
            post {
                if (activePath != document.path) return@post
                outlineSymbols = if (error != null) emptyList() else response.toOutlineSymbols()
            }
        }
    }

    fun onActiveDocumentChanged() {
        outlineSymbols = emptyList()
        blameLines = emptyMap()
        closeFind()
        clearNextEdit()
        closeParameterHints()
        clearSymbolHighlights()
        refreshEditorProblems()
        activeDocument?.let { document ->
            ensureLanguageServers(document.path)
            refreshOutline(document)
            scheduleSemanticRefresh()
            scheduleFoldingRanges(document.path, delayMs = 0)
        }
        if (copilot.language.isReady) copilot.didFocus(activePath)
    }

    private fun resetSemanticRefresh() {
        mainHandler.removeCallbacks(semanticRefresh)
        semanticViewport = null
        semanticRequest = null
        semanticRefreshPending = false
    }

    private fun scheduleSemanticRefresh(delayMs: Long = 120) {
        if (!settings.semanticHighlighting) return
        semanticRefreshPending = false
        mainHandler.removeCallbacks(semanticRefresh)
        mainHandler.postDelayed(semanticRefresh, delayMs)
    }

    private fun visibleSemanticRange(viewport: VisibleLines, surface: EditorSurface): LspRange? {
        val lastDocumentLine = surface.lineCount - 1
        val last = minOf(viewport.last, lastDocumentLine)
        if (viewport.first !in 0..last) return null
        val end = if (last < lastDocumentLine) LspPosition(last + 1, 0) else LspPosition(last, surface.lineText(last).length)
        return LspRange(LspPosition(viewport.first, 0), end)
    }

    private fun requestSemanticTokens() {
        semanticRefreshPending = false
        if (!settings.semanticHighlighting) return
        val document = activeDocument ?: return
        val path = document.path
        val surface = editorSurface ?: return
        val client = languageClientFor(path)
        // A server that just started gets the file once its start completes, which refreshes again;
        // asking before that fails ("trying to get AST for non-added document", clangd).
        if (client?.isReady != true || !client.isOpen(path) || !editorHost.isOpen(path)) return
        val viewport = if (client.supportsSemanticTokensRange) {
            editorHost.viewport(path)?.also { semanticViewport = it } ?: return
        } else {
            if (!client.supportsSemanticTokensFull) return
            null
        }
        val range = viewport?.let { visibleSemanticRange(it, surface) ?: return }
        // While a request is running, keep at most one settled refresh for the newest viewport.
        if (semanticRequest != null) {
            semanticRefreshPending = true
            return
        }
        val request = Any()
        semanticRequest = request
        val version = document.version
        client.semanticTokens(path, range).whenComplete { decorations, error ->
            post {
                if (semanticRequest !== request) return@post
                semanticRequest = null
                if (settings.semanticHighlighting && activeDocument === document && document.version == version &&
                    editorSurface === surface && editorHost.isOpen(path) && languageClientFor(path) === client &&
                    client.isReady && client.isOpen(path) && (viewport == null || editorHost.viewport(path) == viewport)
                ) {
                    val failure = error?.cause ?: error
                    when {
                        // ContentModified: the server saw a newer edit; the next refresh repaints.
                        failure == null -> editorHost.setDecorations(path, decorations)
                        (failure as? JsonRpcException)?.code != -32801 ->
                            status = "Semantic highlighting failed: ${failure.message}"
                    }
                }
                if (semanticRefreshPending) requestSemanticTokens()
            }
        }
    }

    private fun scheduleOutlineRefresh(path: String) {
        synchronized(scheduledOutlineRefreshes) {
            scheduledOutlineRefreshes.remove(path)?.cancel(false)
            scheduledOutlineRefreshes[path] = timer.schedule(
                {
                    post {
                        synchronized(scheduledOutlineRefreshes) { scheduledOutlineRefreshes.remove(path) }
                        documents.firstOrNull { it.path == path }?.let(::refreshOutline)
                    }
                },
                500,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    private fun activeLspPosition(): Pair<DocumentSession, LspPosition>? {
        val document = activeDocument ?: return null
        val client = languageClientFor(document.path)
        if (client?.isReady != true) {
            status = if (OtherLanguageServer.forPath(document.path) != null && !settings.otherLanguageServers) {
                "Language servers for this file's language are off (Settings → Intelligence)"
            } else {
                "Language intelligence needs a running language server for this file"
            }
            return null
        }
        val start = editorSurface?.selectionStart() ?: return null
        return document to start
    }

    fun navigateToLocation(location: LanguageLocation, preview: Boolean = false) {
        val path = java.net.URI(location.uri).path?.let(::documentPathFor) ?: return
        val start = location.range.getAsJsonObject("start") ?: return
        navigateToPosition(path, start.get("line").asInt, start.get("character").asInt, preview)
    }

    /** Opens [path] (or shows its tab) with the cursor at 0-based [line] and [character]. */
    fun navigateToPosition(path: String, line: Int, character: Int, preview: Boolean = false) {
        val target = EditorNavigationTarget(path, line, character)
        compactDestination = CompactDestination.Editor
        if (activePath == path) {
            editorSurface?.moveCursor(LspPosition(target.line, target.character))
            pendingNavigation = null
        } else {
            pendingNavigation = target
            openPath(path, preview)
        }
    }

    /** The suggest popup's source for [document]: its language server, asked on the main thread after the edit's didChange. */
    internal fun completionProvider(document: DocumentSession): CompletionProvider = object : CompletionProvider {
        override val languageId: String = document.path.substringAfterLast('.', "").lowercase()
        override val triggerCharacters: Set<String>
            get() = languageClientFor(document.path)?.completionTriggerCharacters.orEmpty()
        override val quickSuggestions: Boolean
            get() = settings.quickSuggestions

        override fun completions(line: Int, column: Int, trigger: String?, incomplete: Boolean): CompletableFuture<LspCompletionList>? {
            val client = languageClientFor(document.path)?.takeIf { it.isReady } ?: return null
            val result = CompletableFuture<LspCompletionList>()
            // Posted, so the edit's didChange (sent as the edit's event finishes) goes first.
            post {
                client.completion(document.path, LspPosition(line, column), trigger, incomplete).whenComplete { response, error ->
                    if (error != null) result.completeExceptionally(error) else result.complete(parseCompletionList(response))
                }
            }
            return result
        }

        override fun accepted(item: LspCompletionItem) {
            post { resolveAcceptedCompletion(document, item) }
        }

        // May be read off the main thread: plain reads of lists the main thread replaces whole.
        override fun snippets(): List<Snippet> = snippetsFor(document.path)

        override val snippetSuggestions: SnippetSuggestions
            get() = settings.snippetSuggestions

        override fun prepareSnippet(body: String, line: Int, column: Int): ParsedSnippet = prepareSnippetFor(document.path, body, line, column)
    }

    // Snippets ------------------------------------------------------------------------------------

    /** The installed packs' snippets (reloaded when packs change), and the file extensions their languages declare. */
    @Volatile private var packSnippets: List<Snippet> = emptyList()
    @Volatile private var packLanguageExtensions: Map<String, String> = emptyMap()
    private var packSnippetsRevision = -1
    /** The workspace's snippet files (`.code-snippets` in `.vscode`). */
    @Volatile private var workspaceSnippets: List<Snippet> = emptyList()

    private fun reloadPackSnippets() {
        packSnippetsRevision = grammarRevision
        io.execute {
            val (snippets, extensions) = runCatching { loadPackSnippets(packsDirectory) }.getOrDefault(emptyList<Snippet>() to emptyMap())
            post {
                packSnippets = snippets
                packLanguageExtensions = extensions
            }
        }
    }

    /** Reads the `.code-snippets` files in the workspace's `.vscode` folder (at connect, offline, and when one is saved). */
    private fun reloadWorkspaceSnippets(root: String) {
        val folder = "${root.trimEnd('/')}/.vscode"
        files.listDir(folder).thenCompose { entries ->
            val files = entries.filter { !it.isDirectory && it.name.endsWith(".code-snippets") && it.size in 1..MAX_SNIPPET_FILE_BYTES.toLong() }
            val reads = files.map { entry -> entry to repository.readBytes(entry.path, MAX_SNIPPET_FILE_BYTES) }
            CompletableFuture.allOf(*reads.map { it.second }.toTypedArray()).thenApply {
                reads.flatMap { (entry, read) -> parseSnippetFile(String(read.join(), Charsets.UTF_8), null, ".vscode/${entry.name}") }
            }
        }.exceptionally {
            val prefix = "$folder/"
            (documents.map { it.path } + offlineFiles() + "$folder/workspace.code-snippets")
                .distinct()
                .filter { it.startsWith(prefix) && it.endsWith(".code-snippets") && '/' !in it.removePrefix(prefix) }
                .flatMap { path ->
                    val text = repository.copyText(path) ?: return@flatMap emptyList()
                    parseSnippetFile(text, null, ".vscode/${path.substringAfterLast('/')}")
                }
        }.whenComplete { snippets, _ -> post { workspaceSnippets = snippets.orEmpty() } }
    }

    /** VS Code's language id for [path], for snippet scopes: the app's own, else one an installed pack declares. */
    fun snippetLanguageId(path: String): String {
        val known = copilotLanguageId(path)
        if (known != "plaintext") return known
        return packLanguageExtensions[path.substringAfterLast('.', "").lowercase()] ?: known
    }

    /** The snippets [path]'s language gets: the workspace's first, then the packs'. */
    fun snippetsFor(path: String): List<Snippet> {
        if (packSnippetsRevision != grammarRevision) post { if (packSnippetsRevision != grammarRevision) reloadPackSnippets() }
        val language = snippetLanguageId(path)
        return workspaceSnippets.forLanguage(language) + packSnippets.forLanguage(language)
    }

    /** [body] indented for [line] (tabs as the file's indentation) with its variables read from the editor and file. */
    private fun prepareSnippetFor(path: String, body: String, line: Int, column: Int): ParsedSnippet {
        val surface = editorSurface
        val lineText = surface?.takeIf { line < it.lineCount }?.lineText(line).orEmpty()
        val indentation = lineText.takeWhile { it == ' ' || it == '\t' }
        val unit = surface?.indentUnit ?: " ".repeat(settings.tabSize)
        val selected = surface?.selectedText.orEmpty()
        var wordStart = column.coerceAtMost(lineText.length)
        while (wordStart > 0 && isIdentifierCharacter(lineText[wordStart - 1])) wordStart--
        var wordEnd = column.coerceAtMost(lineText.length)
        while (wordEnd < lineText.length && isIdentifierCharacter(lineText[wordEnd])) wordEnd++
        val comments = commentTokens(path.substringAfterLast('.', "").lowercase())
        val context = SnippetContext(
            filePath = path,
            workspace = workspaceRoot,
            selectedText = selected,
            currentLine = lineText,
            currentWord = lineText.substring(wordStart, wordEnd),
            lineIndex = line,
            clipboard = runCatching { this.context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(this.context)?.toString() }.getOrNull(),
            lineComment = comments.line,
            blockComment = comments.block,
        )
        return parseSnippet(indentSnippetBody(body, indentation, unit)) { name -> snippetVariable(name, context) }
    }

    private fun selectedNotebookCellForSnippet(): Triple<NotebookSession, NotebookCell, String>? {
        val session = activeNotebook ?: return null
        val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return null
        val ext = when (cell.type) {
            CellType.Code -> "py"
            CellType.Markdown -> "md"
            CellType.Raw -> return null
        }
        return Triple(session, cell, "${session.document.path}.$ext")
    }

    /** Snippets: Insert Snippet: the active file's (or notebook cell's) snippets in a palette; the pick goes at the cursor. */
    fun showInsertSnippet() {
        val notebookCell = selectedNotebookCellForSnippet()
        val path = notebookCell?.third ?: activePath?.takeIf { activeNotebook == null && editorSurface != null }
        if (path == null) {
            status = "Open a file to insert a snippet"
            return
        }
        val snippets = snippetsFor(path)
        if (snippets.isEmpty()) {
            status = "No snippets for ${snippetLanguageId(path)}: import a pack with snippets, or add .vscode/*.code-snippets"
            return
        }
        commandFilter = ""
        dialog = WorkbenchDialog.InsertSnippet(snippets)
    }

    fun insertSnippet(snippet: Snippet) {
        dialog = null
        val notebookCell = selectedNotebookCellForSnippet()
        if (notebookCell != null) {
            val (session, cell, snippetPath) = notebookCell
            val state = session.cellEditors[cell.id]?.takeIf { settings.cellEditor == "aardink" }
            val text = state?.text ?: cell.source
            val from = (state?.selection?.min ?: session.cellCaret).coerceIn(0, text.length)
            val to = (state?.selection?.max ?: from).coerceIn(from, text.length)
            val (line, column) = cellPosition(text, from)
            val lineText = text.lines().getOrElse(line) { "" }
            val indentation = lineText.takeWhile { it == ' ' || it == '\t' }
            val unit = if (settings.insertSpaces) " ".repeat(settings.tabSize) else "\t"
            val selected = text.substring(from, to)
            var wordStart = column.coerceAtMost(lineText.length)
            while (wordStart > 0 && isIdentifierCharacter(lineText[wordStart - 1])) wordStart--
            var wordEnd = column.coerceAtMost(lineText.length)
            while (wordEnd < lineText.length && isIdentifierCharacter(lineText[wordEnd])) wordEnd++
            val comments = commentTokens(snippetPath.substringAfterLast('.', "").lowercase())
            val context = SnippetContext(
                filePath = session.document.path,
                workspace = workspaceRoot,
                selectedText = selected,
                currentLine = lineText,
                currentWord = lineText.substring(wordStart, wordEnd),
                lineIndex = line,
                clipboard = runCatching { this.context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(this.context)?.toString() }.getOrNull(),
                lineComment = comments.line,
                blockComment = comments.block,
            )
            val parsed = parseSnippet(indentSnippetBody(snippet.body, indentation, unit)) { name -> snippetVariable(name, context) }
            if (state != null) {
                val syntax = snippetSyntax(parsed).let { if (indentation.isEmpty()) it else it.replace("\n$indentation", "\n") }
                state.selection = androidx.compose.ui.text.TextRange(from, to)
                state.execute(com.aardarch.aardink.core.EditorCommand.InsertSnippet(syntax))
            } else {
                val nextText = text.substring(0, from) + parsed.text + text.substring(to)
                val firstStop = parsed.stops.firstOrNull()?.spans?.firstOrNull()?.start ?: parsed.text.length
                cell.source = nextText
                onCellEdited(session)
                session.cellCaretRequest = cell.id to (from + firstStop)
            }
            session.focusRequest++
            return
        }
        val surface = editorSurface ?: return
        val path = activePath ?: return
        val start = surface.selectionStart()
        val range = surface.selectionOffsets
        surface.insertSnippet(prepareSnippetFor(path, snippet.body, start.line, start.character), range.first, range.last)
        surface.focus()
    }

    /** Snippets: Configure Workspace Snippets: `.vscode/workspace.code-snippets`, made from a template if missing. */
    fun configureWorkspaceSnippets() {
        val root = workspaceRoot ?: run {
            status = "Open a folder first"
            return
        }
        val path = "${root.trimEnd('/')}/.vscode/workspace.code-snippets"
        if (!files.isConnected(root)) {
            if (repository.hasCopy(path)) openPath(path) else status = "Connect to the guest to create workspace snippets"
            return
        }
        files.stat(path).whenComplete { _, missing ->
            post {
                if (missing == null) {
                    openPath(path)
                    return@post
                }
                // .vscode may exist already: its error is ignored, the file's isn't.
                files.create("${root.trimEnd('/')}/.vscode", directory = true).handle { _, _ -> null }
                    .thenCompose { files.create(path, directory = false) }
                    .thenCompose { repository.writeAll(path, WORKSPACE_SNIPPETS_TEMPLATE.toByteArray(), null) }.whenComplete { _, error ->
                    post {
                        if (error != null) status = "Couldn't create $path: ${error.cause?.message ?: error.message}" else openPath(path)
                    }
                }
            }
        }
    }

    /** Servers that add an item's auto-import only on `completionItem/resolve` (VS Code applies it after the insert too). */
    private fun resolveAcceptedCompletion(document: DocumentSession, item: LspCompletionItem) {
        if (item.additionalEdits.isNotEmpty()) return
        val client = languageClientFor(document.path)?.takeIf { it.isReady && it.supportsCompletionResolve } ?: return
        client.resolveCompletion(item.raw).whenComplete { response, error ->
            post {
                val edits = response?.takeIf { error == null && it.isJsonObject }?.asJsonObject
                    ?.let { parseCompletionItem(it) }?.additionalEdits.orEmpty()
                if (edits.isEmpty() || activePath != document.path) return@post
                editorHost.applyEdits(document.path, edits)
                onDocumentEdited(document)
            }
        }
    }

    /** The hover card in the editor: problems at [position] and the language server's hover there. */
    var hoverCard by mutableStateOf<HoverCard?>(null)
        private set
    private var hoverRequest = 0

    /** Ctrl+K Ctrl+I: the card at the cursor. */
    private fun showHover() {
        val document = activeDocument ?: return
        val position = editorSurface?.selectionStart() ?: return
        showHoverAt(document, position, fromPointer = false)
    }

    /** The card at [position] of [path], when it's the active file (Aardink's touch menu's Info). */
    fun showHoverAt(path: String, position: LspPosition) {
        val document = activeDocument?.takeIf { it.path == path } ?: return
        showHoverAt(document, position, fromPointer = false)
    }

    private fun onPointerRested(path: String, position: LspPosition?) {
        if (path != activePath) return
        // Off its word: the card stays a moment, so the pointer can go onto it (VS Code's hiding delay).
        if (position == null) {
            scheduleHoverHide()
            return
        }
        val document = activeDocument ?: return
        showHoverAt(document, position, fromPointer = true)
    }

    /** The pointer is on the hover card (it stays while it is). */
    var hoverCardHovered = false
    private var scheduledHoverHide: ScheduledFuture<*>? = null

    /** The pointer left the card's word or the editor: the card goes shortly after, unless it went onto the card. */
    private fun scheduleHoverHide() {
        if (hoverCard == null) return
        scheduledHoverHide?.cancel(false)
        val delay = settings.editorHoverHidingDelay.toLong()
        scheduledHoverHide = timer.schedule({ post { if (!hoverCardHovered) hideHoverCard() } }, delay, TimeUnit.MILLISECONDS)
    }

    /** Off the card: it goes after the hiding delay too, so the pointer can go back to its word. */
    fun leaveHoverCard() {
        hoverCardHovered = false
        scheduleHoverHide()
    }

    /** The hover card shown whole in the panel's Docs tab (G20); null when it's closed. */
    var expandedDocs by mutableStateOf<ExpandedDocs?>(null)
        private set

    /** The hover card's expand button: its content goes to the panel's Docs tab, where it scrolls in full, and the card closes. */
    fun expandHover(docs: ExpandedDocs) {
        expandedDocs = docs
        panelVisible = true
        panelTab = PanelTab.Docs
        hideHoverCard()
        activeNotebook?.let(::hideCellHover)
    }

    fun closeDocs() {
        expandedDocs = null
        if (panelTab == PanelTab.Docs) panelTab = PanelTab.Terminal
    }

    fun hideHoverCard() {
        scheduledHoverHide?.cancel(false)
        hoverCardHovered = false
        hoverRequest++
        if (hoverCard != null) {
            hoverCard = null
            editorSurface?.resetPointerRest()
        }
    }

    private fun showHoverAt(document: DocumentSession, position: LspPosition, fromPointer: Boolean) {
        scheduledHoverHide?.cancel(false)
        val request = ++hoverRequest
        val uri = diagnosticUri(document.path)
        val problems = diagnostics.filter { it.uri == uri && it.covers(position) }.sortedBy { it.severity ?: 4 }
        val client = languageClientFor(document.path)?.takeIf { it.isReady }
        val debugFuture = evaluateDebugHover(document.text, position)
        if (client == null && debugFuture == null) {
            if (problems.isNotEmpty()) hoverCard = HoverCard(document.path, position, problems, null)
            else if (!fromPointer) status = "Language intelligence needs a running language server for this file"
            return
        }
        val lspFuture: CompletableFuture<com.google.gson.JsonElement?> =
            client?.hover(document.path, position)?.thenApply { it }
                ?: CompletableFuture.completedFuture(null)
        val effectiveDebugFuture: CompletableFuture<String?> = debugFuture ?: CompletableFuture.completedFuture(null)
        CompletableFuture.allOf(lspFuture, effectiveDebugFuture).whenComplete { _, _ ->
            post {
                if (request != hoverRequest || activePath != document.path) return@post
                val debugText = runCatching { effectiveDebugFuture.getNow(null) }.getOrNull()?.takeIf { it.isNotBlank() }
                var lspError: Throwable? = null
                val lspElement = try {
                    lspFuture.getNow(null)
                } catch (error: Throwable) {
                    lspError = error
                    null
                }
                if (lspError != null && !fromPointer && debugText == null) {
                    status = "Hover failed: ${lspError.cause?.message ?: lspError.message}"
                }
                val lspText = lspElement?.takeIf { it.isJsonObject }?.asJsonObject?.get("contents")
                    ?.let(::hoverContents)?.takeIf { it.isNotBlank() }
                val combined = listOfNotNull(debugText, lspText).joinToString("\n\n---\n\n").takeIf { it.isNotBlank() }
                if (combined == null && problems.isEmpty()) {
                    hoverCard = null
                    if (!fromPointer && lspError == null) status = "No hover information"
                    return@post
                }
                hoverCard = HoverCard(document.path, position, problems, combined)
            }
        }
    }

    private fun findLoadedDebugVariable(variables: List<DebugVariable>, expression: String): DebugVariable? {
        val parts = expression.split(".", "->", "::").filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        var level = variables.flatMap { if (it.depth == 0) it.children else listOf(it) }
        var current: DebugVariable? = null
        for (part in parts) {
            current = level.firstOrNull { it.name == part } ?: return null
            level = current.children
        }
        return current
    }

    /** Evaluates the symbol under [position] via DAP (`context = "hover"`) while paused at a breakpoint (G19). */
    internal fun evaluateDebugHover(text: String, position: LspPosition): CompletableFuture<String?>? {
        if (debugState !is DebugState.Stopped) return null
        val (expression, _) = debugHoverExpression(text, position.line, position.character) ?: return null
        val cached = findLoadedDebugVariable(debugVariables, expression)
        if (!session.isStarted) {
            return cached?.let {
                CompletableFuture.completedFuture(formatDebugHoverMarkdown(expression, it.value, it.type))
            }
        }
        val args = JsonObject().apply {
            addProperty("expression", expression)
            selectedFrameId?.let { addProperty("frameId", it) }
            addProperty("context", "hover")
        }
        return session.request("evaluate", args).handle { body, error ->
            val result = body?.takeIf { error == null }?.get("result")?.takeIf { !it.isJsonNull }?.asString
            val type = body?.takeIf { error == null }?.get("type")?.takeIf { !it.isJsonNull }?.asString
            when {
                !result.isNullOrBlank() -> formatDebugHoverMarkdown(expression, result, type)
                cached != null -> formatDebugHoverMarkdown(expression, cached.value, cached.type)
                else -> null
            }
        }
    }

    private fun applyWorkspaceEdits(
        serverEdits: Map<String, List<LspTextEdit>>,
        successMessage: String,
        onApplied: (() -> Unit)? = null,
    ) {
        val edits = serverEdits.mapKeys { (path, _) -> documentPathFor(path) }
        if (edits.isEmpty()) {
            onApplied?.invoke()
            return
        }
        if (edits.keys.any { path -> !path.startsWith("scratch:") && roots.none { root -> isPathWithinRoot(path, root) } }) {
            status = "Workspace edit refused a change outside the connected workspace"
            return
        }
        val documentsToEdit = edits.mapValues { (path, _) ->
            documents.firstOrNull { it.path == path }?.let { CompletableFuture.completedFuture(it) }
                ?: repository.open(path).thenApply { opened ->
                    (opened as? OpenDocument.Editable)?.document ?: throw IllegalStateException("Cannot edit paged file $path")
                }
        }
        CompletableFuture.allOf(*documentsToEdit.values.toTypedArray()).whenComplete { _, openError ->
            post {
                if (openError != null) {
                    status = "Workspace edit could not load all affected files: ${openError.cause?.message ?: openError.message}"
                    return@post
                }
                try {
                    val updated = edits.mapValues { (path, textEdits) ->
                        val target = documentsToEdit.getValue(path).join()
                        target to applyLspTextEdits(target.text, textEdits)
                    }
                    updated.forEach { (path, update) ->
                        val (target, text) = update
                        if (documents.none { it.path == path }) documents.add(target)
                        notifyDocumentOpened(target)
                        if (activePath == path && editorHost.selection(path) != null) {
                            // In place: the cursor, colours and undo history stay; the host tells the servers.
                            editorHost.applyEdits(path, edits.getValue(path))
                        } else {
                            target.updateText(text)
                            notifyDocumentChanged(path, target.version, target.text)
                        }
                        onDocumentEdited(target)
                    }
                    status = "$successMessage in ${updated.size} file(s); save to persist changes"
                    onApplied?.invoke()
                } catch (applyError: RuntimeException) {
                    status = "Workspace edit could not be applied: ${applyError.message}"
                }
            }
        }
    }

    /** Whether the cursor is on this problem (its last character included), as VS Code asks for actions. */
    private fun LanguageDiagnostic.covers(position: LspPosition): Boolean {
        fun point(name: String) = range.getAsJsonObject(name)?.let { LspPosition(it.get("line").asInt, it.get("character").asInt) }
        val start = point("start") ?: return false
        val end = point("end") ?: return false
        val order = compareBy<LspPosition>({ it.line }, { it.character })
        return order.compare(start, position) <= 0 && order.compare(position, end) <= 0
    }

    /** Asks every server of the file (for Python, ty or basedpyright and Ruff) and lists their actions together. */
    fun showCodeActions() {
        val (document, position) = activeLspPosition() ?: return
        val uri = diagnosticUri(document.path)
        val clients = languageClientsFor(document.path).filter { it.isReady }
        val requests = clients.map { client ->
            // Each server gets back its own diagnostics, with their data.
            val fileDiagnostics = JsonArray().apply {
                diagnosticsByClient[client]?.get(uri).orEmpty().filter { it.covers(position) }.forEach { diagnostic ->
                    add(JsonObject().apply {
                        add("range", diagnostic.range)
                        diagnostic.severity?.let { addProperty("severity", it) }
                        addProperty("message", diagnostic.message)
                        diagnostic.source?.let { addProperty("source", it) }
                        diagnostic.code?.let { add("code", it) }
                        if (diagnostic.tags.isNotEmpty()) add("tags", JsonArray().apply { diagnostic.tags.forEach(::add) })
                        diagnostic.data?.let { add("data", it) }
                    })
                }
            }
            client.codeActions(document.path, LspRange(position, position), fileDiagnostics)
                .handle { response, error -> Triple(client, response, error) }
        }
        CompletableFuture.allOf(*requests.toTypedArray()).whenComplete { _, _ ->
            val answers = requests.map { it.join() }
            post {
                val choices = answers.flatMap { (client, response, _) ->
                    response?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { value ->
                        val action = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                        val title = action.get("title")?.takeUnless { it.isJsonNull }?.asString ?: return@mapNotNull null
                        CodeActionChoice(title, action, client)
                    }.orEmpty()
                }
                val failure = answers.firstNotNullOfOrNull { it.third }
                when {
                    choices.isNotEmpty() -> dialog = WorkbenchDialog.CodeActions(choices)
                    failure != null -> status = "Code actions failed: ${failure.cause?.message ?: failure.message}"
                    else -> status = "No code actions available"
                }
            }
        }
    }

    fun applyCodeAction(choice: CodeActionChoice) {
        val document = activeDocument ?: return
        val client = choice.client ?: languageClientFor(document.path) ?: return
        dialog = null
        val action = choice.action
        val commandValue = action.get("command")?.takeUnless { it.isJsonNull }
        val commandObject = commandValue?.takeIf { it.isJsonObject }?.asJsonObject
        val command = commandObject?.get("command")?.takeUnless { it.isJsonNull }?.asString
            ?: commandValue?.takeIf { it.isJsonPrimitive }?.asString
        val arguments = commandObject?.getAsJsonArray("arguments") ?: JsonArray()
        val edits = try {
            action.get("edit")?.takeUnless { it.isJsonNull }?.workspaceTextEdits().orEmpty()
        } catch (error: RuntimeException) {
            status = "Code action returned invalid workspace edits: ${error.message}"
            return
        }
        if (edits.isEmpty() && command == null) {
            status = "Code action has no applicable edit or command"
            return
        }
        applyWorkspaceEdits(edits, "Applied ${choice.title}") {
            if (command != null) {
                client.executeCommand(command, arguments).whenComplete { _, error ->
                    post {
                        status = if (error == null) "Applied ${choice.title}" else "Code action failed: ${error.cause?.message ?: error.message}"
                    }
                }
            }
        }
    }

    /**
     * Go to (or Peek) a symbol's definition, type definition, implementations or declaration, as
     * VS Code: one result opens it, several open the peek (VS Code's `multipleDefinitions: peek`).
     */
    private fun goToLocations(kind: LocationKind, peek: Boolean) {
        val (document, position) = activeLspPosition() ?: return
        val client = languageClientFor(document.path) ?: return
        val supported = when (kind) {
            LocationKind.Definition -> true
            LocationKind.TypeDefinition -> client.supportsTypeDefinition
            LocationKind.Implementation -> client.supportsImplementation
            LocationKind.Declaration -> client.supportsDeclaration
            LocationKind.References -> client.supportsReferences
        }
        if (!supported) {
            status = "${serverName(lspLanguageId(document.path) ?: "")} has no ${kind.title.lowercase()}"
            return
        }
        val request = if (kind == LocationKind.References) client.references(document.path, position) else client.locations(kind.method, document.path, position)
        request.whenComplete { response, error ->
            post {
                if (error != null) {
                    status = "${kind.title} failed: ${error.cause?.message ?: error.message}"
                    return@post
                }
                val locations = response.toLocations()
                when {
                    locations.isEmpty() -> status = "No ${kind.title.lowercase()} found"
                    peek || locations.size > 1 -> showPeek(kind, document.path, position, locations)
                    else -> navigateToLocation(locations.first())
                }
            }
        }
    }

    private fun goToDefinition() = goToLocations(LocationKind.Definition, peek = false)

    /** Find All References: the References view in the side bar. */
    private fun findReferences() {
        val (document, position) = activeLspPosition() ?: return
        val client = languageClientFor(document.path) ?: return
        client.references(document.path, position).whenComplete { response, error ->
            post {
                if (error != null) {
                    status = "Find References failed: ${error.cause?.message ?: error.message}"
                } else {
                    referenceLocations = response.toLocations()
                    referenceLocations.forEach { loadLocationText(it.uri) }
                    sidebar = SidebarView.References
                    status = "${referenceLocations.size} reference(s)"
                }
            }
        }
    }

    // Peek --------------------------------------------------------------------------------------

    /** The peek under the cursor's line: where the symbol is defined, referenced or implemented. */
    var peek by mutableStateOf<PeekView?>(null)
        private set

    private fun showPeek(kind: LocationKind, path: String, position: LspPosition, locations: List<LanguageLocation>) {
        hideHoverCard()
        locations.forEach { loadLocationText(it.uri) }
        peek = PeekView(kind, path, position, locations, 0)
    }

    fun selectPeekLocation(index: Int) {
        peek = peek?.copy(selected = index)
    }

    fun closePeek() {
        peek = null
        editorSurface?.focus()
    }

    /** Open the peeked location in its editor (VS Code's double click or Enter in the list). */
    fun openPeekLocation() {
        val shown = peek ?: return
        peek = null
        shown.locations.getOrNull(shown.selected)?.let(::navigateToLocation)
    }

    /** Files' text for the peek and the References view: open documents', else read once from the guest. */
    val locationTexts = mutableStateMapOf<String, List<String>>()
    private val locationTextLoads = mutableSetOf<String>()

    fun locationPath(uri: String): String = runCatching { java.net.URI(uri).path }.getOrNull()?.let(::documentPathFor) ?: uri

    private fun loadLocationText(uri: String) {
        val path = locationPath(uri)
        documents.firstOrNull { it.path == path }?.let { document ->
            locationTexts[uri] = document.text.split('\n')
            return
        }
        if (uri in locationTexts || !locationTextLoads.add(uri)) return
        repository.readBytes(path, MAX_LOCATION_TEXT_BYTES).whenComplete { bytes, error ->
            post {
                locationTextLoads.remove(uri)
                if (error == null && bytes != null) locationTexts[uri] = String(bytes, Charsets.UTF_8).split('\n')
            }
        }
    }

    // Call hierarchy ----------------------------------------------------------------------------

    /** The Call Hierarchy view: the symbol it started from, which way it looks, and the calls found so far. */
    var callHierarchy by mutableStateOf<CallHierarchyView?>(null)
        private set
    /** Each shown item's calls, by its key ("0", "0/2", …); absent until expanded, null while asked for. */
    val callChildren = mutableStateMapOf<String, List<CallHierarchyNode>?>()

    private fun showCallHierarchy(incoming: Boolean) {
        val (document, position) = activeLspPosition() ?: return
        val client = languageClientFor(document.path) ?: return
        if (!client.supportsCallHierarchy) {
            status = "${serverName(lspLanguageId(document.path) ?: "")} has no call hierarchy"
            return
        }
        client.prepareCallHierarchy(document.path, position).whenComplete { response, error ->
            post {
                val item = response?.takeIf { error == null && it.isJsonArray }?.asJsonArray?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
                if (item == null) {
                    status = if (error != null) "Call hierarchy failed: ${error.cause?.message ?: error.message}" else "No call hierarchy here"
                    return@post
                }
                callChildren.clear()
                callHierarchy = CallHierarchyView(document.path, CallHierarchyNode("0", item, emptyList()), incoming)
                sidebar = SidebarView.CallHierarchy
                expandCalls(callHierarchy!!.root)
            }
        }
    }

    /** Show incoming or outgoing calls of the same symbol. */
    fun setCallDirection(incoming: Boolean) {
        val view = callHierarchy ?: return
        if (view.incoming == incoming) return
        callChildren.clear()
        callHierarchy = view.copy(incoming = incoming)
        expandCalls(view.root)
    }

    fun toggleCalls(node: CallHierarchyNode) {
        if (callChildren.containsKey(node.key)) callChildren.remove(node.key) else expandCalls(node)
    }

    private fun expandCalls(node: CallHierarchyNode) {
        val view = callHierarchy ?: return
        val client = languageClientFor(view.path)?.takeIf { it.isReady } ?: return
        callChildren[node.key] = null
        client.calls(node.item, view.incoming).whenComplete { response, error ->
            post {
                if (callHierarchy?.incoming != view.incoming || !callChildren.containsKey(node.key)) return@post
                val calls: List<com.google.gson.JsonElement> = response?.takeIf { error == null && it.isJsonArray }?.asJsonArray?.toList().orEmpty()
                callChildren[node.key] = calls.mapIndexedNotNull { index, call ->
                    val value = call.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
                    val item = value.getAsJsonObject(if (view.incoming) "from" else "to") ?: return@mapIndexedNotNull null
                    val ranges = value.getAsJsonArray("fromRanges")?.mapNotNull { it.takeIf { r -> r.isJsonObject }?.asJsonObject }.orEmpty()
                    CallHierarchyNode("${node.key}/$index", item, ranges)
                }
                if (error != null) status = "Call hierarchy failed: ${error.cause?.message ?: error.message}"
            }
        }
    }

    /** A tap on a call: where the call happens (incoming: in the caller), else the callee itself. */
    fun openCall(node: CallHierarchyNode, parent: CallHierarchyNode?) {
        val view = callHierarchy ?: return
        val callSite = node.fromRanges.firstOrNull()
        val location = when {
            view.incoming && callSite != null -> LanguageLocation(node.uri, callSite)
            !view.incoming && callSite != null && parent != null -> LanguageLocation(parent.uri, callSite)
            else -> LanguageLocation(node.uri, node.item.getAsJsonObject("selectionRange") ?: node.item.getAsJsonObject("range") ?: return)
        }
        navigateToLocation(location)
    }

    private fun formatActiveDocument(onFormatted: (() -> Unit)? = null) {
        val document = activeDocument ?: return
        val client = formattingClientFor(document.path)
        if (client?.isReady != true) {
            status = if (document.path.substringAfterLast('.', "").lowercase() in setOf("py", "pyi")) {
                "Python formatting requires Ruff to be installed in the guest"
            } else {
                "Formatting requires a connected language server for this file"
            }
            onFormatted?.invoke()
            return
        }
        val indentation = indentation(document)
        client.formatting(document.path, indentation.tabSize, indentation.insertSpaces).whenComplete { edits, error ->
            post {
                when {
                    error != null -> status = "Format failed: ${error.cause?.message ?: error.message}"
                    edits.isEmpty() -> status = "Document is already formatted"
                    else -> {
                        editorHost.applyEdits(document.path, edits)
                        onDocumentEdited(document)
                        status = "Formatted document"
                    }
                }
                onFormatted?.invoke()
            }
        }
    }

    private fun beginRename() {
        val (document, position) = activeLspPosition() ?: return
        renameValue = wordAtPosition(document.text, position)
        if (renameValue.isBlank()) status = "Place the cursor on a symbol to rename" else dialog = WorkbenchDialog.Rename
    }

    fun applyRename() {
        val (document, position) = activeLspPosition() ?: return
        val client = languageClientFor(document.path) ?: return
        val newName = renameValue.trim()
        if (newName.isEmpty()) {
            status = "A new symbol name is required"
            return
        }
        client.rename(document.path, position, newName).whenComplete { response, error ->
            post {
                dialog = null
                if (error != null) {
                    status = "Rename failed: ${error.cause?.message ?: error.message}"
                    return@post
                }
                val edits = try {
                    response.workspaceTextEdits()
                } catch (parseError: RuntimeException) {
                    status = "Rename returned invalid workspace edits: ${parseError.message}"
                    return@post
                }
                if (edits.isEmpty()) status = "Rename produced no edits" else applyWorkspaceEdits(edits, "Renamed symbol")
            }
        }
    }

    // Editor text commands --------------------------------------------------------------------

    /** Ctrl+/ over every selected line (a selection ending at column 0 excludes that line, as in VS Code). */
    private fun toggleLineComment() {
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val token = commentTokens(document.languageId).line ?: run {
            toggleBlockComment()
            return
        }
        val offsets = surface.selectionOffsets
        val rangeStart = surface.positionAt(offsets.first)
        val rangeEnd = surface.positionAt(offsets.last)
        val first = rangeStart.line
        val last = if (rangeEnd.line > first && rangeEnd.character == 0) rangeEnd.line - 1 else rangeEnd.line
        val lines = surface.text.split('\n')
        val toggled = toggleLineComments(lines.subList(first, last + 1), token)
        val updated = (lines.subList(0, first) + toggled + lines.subList(last + 1, lines.size)).joinToString("\n")
        val offsetOf = { line: Int, column: Int -> (0 until line).sumOf { lines.getOrElse(it) { "" }.length + 1 } + column }
        val shift = { line: Int, column: Int ->
            val delta = toggled.getOrNull(line - first)?.let { it.length - lines[line].length } ?: 0
            offsetOf(line, maxOf(0, column + delta)) + (first until line).sumOf { toggled[it - first].length - lines[it].length }
        }
        replaceEditorText(surface, updated, shift(rangeStart.line, rangeStart.character), shift(rangeEnd.line, rangeEnd.character))
    }

    private fun toggleBlockComment() {
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val (open, close) = commentTokens(document.languageId).block ?: run {
            status = "No block comment syntax for this file type"
            return
        }
        val range = surface.selectionOffsets
        val edit = toggleBlockComment(surface.text, range.first, range.last, open, close)
        replaceEditorText(surface, edit.text, edit.selectionStart, edit.selectionEnd)
    }

    /** Applies [updated] as one minimal replacement so undo and incremental highlighting keep working. */
    private fun replaceEditorText(surface: EditorSurface, updated: String, selectionStart: Int, selectionEnd: Int) {
        val span = changedSpan(surface.text, updated)
        val from = surface.positionAt(span.start)
        val to = surface.positionAt(span.oldEnd)
        surface.applyEdits(listOf(LspTextEdit(LspRange(from, to), updated.substring(span.start, span.newEnd))))
        surface.setSelection(
            EditorSelection(
                surface.positionAt(selectionStart.coerceIn(0, updated.length)),
                surface.positionAt(selectionEnd.coerceIn(0, updated.length)),
            ),
        )
    }

    private fun applyTextEdit(edit: TextEdit?, unchanged: String) {
        val surface = editorSurface ?: return
        if (edit == null) {
            status = unchanged
            return
        }
        replaceEditorText(surface, edit.text, edit.selectionStart, edit.selectionEnd)
    }

    /** Join Lines, Transpose, Sort Lines, Delete Duplicate Lines, Trim Trailing Whitespace and the case transforms. */
    private fun runTextTransform(commandId: String) {
        val surface = editorSurface?.takeIf { activeDocument != null && activeNotebook == null } ?: return
        val text = surface.text
        val start = surface.selectionOffsets.first
        val end = surface.selectionOffsets.last
        when (commandId) {
            "editor.action.joinLines" -> applyTextEdit(joinLines(text, start, end), "Nothing to join")
            "editor.action.transposeLetters" -> applyTextEdit(transposeCharacters(text, end), "Nothing to transpose here")
            "editor.action.sortLinesAscending" -> applyTextEdit(sortLines(text, start, end, descending = false), "Lines are already sorted")
            "editor.action.sortLinesDescending" -> applyTextEdit(sortLines(text, start, end, descending = true), "Lines are already sorted")
            "editor.action.removeDuplicateLines" -> applyTextEdit(deleteDuplicateLines(text, start, end), "No duplicate lines")
            "editor.action.trimTrailingWhitespace" -> applyTextEdit(trimTrailingWhitespace(text, end), "No trailing whitespace")
            else -> {
                val transform = CASE_COMMANDS[commandId] ?: return
                applyTextEdit(transformCase(text, start, end, transform), "Already ${transform.title.lowercase()}")
            }
        }
    }

    /** Selections before each Expand Selection, for Shrink Selection to go back through. */
    private val expandHistory = mutableListOf<IntRange>()
    private var expandedTo: IntRange? = null

    /**
     * Shift+Alt+Right: the next larger syntactic range, from the language server's selection
     * ranges when it has them, together with words, strings, brackets, lines and indented blocks.
     */
    private fun expandSelection() {
        val document = activeDocument?.takeIf { activeNotebook == null } ?: return
        val surface = editorSurface ?: return
        val current = surface.selectionOffsets
        if (expandedTo != current) expandHistory.clear()
        val text = surface.text
        fun choose(server: List<IntRange>) {
            if (surface.selectionOffsets != current || surface.text != text) return
            val next = (server + smartSelectRanges(text, current.first, current.last))
                .filter { it.first <= current.first && it.last >= current.last && (it.first < current.first || it.last > current.last) }
                .minByOrNull { it.last - it.first }
                ?: return
            expandHistory += current
            expandedTo = next
            surface.setSelection(EditorSelection(surface.positionAt(next.first), surface.positionAt(next.last)))
        }
        val client = languageClientFor(document.path)?.takeIf { it.isReady && it.supportsSelectionRange }
        if (client == null) {
            choose(emptyList())
            return
        }
        client.selectionRanges(document.path, surface.positionAt(current.last)).whenComplete { result, _ ->
            val ranges = mutableListOf<IntRange>()
            var node = result?.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            while (node != null) {
                node.getAsJsonObject("range")?.toLspRange()?.let { range ->
                    runCatching { positionToOffset(text, range.start)..positionToOffset(text, range.end) }.getOrNull()?.let(ranges::add)
                }
                node = node.get("parent")?.takeIf { it.isJsonObject }?.asJsonObject
            }
            post { choose(ranges) }
        }
    }

    /** Shift+Alt+Left: back to the selection before the last Expand Selection. */
    private fun shrinkSelection() {
        val surface = editorSurface ?: return
        if (expandedTo != surface.selectionOffsets || expandHistory.isEmpty()) return
        val previous = expandHistory.removeAt(expandHistory.lastIndex)
        expandedTo = previous
        surface.setSelection(EditorSelection(surface.positionAt(previous.first), surface.positionAt(previous.last)))
    }

    /** Ctrl+K Ctrl+F: formats the selected lines (the cursor's line with nothing selected). */
    private fun formatSelection() {
        val document = activeDocument?.takeIf { activeNotebook == null } ?: return
        val surface = editorSurface ?: return
        val client = formattingClientFor(document.path)?.takeIf { it.isReady }
        if (client == null || !client.supportsRangeFormatting) {
            status = if (client == null) "Formatting requires a connected language server for this file" else "This file's formatter can't format a selection"
            return
        }
        val start = surface.selectionStart()
        val end = surface.selectionEnd()
        val lastLine = if (end.line > start.line && end.character == 0) end.line - 1 else end.line
        val range = LspRange(LspPosition(start.line, 0), LspPosition(lastLine, surface.lineText(lastLine).length))
        val version = document.version
        val indentation = indentation(document)
        client.rangeFormatting(document.path, range, indentation.tabSize, indentation.insertSpaces).whenComplete { edits, error ->
            post {
                when {
                    error != null -> status = "Format failed: ${error.cause?.message ?: error.message}"
                    document.version != version || !editorHost.isOpen(document.path) -> Unit
                    edits.isNullOrEmpty() -> status = "Selection is already formatted"
                    else -> {
                        editorHost.applyEdits(document.path, edits)
                        onDocumentEdited(document)
                        status = "Formatted selection"
                    }
                }
            }
        }
    }

    /** F8 / Shift+F8: the next or previous diagnostic in the active file, wrapping around. */
    private fun goToProblem(forward: Boolean) {
        val document = activeDocument ?: return
        val cursor = cursorPosition ?: LspPosition(0, 0)
        fun position(diagnostic: LanguageDiagnostic): LspPosition {
            val start = diagnostic.range.getAsJsonObject("start")
            return LspPosition(start?.get("line")?.asInt ?: 0, start?.get("character")?.asInt ?: 0)
        }
        val order = compareBy<LspPosition>({ it.line }, { it.character })
        val problems = diagnostics
            .filter { it.uri == diagnosticUri(document.path) }
            .sortedWith(compareBy(order) { position(it) })
        if (problems.isEmpty()) {
            status = "No problems in this file"
            return
        }
        val target = if (forward) {
            problems.firstOrNull { order.compare(position(it), cursor) > 0 } ?: problems.first()
        } else {
            problems.lastOrNull { order.compare(position(it), cursor) < 0 } ?: problems.last()
        }
        navigateToLocation(LanguageLocation(target.uri, target.range))
        status = target.message.lineSequence().first()
    }

    /** Ctrl+U: back to where the cursor was before its last move in this file. */
    private fun undoCursorMove() {
        val path = activePath ?: return
        val surface = editorSurface ?: return
        while (cursorHistory.isNotEmpty() && cursorHistory.last() == path to cursorPosition) cursorHistory.removeLast()
        val (historyPath, position) = cursorHistory.removeLastOrNull() ?: return
        if (historyPath != path || position == null) return
        restoringCursor = true
        surface.moveCursor(position)
    }

    private fun copySelection(cut: Boolean) {
        val surface = editorSurface ?: return
        val range = surface.selectionOffsets
        if (range.first == range.last) {
            status = if (cut) "Select text before cutting" else "Select text before copying"
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = surface.text.substring(range.first, range.last)
        clipboard.setPrimaryClip(ClipData.newPlainText("Nookra IDE", text))
        if (cut) surface.deleteSelection()
    }

    /** A chat code block's Copy button. */
    fun copyChatCode(code: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Code", code))
        status = "Copied the code"
    }

    private fun pasteClipboard() {
        val text = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: return
        val surface = editorSurface ?: return
        val start = surface.selectionOffsets.first
        surface.insertAtCursor(text)
        if (settings.formatOnPaste) formatPasted(start, start + text.length)
    }

    /** `editor.formatOnPaste`: range-formats what was just pasted, when the formatter can format a range. */
    private fun formatPasted(startOffset: Int, endOffset: Int) {
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val client = formattingClientFor(document.path)?.takeIf { it.isReady && it.supportsRangeFormatting } ?: return
        val range = LspRange(surface.positionAt(startOffset), surface.positionAt(endOffset))
        val version = document.version
        client.rangeFormatting(document.path, range, indentation(document).tabSize, indentation(document).insertSpaces).whenComplete { edits, error ->
            post {
                // Typing on since the paste: the edits no longer fit the text.
                if (error != null || edits.isNullOrEmpty() || document.version != version || !editorHost.isOpen(document.path)) return@post
                editorHost.applyEdits(document.path, edits)
                onDocumentEdited(document)
            }
        }
    }

    /**
     * VS Code's save participants: trailing whitespace, final newline, final newlines. The open
     * editor gets them as edits (so they undo); a file saved in the background gets them in its text.
     */
    private fun applySaveCleanups(document: DocumentSession, automatic: Boolean) {
        // Two trailing spaces are a line break in Markdown.
        val markdown = document.path.substringAfterLast('.', "").lowercase() in setOf("md", "markdown")
        val cleanups = SaveCleanups(
            trimTrailingWhitespace = settings.trimTrailingWhitespace && !markdown,
            insertFinalNewline = settings.insertFinalNewline,
            trimFinalNewlines = settings.trimFinalNewlines,
        )
        if (!cleanups.any || document.path in notebooks) return
        // An auto save on leaving the editor (Settings) runs after its pane has gone.
        val surface = editorSurface?.takeIf { activeNotebook == null && activePath == document.path && editorHost.isOpen(document.path) }
        val keepLine = if (automatic) surface?.selection?.active?.line else null
        val edits = saveCleanupEdits(document.text, cleanups, document.eol, keepLine)
        if (edits.isEmpty()) return
        if (surface != null) {
            editorHost.applyEdits(document.path, edits)
            onDocumentEdited(document)
        } else {
            document.updateText(applyLspTextEdits(document.text, edits))
        }
    }

    // Parameter hints and symbol highlights ---------------------------------------------------

    /** The signature shown above the cursor while typing a call (in [activePath]). */
    var signatureHint by mutableStateOf<SignatureHint?>(null)
        private set
    private var scheduledSignature: ScheduledFuture<*>? = null
    private var signatureRequest = 0L
    private var scheduledHighlights: ScheduledFuture<*>? = null
    private var highlightRequest = 0L

    /** After an edit: a trigger character (`(`, `,`) asks for hints; while they show, any edit updates them. */
    private fun afterEditForHints(path: String) {
        clearSymbolHighlights()
        if (!settings.parameterHints) return
        val surface = editorSurface ?: return
        val client = languageClientFor(path)?.takeIf { it.isReady && it.supportsSignatureHelp } ?: return
        val cursor = surface.selection.active
        val typed = surface.lineText(cursor.line).getOrNull(cursor.character - 1)?.toString()
        when {
            typed != null && typed in client.signatureTriggerCharacters -> requestSignature(path, typed)
            signatureHint != null -> requestSignature(path, typed?.takeIf { it in client.signatureRetriggerCharacters }, delayMs = 80)
        }
    }

    private fun requestSignature(path: String, trigger: String?, invoked: Boolean = false, delayMs: Long = 0) {
        scheduledSignature?.cancel(false)
        scheduledSignature = timer.schedule({
            post {
                if (activePath != path) return@post
                val client = languageClientFor(path)?.takeIf { it.isReady && it.supportsSignatureHelp } ?: run {
                    if (invoked) status = "Parameter hints need a language server for this file"
                    return@post
                }
                val position = editorSurface?.selection?.active ?: return@post
                val id = ++signatureRequest
                client.signatureHelp(path, position, signatureContext(trigger, signatureHint, invoked)).whenComplete { result, error ->
                    post {
                        if (id != signatureRequest || activePath != path) return@post
                        val hint = if (error == null) parseSignatureHelp(result) else null
                        signatureHint = hint
                        editorSurface?.parameterHintsShown = hint != null
                        if (invoked && hint == null) status = "No parameter hints here"
                    }
                }
            }
        }, delayMs, TimeUnit.MILLISECONDS)
    }

    fun closeParameterHints() {
        scheduledSignature?.cancel(false)
        signatureRequest++
        signatureHint = null
        editorSurface?.parameterHintsShown = false
    }

    /** Highlights the symbol's other uses once the cursor rests (VS Code waits about as long). */
    private fun scheduleSymbolHighlights(path: String, selection: EditorSelection) {
        scheduledHighlights?.cancel(false)
        if (!settings.occurrencesHighlight || selection.anchor != selection.active) {
            clearSymbolHighlights()
            return
        }
        scheduledHighlights = timer.schedule({ post { requestSymbolHighlights(path) } }, 250, TimeUnit.MILLISECONDS)
    }

    private fun requestSymbolHighlights(path: String) {
        val document = activeDocument?.takeIf { it.path == path && activeNotebook == null } ?: return
        val client = languageClientFor(path)?.takeIf { it.isReady && it.supportsDocumentHighlight } ?: return
        val position = editorSurface?.selection?.active ?: return
        val version = document.version
        val id = ++highlightRequest
        client.documentHighlights(path, position).whenComplete { result, error ->
            post {
                if (id != highlightRequest || activePath != path || document.version != version) return@post
                val highlights = if (error == null) parseDocumentHighlights(result) else emptyList()
                editorSurface?.setSymbolHighlights(highlights.map { it.range to it.write })
            }
        }
    }

    // Folding ranges --------------------------------------------------------------------------------

    private var scheduledFoldingRanges: ScheduledFuture<*>? = null
    private var foldingRequest = 0L

    private fun scheduleFoldingRanges(path: String, delayMs: Long = 600) {
        scheduledFoldingRanges?.cancel(false)
        scheduledFoldingRanges = timer.schedule({ post { requestFoldingRanges(path) } }, delayMs, TimeUnit.MILLISECONDS)
    }

    /** The language server's folding ranges when it has them, else indentation's (VS Code's fallback). */
    private fun requestFoldingRanges(path: String) {
        val document = activeDocument?.takeIf { it.path == path && activeNotebook == null && !it.binary } ?: return
        val surface = editorSurface ?: return
        if (!settings.folding) {
            surface.setFoldingRanges(emptyList())
            return
        }
        val version = document.version
        val id = ++foldingRequest
        val tabSize = indentation(document).tabSize
        fun publish(ranges: List<FoldRange>) = post {
            if (id != foldingRequest || activePath != path || document.version != version) return@post
            editorSurface?.setFoldingRanges(ranges)
        }
        fun byIndentation() = io.execute { publish(indentationFoldingRanges(document.text.split('\n'), tabSize)) }
        val client = languageClientFor(path)?.takeIf { it.isReady && it.supportsFoldingRange } ?: return byIndentation()
        client.foldingRanges(path).whenComplete { result, error ->
            val ranges = result?.takeIf { error == null && it.isJsonArray }?.asJsonArray?.mapNotNull { element ->
                val range = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val start = range.get("startLine")?.takeIf { it.isJsonPrimitive }?.asInt ?: return@mapNotNull null
                val end = range.get("endLine")?.takeIf { it.isJsonPrimitive }?.asInt ?: return@mapNotNull null
                FoldRange(start, end).takeIf { end > start }
            }
            // One region per first line, the outermost, as VS Code keeps them.
            if (ranges.isNullOrEmpty()) byIndentation() else publish(ranges.groupBy { it.startLine }.map { (_, same) -> same.maxBy { it.endLine } }.sortedBy { it.startLine })
        }
    }

    // Code lens and server progress ---------------------------------------------------------------

    /** A line's lens: "3 references" above a function in VS Code, here after its line. */
    data class CodeLensItem(val title: String, val position: LspPosition)

    /**
     * [document]'s code lenses, all of them, for the editor, which asks after a pause in typing; empty when the
     * setting is off or no server can say. Call on the main thread.
     */
    fun codeLensesFor(document: DocumentSession): CompletableFuture<List<CodeLensItem>> {
        val result = CompletableFuture<List<CodeLensItem>>()
        if (!settings.codeLens || activeNotebook != null) return result.apply { complete(emptyList()) }
        if (!collectCodeLenses(document, isCurrent = { !result.isDone }) { items, done -> if (done) result.complete(items) }) {
            result.complete(emptyList())
        }
        return result
    }

    /**
     * The server's own lenses (TypeScript's reference counts) when it has them; otherwise the
     * references of each class, function and method in the outline (ty and basedpyright have
     * no code lens), asked 16 at a time. [publish] hears what's counted so far, and at the end with
     * `done`; false when no server can say, and [publish] is never called.
     */
    private fun collectCodeLenses(
        document: DocumentSession,
        isCurrent: () -> Boolean,
        publish: (items: List<CodeLensItem>, done: Boolean) -> Unit,
    ): Boolean {
        val path = document.path
        val client = languageClientFor(path)?.takeIf { it.isReady } ?: return false
        if (client.supportsCodeLens) {
            client.codeLens(path).thenCompose { result ->
                val lenses = result.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.takeIf { l -> l.isJsonObject }?.asJsonObject }.orEmpty().take(MAX_CODE_LENSES)
                val resolved = lenses.map { lens ->
                    if (lens.has("command") || !client.supportsCodeLensResolve) {
                        CompletableFuture.completedFuture(lens)
                    } else {
                        client.resolveCodeLens(lens).handle { value, _ -> value?.takeIf { it.isJsonObject }?.asJsonObject ?: lens }
                    }
                }
                CompletableFuture.allOf(*resolved.toTypedArray()).thenApply { resolved.map { it.join() } }
            }.whenComplete { lenses, error ->
                if (error != null) return@whenComplete publish(emptyList(), true)
                publish(
                    lenses.mapNotNull { lens ->
                        val range = lens.getAsJsonObject("range")?.toLspRange() ?: return@mapNotNull null
                        val title = lens.getAsJsonObject("command")?.get("title")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf(String::isNotBlank)
                            ?: return@mapNotNull null
                        CodeLensItem(title, range.start)
                    },
                    true,
                )
            }
            return true
        }
        if (!client.supportsReferences) return false
        val text = document.text
        client.documentSymbols(path).whenComplete { response, error ->
            if (error != null || response == null) return@whenComplete publish(emptyList(), true)
            val symbols = flattenOutline(response.toOutlineSymbols()).map { it.first }
                .filter { it.kind in CODE_LENS_KINDS }
                .mapNotNull { symbol ->
                    val start = (symbol.selectionRange ?: symbol.range).toLspRange()?.start ?: return@mapNotNull null
                    // Flat symbols (SymbolInformation, ty's) start at `def`/`class`: references want the name.
                    val line = text.lineSequence().elementAtOrNull(start.line) ?: return@mapNotNull start
                    val column = Regex("\\b" + Regex.escape(symbol.name) + "\\b").find(line, start.character.coerceAtMost(line.length))?.range?.first
                    if (symbol.selectionRange == null && column != null) start.copy(character = column) else start
                }
                .take(MAX_CODE_LENSES)
            val counted = java.util.Collections.synchronizedList(mutableListOf<CodeLensItem>())
            fun chunk(from: Int) {
                if (from >= symbols.size || !isCurrent()) return publish(counted.toList(), true)
                val batch = symbols.subList(from, minOf(from + 16, symbols.size)).map { position ->
                    client.references(path, position, includeDeclaration = false).handle { value, _ -> position to value }
                }
                CompletableFuture.allOf(*batch.toTypedArray()).whenComplete { _, _ ->
                    batch.forEach { future ->
                        val (position, value) = future.join()
                        val count = value?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: return@forEach
                        counted += CodeLensItem(if (count == 1) "1 reference" else "$count references", position)
                    }
                    // Show what is counted so far, then go on.
                    publish(counted.toList(), false)
                    chunk(from + 16)
                }
            }
            chunk(0)
        }
        return true
    }

    /** A tap on a lens: its references in the peek, as VS Code shows them. */
    fun openCodeLens(item: CodeLensItem) {
        val surface = editorSurface ?: return
        surface.moveCursor(item.position, reveal = false)
        goToLocations(LocationKind.References, peek = true)
    }

    /** Language servers' running work (`$/progress`): token → "ty: Indexing 40%". */
    val serverProgress = mutableStateMapOf<String, String>()
    private val progressTitles = mutableMapOf<String, String>()

    private fun onServerProgress(client: LanguageClient, token: String, value: JsonObject) {
        val name = languageClients.entries.firstOrNull { it.value === client }?.key?.let(::serverName) ?: "Language server"
        val key = "$name:$token"
        when (value.get("kind")?.takeIf { it.isJsonPrimitive }?.asString) {
            "begin" -> progressTitles[key] = value.get("title")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            "end" -> {
                progressTitles.remove(key)
                serverProgress.remove(key)
                return
            }
        }
        val title = progressTitles[key].orEmpty()
        val message = value.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val percentage = value.get("percentage")?.takeIf { it.isJsonPrimitive }?.asInt
        val text = listOf(title, message).filter(String::isNotBlank).joinToString(" · ").ifBlank { "Working" }
        serverProgress[key] = "$name: $text" + (percentage?.let { " $it%" } ?: "")
    }

    private fun serverName(language: String): String = when (language) {
        "python" -> settings.pythonLanguageServer
        "python-format" -> "Ruff"
        "typescript" -> if (settings.typescriptLanguageServer == "vtsls") "vtsls" else "TypeScript"
        else -> OtherLanguageServer.byId(language)?.label ?: language
    }

    // Language features -----------------------------------------------------------------------------

    /**
     * Bumped when Aardink should ask for hints and lenses again although the text is the same: a server started, said
     * its hints changed, or a setting for them changed. The Aardink pane makes its language service again.
     */
    var languageFeaturesRevision by mutableIntStateOf(0)
        private set

    private fun clearSymbolHighlights() {
        scheduledHighlights?.cancel(false)
        highlightRequest++
        editorSurface?.setSymbolHighlights(emptyList())
    }

    // Find widget ------------------------------------------------------------------------------

    /** VS Code's find widget over the editor (Ctrl+F, Ctrl+H). */
    var findVisible by mutableStateOf(false)
        private set
    var findReplaceVisible by mutableStateOf(false)
    var findRegex by mutableStateOf(false)
    var findCaseSensitive by mutableStateOf(false)
    var findWholeWord by mutableStateOf(false)
    var findPreserveCase by mutableStateOf(false)
    /** "Find in Selection": the offsets searched, or null for the whole file. */
    var findScope by mutableStateOf<IntRange?>(null)
        private set
    var findResult by mutableStateOf(FindResult(emptyList()))
        private set
    /** The match the selection is on (an index in [findResult]), or -1. */
    var findCurrent by mutableIntStateOf(-1)
        private set
    /** Bumped to put the keyboard in the find (or, with [findFocusReplace], the replace) field. */
    var findFocus by mutableIntStateOf(0)
        private set
    var findFocusReplace by mutableStateOf(false)
        private set
    /** Where the cursor was when the query last changed: typing searches from there. */
    private var findOrigin = 0
    private var scheduledFindRefresh: ScheduledFuture<*>? = null
    private var findTextLength = 0

    private val findPattern: SearchPattern
        get() = SearchPattern(findQuery, findRegex, findCaseSensitive, findWholeWord)

    fun showFind(replace: Boolean) {
        activeNotebook?.let { return showNotebookFind(it, replace) }
        val surface = editorSurface ?: return
        if (activeDocument == null) return
        val selection = surface.selectionOffsets
        val selected = surface.text.substring(selection.first, selection.last.coerceAtMost(surface.text.length))
        val seed = when {
            settings.findSeed == "never" -> null
            selected.isNotEmpty() -> selected.takeUnless { '\n' in it }
            settings.findSeed == "always" -> wordAtPosition(surface.text, surface.selectionStart()).ifEmpty { null }
            else -> null
        }
        if (seed != null) findQuery = if (findRegex) escapeRegexLiteral(seed) else seed
        findVisible = true
        if (replace) findReplaceVisible = true
        findFocusReplace = replace && seed != null
        findFocus++
        findOrigin = selection.first
        findTextLength = surface.text.length
        refreshFind(reveal = false)
        findCurrent = findResult.matches.indexOfFirst { it.start == selection.first && it.end == selection.last }
        drawFindHighlights()
    }

    fun closeFind() {
        if (!findVisible) return
        findVisible = false
        findScope = null
        findResult = FindResult(emptyList())
        findCurrent = -1
        scheduledFindRefresh?.cancel(false)
        activeNotebook?.let { session ->
            session.findMatches = emptyMap()
            session.findCurrentMatch = null
            // Back to the cell with the match selected, as the editor keeps it.
            session.focusRequest++
            return
        }
        editorSurface?.setFindHighlights(emptyList(), -1)
        editorSurface?.focus()
    }

    /** The query or an option changed: search again from where the cursor was, and go to the first match. */
    fun onFindQueryChanged(query: String = findQuery) {
        findQuery = query
        refreshFind(reveal = true)
    }

    fun toggleFindInSelection() {
        activeNotebook?.let { session ->
            // In a notebook, the selection is the selected cell.
            findScope = if (findScope != null) null else notebookFindText(session).let { (_, cells) ->
                cells.firstOrNull { it.first.id == session.selectedCell }?.let { (cell, start) -> start until start + cell.source.length }
            }
            refreshFind(reveal = true)
            return
        }
        val surface = editorSurface ?: return
        findScope = if (findScope != null) null else {
            val selection = surface.selectionOffsets
            // An empty selection searches its line, as VS Code does.
            if (selection.first == selection.last) {
                val line = surface.selectionStart().line
                val start = positionToOffset(surface.text, LspPosition(line, 0))
                start until start + surface.lineText(line).length
            } else {
                selection.first until selection.last
            }
        }
        refreshFind(reveal = true)
    }

    private fun refreshFind(reveal: Boolean) {
        activeNotebook?.let { return refreshNotebookFind(it, reveal) }
        val surface = editorSurface ?: return
        val text = surface.text
        // Edits inside the scope move its end (the edit is almost always a replace in it).
        findScope = findScope?.let { scope ->
            val end = (scope.last + 1 + text.length - findTextLength).coerceIn(scope.first, text.length)
            scope.first until end
        }
        findTextLength = text.length
        findResult = findMatches(text, findPattern, findScope)
        val matches = findResult.matches
        val selection = surface.selectionOffsets
        findCurrent = matches.indexOfFirst { it.start == selection.first && it.end == selection.last }
        if (reveal && matches.isNotEmpty()) {
            selectMatch(matchAtOrAfter(matches, maxOf(findOrigin, findScope?.first ?: 0)))
        } else {
            drawFindHighlights()
        }
    }

    /** An edit while the widget is open: count and highlight again once typing pauses. */
    private fun scheduleFindRefresh() {
        if (!findVisible) return
        scheduledFindRefresh?.cancel(false)
        scheduledFindRefresh = timer.schedule({ post { if (findVisible) refreshFind(reveal = false) } }, 200, TimeUnit.MILLISECONDS)
    }

    private fun drawFindHighlights() {
        activeNotebook?.let { return drawNotebookFindHighlights(it) }
        val surface = editorSurface ?: return
        val matches = findResult.matches
        surface.setFindHighlights(matches.map { LspRange(surface.positionAt(it.start), surface.positionAt(it.end)) }, findCurrent)
    }

    private fun selectMatch(index: Int) {
        val surface = editorSurface ?: return
        val match = findResult.matches.getOrNull(index) ?: return
        findCurrent = index
        val start = surface.positionAt(match.start)
        val end = surface.positionAt(match.end)
        // Reveal the match first, then select it (moving the cursor would drop the selection).
        surface.moveCursor(end)
        surface.selectFound(EditorSelection(start, end))
        drawFindHighlights()
    }

    /** Enter / F3 (next) and Shift+Enter / Shift+F3 (previous); opens the widget when it is closed. */
    fun findNext(forward: Boolean) {
        activeNotebook?.let { return notebookFindNext(it, forward) }
        val surface = editorSurface ?: return
        if (!findVisible || findQuery.isEmpty()) {
            showFind(replace = false)
            if (findQuery.isEmpty()) return
        }
        val matches = findResult.matches
        if (matches.isEmpty()) {
            status = findResult.error ?: "No results for \"$findQuery\""
            return
        }
        val selection = surface.selectionOffsets
        val index = if (forward) {
            matchAtOrAfter(matches, if (findCurrent >= 0) selection.first + 1 else selection.first)
        } else {
            matchBefore(matches, selection.first)
        }
        findOrigin = matches[index].start
        selectMatch(index)
    }

    /** Replaces the current match and goes to the next (VS Code's Replace, Ctrl+Shift+1). */
    fun replaceOne() {
        activeNotebook?.let { return notebookReplace(it, all = false) }
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val match = findResult.matches.getOrNull(findCurrent)
        val selection = surface.selectionOffsets
        if (match == null || match.start != selection.first || match.end != selection.last) {
            findNext(forward = true)
            return
        }
        val text = surface.text
        val value = findReplacement(text, match, findPattern, replaceQuery, findPreserveCase)
        surface.applyEdits(listOf(LspTextEdit(LspRange(surface.positionAt(match.start), surface.positionAt(match.end)), value)))
        onDocumentEdited(document)
        findOrigin = match.start + value.length
        surface.moveCursor(surface.positionAt(findOrigin))
        refreshFind(reveal = true)
    }

    /** Replaces every match (in the scope) in one edit, so one Undo brings them back (Ctrl+Alt+Enter). */
    fun replaceAll() {
        activeNotebook?.let { return notebookReplace(it, all = true) }
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val text = surface.text
        val matches = findMatches(text, findPattern, findScope, limit = Int.MAX_VALUE).matches
        if (matches.isEmpty()) return
        val edits = matches.map { match ->
            LspTextEdit(
                LspRange(surface.positionAt(match.start), surface.positionAt(match.end)),
                findReplacement(text, match, findPattern, replaceQuery, findPreserveCase),
            )
        }
        surface.applyEdits(edits)
        onDocumentEdited(document)
        refreshFind(reveal = false)
        status = "Replaced ${matches.size} occurrence${if (matches.size == 1) "" else "s"}"
    }

    /** The notebook outline's tap: scroll to the cell and select it, leaving the keys where they are. */
    fun revealCell(session: NotebookSession, cellId: String) {
        if (session.selectedCell == cellId) return
        session.keepFocusOnSelect = true
        session.selectedCell = cellId
    }

    // Find in a notebook: the same widget over all cells' sources ---------------------------------

    /** The cells' sources joined by line breaks (where each starts), so the editor's search runs over them. */
    private fun notebookFindText(session: NotebookSession): Pair<String, List<Pair<NotebookCell, Int>>> {
        val text = StringBuilder()
        val starts = session.notebook.cells.map { cell ->
            val start = text.length
            text.append(cell.source).append('\n')
            cell to start
        }
        return text.toString() to starts
    }

    private fun showNotebookFind(session: NotebookSession, replace: Boolean) {
        findVisible = true
        if (replace) findReplaceVisible = true
        findFocusReplace = false
        findFocus++
        val (_, cells) = notebookFindText(session)
        findOrigin = cells.firstOrNull { it.first.id == session.selectedCell }?.second ?: 0
        findScope = null
        refreshFind(reveal = false)
    }

    private fun refreshNotebookFind(session: NotebookSession, reveal: Boolean) {
        val (text, cells) = notebookFindText(session)
        findScope = findScope?.let { scope -> scope.first until minOf(scope.last + 1, text.length) }
        val found = findMatches(text, findPattern, findScope)
        // A match across two cells (a regex with \n) is no match.
        val starts = cells.map { it.second }
        fun cellAt(offset: Int) = (starts.binarySearch(offset).let { if (it >= 0) it else -it - 2 }).coerceAtLeast(0)
        findResult = found.copy(matches = found.matches.filter { match ->
            val index = cellAt(match.start)
            match.end <= starts[index] + cells[index].first.source.length
        })
        val current = session.findCurrentMatch
        findCurrent = findResult.matches.indexOfFirst { match ->
            val index = cellAt(match.start)
            current != null && cells[index].first.id == current.first && match.start - starts[index] == current.second.first
        }
        if (reveal && findResult.matches.isNotEmpty()) {
            selectNotebookMatch(session, matchAtOrAfter(findResult.matches, maxOf(findOrigin, findScope?.first ?: 0)))
        } else {
            drawNotebookFindHighlights(session)
        }
    }

    /** Each cell's matches (offsets in its source) and the current one, for the cells to draw. */
    private fun drawNotebookFindHighlights(session: NotebookSession) {
        val (_, cells) = notebookFindText(session)
        val starts = cells.map { it.second }
        val byCell = mutableMapOf<String, MutableList<IntRange>>()
        findResult.matches.forEach { match ->
            val index = (starts.binarySearch(match.start).let { if (it >= 0) it else -it - 2 }).coerceAtLeast(0)
            byCell.getOrPut(cells[index].first.id) { mutableListOf() } += (match.start - starts[index]) until (match.end - starts[index])
        }
        session.findMatches = byCell
        if (findCurrent < 0) session.findCurrentMatch = null
    }

    /** Shows the match: its cell selected (a Markdown cell opens its source) without taking the keys from the find box. */
    private fun selectNotebookMatch(session: NotebookSession, index: Int) {
        val match = findResult.matches.getOrNull(index) ?: return
        val (_, cells) = notebookFindText(session)
        val starts = cells.map { it.second }
        val cellIndex = (starts.binarySearch(match.start).let { if (it >= 0) it else -it - 2 }).coerceAtLeast(0)
        val (cell, start) = cells[cellIndex]
        findCurrent = index
        val range = (match.start - start) until (match.end - start)
        session.findCurrentMatch = cell.id to range
        if (session.selectedCell != cell.id) {
            session.keepFocusOnSelect = true
            session.selectedCell = cell.id
        }
        session.findReveal++
        drawNotebookFindHighlights(session)
    }

    private fun notebookFindNext(session: NotebookSession, forward: Boolean) {
        if (!findVisible || findQuery.isEmpty()) {
            showFind(replace = false)
            if (findQuery.isEmpty()) return
        }
        val matches = findResult.matches
        if (matches.isEmpty()) {
            status = findResult.error ?: "No results for \"$findQuery\""
            return
        }
        val index = when {
            findCurrent >= 0 -> (findCurrent + if (forward) 1 else -1).mod(matches.size)
            forward -> matchAtOrAfter(matches, findOrigin)
            else -> matchBefore(matches, findOrigin)
        }
        findOrigin = matches[index].start
        selectNotebookMatch(session, index)
    }

    /** Replace (the current match, then the next) and Replace All, cell by cell. */
    private fun notebookReplace(session: NotebookSession, all: Boolean) {
        val (text, cells) = notebookFindText(session)
        val starts = cells.map { it.second }
        val targets = if (all) findMatches(text, findPattern, findScope, limit = Int.MAX_VALUE).matches else listOfNotNull(findResult.matches.getOrNull(findCurrent))
        if (targets.isEmpty()) {
            if (!all) notebookFindNext(session, forward = true)
            return
        }
        var replaced = 0
        targets.groupBy { match -> (starts.binarySearch(match.start).let { if (it >= 0) it else -it - 2 }).coerceAtLeast(0) }
            .forEach { (cellIndex, matches) ->
                val (cell, start) = cells[cellIndex]
                val source = StringBuilder(cell.source)
                matches.filter { it.end <= start + cell.source.length }.sortedByDescending { it.start }.forEach { match ->
                    source.replace(match.start - start, match.end - start, findReplacement(text, match, findPattern, replaceQuery, findPreserveCase))
                    replaced++
                }
                cell.source = source.toString()
            }
        if (replaced == 0) return
        onCellEdited(session)
        if (all) {
            session.findCurrentMatch = null
            refreshFind(reveal = false)
            status = "Replaced $replaced occurrence${if (replaced == 1) "" else "s"}"
        } else {
            val match = targets.single()
            findOrigin = match.start + findReplacement(text, match, findPattern, replaceQuery, findPreserveCase).length
            session.findCurrentMatch = null
            refreshFind(reveal = true)
        }
    }

    /** The status bar's line number: a small dialog with a number pad, kinder to touch than Quick Open. */
    fun showGoToLine() {
        gotoLine = ""
        dialog = WorkbenchDialog.GotoLine
    }

    fun goToLine() {
        val target = gotoLine.toIntOrNull()
        val surface = editorSurface
        if (target != null && surface != null) {
            surface.moveCursor(LspPosition((target - 1).coerceIn(0, surface.lineCount - 1), 0))
        }
        dialog = null
    }

    fun setEncoding(encoding: String) {
        val document = activeDocument ?: return
        document.encoding = encoding
        repository.persistDraft(document)
        dialog = null
        documentRevision++
        documentMetaRevision++
        status = "Encoding set to $encoding"
    }

    fun setLineEnding(selected: String) {
        val document = activeDocument ?: return
        val replacement = if (selected == "CRLF") "\r\n" else "\n"
        val normalized = document.text.replace("\r\n", "\n").replace("\r", "\n").replace("\n", replacement)
        document.updateText(normalized)
        document.eol = replacement
        editorSurface?.setText(normalized)
        notifyDocumentChanged(document.path, document.version, normalized)
        onDocumentEdited(document)
        documentMetaRevision++
        dialog = null
        status = "Line endings set to $selected"
    }

    /** The status bar's indentation picker: spaces or tabs and the size, for this file only. */
    fun setIndentation(value: Indentation) {
        val document = activeDocument ?: return
        document.indentation = value
        editorSurface?.applyConfig(editorConfig())
        documentRevision++
        documentMetaRevision++
        status = "Indenting with ${value.label.lowercase()}"
    }

    fun redetectIndentation() {
        val document = activeDocument ?: return
        document.indentation = null
        document.indentationDetected = false
        val found = indentation(document)
        editorSurface?.applyConfig(editorConfig())
        documentRevision++
        documentMetaRevision++
        status = if (document.detectedIndentation == null) "Nothing indented yet: using the settings (${found.label})" else "Detected ${found.label}"
    }

    /** Rewrites the leading whitespace of every line to [target] (VS Code's Convert Indentation to Spaces/Tabs). */
    fun convertIndentationTo(target: Indentation) {
        val document = activeDocument ?: return
        val surface = editorSurface ?: return
        val current = indentation(document)
        val updated = convertIndentation(surface.text, current, target)
        document.indentation = target
        if (updated != surface.text) {
            val selection = surface.selection
            replaceEditorText(surface, updated, 0, 0)
            runCatching { surface.setSelection(EditorSelection(selection.active.copy(character = 0), selection.active.copy(character = 0))) }
        }
        editorSurface?.applyConfig(editorConfig())
        documentRevision++
        documentMetaRevision++
        dialog = null
        status = if (target.insertSpaces) "Converted indentation to spaces (${target.tabSize})" else "Converted indentation to tabs (width ${target.tabSize})"
    }

    fun zoomEditor(delta: Float) {
        val size = (settings.editorFontSize + delta).coerceIn(8f, 40f)
        updateSetting(WorkbenchSettings.EDITOR_FONT_SIZE, size.roundToInt())
        status = "Editor font size ${size.roundToInt()}"
    }

    /** The font size while fingers pinch a notebook; saved as `editor.fontSize` when they lift. */
    var pinchFontSize by mutableStateOf<Float?>(null)
        private set

    /** The editor font size shown now: the pinch in progress, else the setting. */
    val shownFontSize: Float get() = pinchFontSize ?: settings.editorFontSize

    fun pinchZoom(factor: Float) {
        pinchFontSize = (shownFontSize * factor).coerceIn(8f, 40f)
    }

    /** Notebooks and the Interactive window, in window coordinates, where a touchpad pinch zooms the font. */
    val fontZoomAreas = mutableMapOf<Any, androidx.compose.ui.geometry.Rect>()

    /** A touchpad pinch, from the activity: the editor under the pointer zooms, or a notebook. */
    fun onTouchpadPinch(event: android.view.MotionEvent): Boolean {
        if (!settings.pinchToZoom) return false
        editorSurface?.touchpadPinch(event)?.let { return it }
        val at = androidx.compose.ui.geometry.Offset(event.x, event.y)
        if (fontZoomAreas.values.none { it.contains(at) } || OwnZoomAreas.contains(at)) return false
        touchpadPinchFactor(event)?.let(::pinchZoom)
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) endPinchZoom()
        return true
    }

    fun endPinchZoom() {
        val size = pinchFontSize?.roundToInt() ?: return
        pinchFontSize = null
        if (size.toFloat() != settings.editorFontSize) {
            updateSetting(WorkbenchSettings.EDITOR_FONT_SIZE, size)
            status = "Editor font size $size"
        }
    }

    // Copilot -----------------------------------------------------------------------------------

    /** Signed out, the language server only costs memory (~280 MB in the guest). */
    private var copilotSignedOut: Boolean
        get() = preferences.getBoolean("copilot-signed-out", false)
        set(value) = preferences.edit().putBoolean("copilot-signed-out", value).apply()
    private var scheduledCopilotStop: ScheduledFuture<*>? = null

    private fun onCopilotSignInState(state: io.github.kinteshi.nookraide.language.CopilotStatus) {
        val signedOut = state.message.contains("not signed", ignoreCase = true) || state.kind == "NotSignedIn"
        if (state.kind == "Normal" || state.kind == "InProgress") {
            copilotSignedOut = false
            scheduledCopilotStop?.cancel(false)
            return
        }
        if (!signedOut) return
        copilotSignedOut = true
        scheduledCopilotStop?.cancel(false)
        scheduledCopilotStop = timer.schedule({
            post {
                if (copilotSignedOut && dialog !is WorkbenchDialog.CopilotSignInCode && copilot.language.isStarted) {
                    copilot.language.close()
                    copilotStatus = "Signed out"
                    copilotStatusKind = "SignedOut"
                }
            }
        }, 30, TimeUnit.SECONDS)
    }

    private fun startCopilot(attempt: Int = 0) {
        val workspace = guestWorkspace ?: return
        if (!copilotEnabled || copilot.language.isStarted || !vfs.isConnected()) return
        if (copilotSignedOut) {
            // Started by "Sign in" (beginCopilotSignIn) instead, so a signed-out guest doesn't pay for it.
            copilotStatus = "Signed out"
            copilotStatusKind = "SignedOut"
            return
        }
        copilotStatus = "Starting"
        copilot.start(workspace).whenComplete { _, error ->
            post {
                if (error != null && attempt < COPILOT_START_RETRIES && connected) {
                    // Right after a daemon restart the server once exited at once (cause unknown;
                    // not seen again in five restarts on 10-28, and the daemon now logs exits with
                    // their stderr). Starting again a few seconds later has worked; wait longer each time.
                    val delay = 3L shl attempt
                    status = "Copilot: ${error.cause?.message ?: error.message}; retrying in $delay s"
                    timer.schedule({ post { startCopilot(attempt + 1) } }, delay, TimeUnit.SECONDS)
                    return@post
                }
                reportLanguageServer("copilot", error)
                if (error != null) {
                    copilotStatus = "Unavailable"
                    status = "Copilot: ${error.cause?.message ?: error.message}"
                } else {
                    copilotStatus = "Ready"
                    // A new server instance hasn't seen any notebook mirror yet.
                    notebookMirrors.clear()
                    documents.forEach(::notifyDocumentOpened)
                    copilot.didFocus(activePath)
                }
            }
        }
    }

    fun enableCopilot(enabled: Boolean) {
        copilotEnabled = enabled
        preferences.edit().putBoolean("copilot-enabled", enabled).apply()
        when {
            !enabled -> {
                copilotStatus = "Off"
                copilot.language.close()
            }
            copilot.language.isReady -> documents.forEach(::notifyDocumentOpened)
            else -> startCopilot()
        }
    }

    /** Status-bar tap: switches suggestions off when Copilot is healthy, otherwise signs in
     *  (a signed-in server just answers "already signed in"), so a sign-in prompt never turns Copilot off. */
    fun onCopilotStatusClick() {
        if (copilotEnabled && copilotStatusKind in setOf("Normal", "InProgress")) {
            runCommand("github.copilot.toggleInlineSuggestions")
        } else {
            beginCopilotSignIn()
        }
    }

    fun beginCopilotSignIn() {
        if (!vfs.isConnected()) {
            status = "Connect to a guest before signing in to Copilot"
            return
        }
        // Copilot stays disabled (and its ~280 MB server stopped) until sign-in succeeds.
        val waitForServer = when {
            copilot.language.isReady -> CompletableFuture.completedFuture(Unit)
            copilot.language.isStarted -> CompletableFuture.supplyAsync({ Unit }, CompletableFuture.delayedExecutor(3, TimeUnit.SECONDS))
            else -> copilot.start(guestWorkspace ?: roots.firstOrNull() ?: return)
        }
        status = "Requesting a Copilot sign-in code"
        waitForServer.thenCompose { copilot.signIn() }.whenComplete { signIn, error ->
            post {
                when {
                    error != null -> status = "Copilot sign-in failed: ${error.cause?.message ?: error.message}"
                    signIn == null -> {
                        status = "Copilot is already signed in"
                        enableCopilot(true)
                    }
                    else -> dialog = WorkbenchDialog.CopilotSignInCode(signIn)
                }
            }
        }
    }

    fun continueCopilotSignIn(signIn: io.github.kinteshi.nookraide.language.CopilotSignIn) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Copilot code", signIn.userCode))
        status = "Code copied; finish signing in on GitHub"
        if (signIn.command == null) openExternal(signIn.verificationUri ?: "https://github.com/login/device")
        copilot.finishSignIn(signIn).whenComplete { _, error ->
            post {
                if (error == null) {
                    if (dialog is WorkbenchDialog.CopilotSignInCode) dialog = null
                    status = "Copilot signed in"
                    enableCopilot(true)
                } else if (signIn.command == null) {
                    status = "Copilot sign-in failed: ${error.message}"
                }
            }
        }
    }

    fun abandonCopilotSignIn() {
        dialog = null
        if (!copilotEnabled) copilot.language.close()
    }

    private fun signOutCopilot() {
        copilot.signOut().whenComplete { _, error ->
            post {
                status = if (error == null) "Signed out of Copilot" else "Copilot sign-out failed: ${error.message}"
                if (error == null) enableCopilot(false)
            }
        }
    }

    /**
     * Copilot's suggestions at [position] of [document], for Aardink's ghost text, which asks once typing pauses and
     * shows the first; null when Copilot isn't on. Call on the main thread.
     */
    fun copilotInlineCompletions(document: DocumentSession, position: LspPosition): CompletableFuture<List<CopilotSuggestion>>? {
        if (onDevice(document.path) || !copilotEnabled || !copilot.language.isReady) return null
        val indentation = indentation(document)
        copilotLog { "aardink request ${document.path.substringAfterLast('/')} ${position.line}:${position.character} v${document.version}" }
        return copilot.inlineCompletion(document.path, document.version, position, indentation.tabSize, indentation.insertSpaces, false)
            .thenApply { suggestions ->
                suggestions.filter { it.insertText.isNotBlank() }.also { shown -> shown.firstOrNull()?.let { post { copilot.didShow(it) } } }
            }
    }

    /** The Aardink editor's state while it shows the active file. */
    private fun aardinkState(): com.aardarch.aardink.core.CodeEditorState? = (editorSurface as? AardinkEditorSurface)?.state

    fun clearNextEdit() {
        scheduledNextEdit?.cancel(false)
        if (nextEdit != null) nextEdit = null
    }

    /** After an edit stops for a moment, asks Copilot where the next change goes (VS Code's NES). */
    private fun scheduleNextEdit() {
        clearNextEdit()
        if (!settings.nextEditSuggestions || nextEditsUnsupported || !copilotEnabled || !copilot.language.isReady) return
        scheduledNextEdit = timer.schedule(
            { post { requestNextEdit(invoked = false) } },
            maxOf(settings.inlineSuggestDelayMs.toLong(), NEXT_EDIT_DELAY_MS),
            TimeUnit.MILLISECONDS,
        )
    }

    private fun requestNextEdit(invoked: Boolean) {
        if (activePath?.let(::onDevice) == true) return
        val document = activeDocument?.takeUnless { it.binary || activeNotebook != null } ?: return
        val surface = editorSurface ?: return
        if (!copilotEnabled || !copilot.language.isReady) {
            if (invoked) status = "Copilot is not ready; run GitHub Copilot: Sign In"
            return
        }
        val version = document.version
        val position = surface.selectionStart()
        copilotLog { "next edit request ${document.path.substringAfterLast('/')} ${position.line}:${position.character} v$version" }
        copilot.inlineEdit(document.path, version, position).whenComplete { edits, error ->
            post {
                val edit = edits?.firstOrNull { it.version == null || it.version == version }
                copilotLog {
                    "next edit reply ${edits?.size} range=${edit?.range} text=${edit?.text?.take(80)?.replace("\n", "⏎")} " +
                        "error=${error?.cause?.message ?: error?.message}"
                }
                val message = error?.let { generateSequence(it) { cause -> cause.cause }.last().message.orEmpty() }
                when {
                    message != null && ("Unhandled method" in message || "not found" in message.lowercase() || "-32601" in message) -> {
                        nextEditsUnsupported = true
                        status = "This Copilot language server has no next edit suggestions"
                    }
                    error != null -> if (invoked) status = "Copilot: $message"
                    activePath != document.path || document.version != version -> Unit
                    edit != null && editorSurface?.let { nextEditPreviewOf(it, edit) } != null -> {
                        nextEdit = document.path to edit
                        copilot.didShowNextEdit(edit)
                    }
                    invoked -> status = "Copilot has no next edit here"
                }
            }
        }
    }

    private fun nextEditPreviewOf(surface: EditorSurface, edit: io.github.kinteshi.nookraide.language.CopilotNextEdit): NextEditPreview? =
        nextEditPreview(surface.text.split('\n').map { it.removeSuffix("\r") }, edit.range, edit.text)

    /** The shown next edit as lines before and after, for the editor's overlay. */
    fun shownNextEdit(): NextEditPreview? {
        val (path, edit) = nextEdit ?: return null
        val surface = editorSurface ?: return null
        if (path != activePath) return null
        return nextEditPreviewOf(surface, edit)
    }

    /** Tab: go to the next edit when the cursor is elsewhere, accept it once there. */
    private fun jumpOrAcceptNextEdit() {
        val (path, edit) = nextEdit ?: return
        val surface = editorSurface ?: return
        if (path != activePath) return
        when (nextEditTab(surface.selectionStart().line, edit.range)) {
            NextEditTab.Jump -> surface.moveCursor(edit.range.start)
            NextEditTab.Accept -> acceptNextEdit()
        }
    }

    fun acceptNextEdit() {
        val (path, edit) = nextEdit ?: return
        val surface = editorSurface ?: return
        nextEdit = null
        if (activePath != path) return
        try {
            val range = edit.range
            val endLine = range.end.line.coerceAtMost(surface.lineCount - 1)
            val endColumn = range.end.character.coerceAtMost(surface.lineText(endLine).length)
            val change = LspTextEdit(LspRange(range.start, LspPosition(endLine, endColumn)), edit.text)
            surface.applyEdits(listOf(change))
            surface.moveCursor(change.endAfterInsert(), reveal = true)
            copilot.acceptedNextEdit(edit)
        } catch (error: RuntimeException) {
            status = "Could not apply the next edit: ${error.message}"
        }
    }

    // Chat ------------------------------------------------------------------------------------

    private fun appendChat(event: AcpEvent) {
        when (event) {
            is AcpEvent.UserMessageChunk -> {
                val last = chatEntries.lastOrNull()
                if (last is ChatEntry.User) chatEntries[chatEntries.lastIndex] = last.copy(text = last.text + event.text)
                else chatEntries.add(ChatEntry.User(event.text))
            }
            is AcpEvent.MessageChunk -> {
                val last = chatEntries.lastOrNull()
                if (last is ChatEntry.Agent) chatEntries[chatEntries.lastIndex] = last.copy(text = last.text + event.text)
                else chatEntries.add(ChatEntry.Agent(event.text))
            }
            is AcpEvent.ThoughtChunk -> {
                val last = chatEntries.lastOrNull()
                if (last is ChatEntry.Thought) chatEntries[chatEntries.lastIndex] = last.copy(text = last.text + event.text)
                else chatEntries.add(ChatEntry.Thought(event.text))
            }
            is AcpEvent.ToolCall -> {
                val index = chatEntries.indexOfLast { it is ChatEntry.Tool && it.id == event.id }
                if (index >= 0) {
                    val existing = chatEntries[index] as ChatEntry.Tool
                    chatEntries[index] = existing.copy(title = event.title ?: existing.title, status = event.status ?: existing.status)
                    // A finished tool may have made or removed files; Explorer and the tabs show it.
                    if (event.status == "completed" && existing.status != "completed") refreshExplorer()
                } else {
                    chatEntries.add(ChatEntry.Tool(event.id, event.title ?: event.kind ?: "Tool call", event.status))
                }
            }
            is AcpEvent.Plan -> chatEntries.add(ChatEntry.Plan(event.entries))
            is AcpEvent.PermissionRequest -> chatEntries.add(ChatEntry.Permission(event.title, event.options, event.respond))
            is AcpEvent.Commands -> Unit
        }
    }

    fun sendChat(text: String) {
        val workspace = guestWorkspace
        if (workspace == null || !vfs.isConnected()) {
            chatEntries.add(ChatEntry.Notice("Connect to a guest workspace first."))
            return
        }
        val references = chatAttachments.toList()
        chatAttachments.clear()
        chatEntries.add(ChatEntry.User(text, references))
        chatBusy = true
        scheduledChatStop?.cancel(false)
        ensureChatSession(workspace).thenCompose { chatAgent.prompt(text, references) }.whenComplete { stopReason, error ->
            post {
                chatBusy = false
                scheduleChatStop()
                chatAuthMethods = chatAgent.authMethods.takeIf { !chatAgent.hasSession }.orEmpty()
                val cause = (error as? CompletionException)?.cause ?: error
                when {
                    cause is JsonRpcException && cause.code == -32000 -> {
                        chatSignInNeeded = true
                        chatEntries.add(ChatEntry.Notice(signInNotice(chatAgentKind)))
                    }
                    cause != null -> chatProblem(cause, "Agent error")
                    stopReason != "end_turn" -> chatEntries.add(ChatEntry.Notice("Turn ended: $stopReason"))
                }
            }
        }
    }

    /** What the pane says when the agent wants a sign-in first. */
    private fun signInNotice(kind: ChatAgentKind): String = when (kind) {
        ChatAgentKind.Copilot ->
            "Copilot chat needs its own GitHub sign-in (separate from inline suggestions). " +
                "Tap “Sign in” for one GitHub login shared with Git, then send again. " +
                "If chat still asks, run “Copilot: Sign In to Chat with copilot login” from the command palette."
        ChatAgentKind.ClaudeCode ->
            "Claude Code needs a sign-in with your Claude account. Tap “Sign in”, open the page, and paste the code it shows."
        ChatAgentKind.Antigravity ->
            "Antigravity needs a sign-in with your Google account. Tap “Sign in”, open the page, and paste the code it shows."
    }

    /** A failed chat request: when the agent isn't installed, the notice comes with an offer to install it. */
    private fun chatProblem(error: Throwable, prefix: String) {
        val cause = (error as? CompletionException)?.cause ?: error
        val message = cause.message.orEmpty()
        val missing = missingDependencyIn(message)
        if (missing != null) {
            chatEntries.add(ChatEntry.Notice("${missing.label} isn't installed in the guest yet."))
            offerInstall(missing, "${missing.label} answers in the Chat view")
        } else {
            chatEntries.add(ChatEntry.Notice("$prefix: $message"))
        }
    }

    // Chat options (model, mode, approvals) ------------------------------------------------

    /** The open session's options as the agent reports them; empty until a session exists. */
    var chatConfigOptions by mutableStateOf<List<io.github.kinteshi.nookraide.ai.AcpConfigOption>>(emptyList())
        private set
    var chatOptionsLoading by mutableStateOf(false)
        private set

    /**
     * A session for the next prompt. When the pane shows a conversation whose agent stopped (idle,
     * reconnect, reasoning effort), it is loaded again quietly so the conversation goes on;
     * otherwise a new one starts.
     */
    private fun ensureChatSession(workspace: String): CompletableFuture<Unit> {
        if (chatAgent.hasSession) return CompletableFuture.completedFuture(Unit)
        val resume = chatShownSession?.takeIf { settings.chatResume }
        return startChatAgent(workspace).thenCompose {
            if (resume != null && chatAgent.canLoadSession) {
                suppressChatReplay = true
                chatAgent.loadSession(resume, workspace)
                    .whenComplete { _, _ -> suppressChatReplay = false }
                    .exceptionallyCompose { chatAgent.newSession(workspace) }
            } else {
                chatAgent.newSession(workspace)
            }
        }.thenCompose {
            chatShownSession = chatAgent.currentSessionId
            applyRememberedChatOptions()
        }
    }

    private fun startChatAgent(workspace: String): CompletableFuture<Unit> =
        if (chatAgent.isStarted) CompletableFuture.completedFuture(Unit) else chatAgent.start(workspace, chatAgentArgs())

    // Chat history ------------------------------------------------------------------------------

    /** The agent session the pane shows (null for a new, empty chat). */
    @Volatile private var chatShownSession: String? = null
    @Volatile private var suppressChatReplay = false

    /** Past chats in this workspace, from the agent's own store (Copilot keeps them in ~/.copilot). */
    var chatSessions by mutableStateOf<List<ChatSessionRow>>(emptyList())
        private set
    var chatSessionsLoading by mutableStateOf(false)
        private set
    var showChatHistory by mutableStateOf(false)

    fun openChatHistory() {
        val workspace = guestWorkspace
        if (workspace == null || !vfs.isConnected()) {
            status = "Connect to a guest workspace to see past chats"
            return
        }
        showChatHistory = true
        chatSessionsLoading = true
        startChatAgent(workspace).thenCompose {
            if (chatAgent.canListSessions) chatAgent.listSessions(workspace) else CompletableFuture.completedFuture(emptyList())
        }.whenComplete { sessions, error ->
            post {
                chatSessionsLoading = false
                scheduleChatStop()
                if (error != null) {
                    status = "Past chats: ${(error.cause ?: error).message}"
                    return@post
                }
                if (!chatAgent.canListSessions) status = "This agent doesn't list its past chats"
                chatSessions = chatSessionRows(sessions, chatHiddenSessions(), ::chatSessionName, chatShownSession)
            }
        }
    }

    /** Shows a past chat: the agent replays it into the pane, and new messages continue it. */
    fun openChatSession(row: ChatSessionRow) {
        val workspace = workspaceRoot ?: return
        if (chatBusy) {
            status = "Wait for the current reply, or stop it, before switching chats"
            return
        }
        showChatHistory = false
        if (row.id == chatShownSession && chatEntries.isNotEmpty()) return
        chatAgent.leaveSession()
        chatEntries.clear()
        chatShownSession = null
        chatBusy = true
        startChatAgent(workspace).thenCompose { chatAgent.loadSession(row.id, workspace) }.whenComplete { _, error ->
            post {
                chatBusy = false
                scheduleChatStop()
                if (error != null) {
                    chatEntries.add(ChatEntry.Notice("Could not open “${row.title}”: ${(error.cause ?: error).message}"))
                } else {
                    chatShownSession = row.id
                }
            }
        }
    }

    /** A new, empty chat beside the others; the one shown stays in the history. */
    fun newChat() {
        if (chatBusy) chatAgent.cancel()
        chatAgent.leaveSession()
        chatShownSession = null
        chatEntries.clear()
        chatBusy = false
        showChatHistory = false
    }

    /** ACP has no rename, so the name is the app's own, shown instead of the agent's title. */
    fun renameChatSession(row: ChatSessionRow, name: String) {
        val trimmed = name.trim()
        preferences.edit().apply {
            if (trimmed.isEmpty()) remove("chat-title-${row.id}") else putString("chat-title-${row.id}", trimmed)
        }.apply()
        chatSessions = chatSessions.map { if (it.id == row.id) it.copy(title = trimmed.ifEmpty { row.agentTitle }) else it }
    }

    /** ACP has no delete; the chat leaves this list (Copilot keeps its files under ~/.copilot/session-state). */
    fun removeChatSession(row: ChatSessionRow) {
        preferences.edit().putStringSet("chat-hidden", chatHiddenSessions() + row.id).apply()
        chatSessions = chatSessions.filterNot { it.id == row.id }
        if (row.id == chatShownSession) newChat()
    }

    private fun chatHiddenSessions(): Set<String> = preferences.getStringSet("chat-hidden", emptySet()).orEmpty()

    private fun chatSessionName(id: String): String? = preferences.getString("chat-title-$id", null)

    /** Copilot CLI reads the reasoning effort at launch only; ACP has no option for it. Claude Code offers effort as a session option instead. */
    private fun chatAgentArgs(): List<String> =
        settings.chatReasoningEffort.takeIf { it.isNotEmpty() && chatAgentKind == ChatAgentKind.Copilot }
            ?.let { listOf("--reasoning-effort", it) }.orEmpty()

    /** Each agent remembers its own choices; Copilot keeps the keys it had before there were others. */
    private fun chatOptionKey(id: String): String =
        if (chatAgentKind == ChatAgentKind.Copilot) "chat-option-$id" else "chat-option-${chatAgentKind.key}-$id"

    /** Saves the agent choice; [switchChatAgent] follows from the settings change. */
    fun selectChatAgent(kind: ChatAgentKind) {
        if (kind == chatAgentKind) return
        if (chatBusy) {
            status = "Wait for the current reply, or stop it, before switching agents"
            return
        }
        updateSetting(WorkbenchSettings.CHAT_AGENT, kind.key)
    }

    /**
     * Another agent answers from the next message on. The chat shown belongs to the old agent,
     * which keeps it in its own history, so the pane starts empty.
     */
    private fun switchChatAgent(kind: ChatAgentKind) {
        val previous = chatAgent
        previous.eventListener = null
        previous.configListener = null
        previous.runningListener = null
        previous.exitListener = null
        previous.stop()
        scheduledChatStop?.cancel(false)
        chatAgent = AcpClient(vfs, kind.tool)
        chatAgentKind = kind
        bindChatAgent()
        chatAgentRunning = false
        chatBusy = false
        chatConfigOptions = emptyList()
        chatAuthMethods = emptyList()
        chatSignInNeeded = false
        chatShownSession = null
        chatSessions = emptyList()
        showChatHistory = false
        chatEntries.clear()
        status = "Chat uses ${kind.label}"
    }

    /** Saves the effort; a running agent ends so the next message starts one with it. */
    fun setChatReasoningEffort(effort: String) {
        if (effort == settings.chatReasoningEffort) return
        updateSetting(WorkbenchSettings.CHAT_REASONING_EFFORT, effort.ifEmpty { null })
        if (chatAgent.isStarted && !chatBusy) {
            chatAgent.stop()
            chatConfigOptions = emptyList()
            chatEntries.add(ChatEntry.Notice("Reasoning effort: ${reasoningEffortLabel(effort)}. ${nextMessageNote()} with it."))
        }
    }

    /** Re-applies the model (and a non-autonomous mode) chosen earlier; approvals always start at the agent's default. */
    private fun applyRememberedChatOptions(): CompletableFuture<Unit> {
        var chain = CompletableFuture.completedFuture(Unit)
        chatAgent.configOptions.filter { it.category in rememberedChatCategories }.forEach { option ->
            val saved = preferences.getString(chatOptionKey(option.id), null)
            // The agent's own name for the saved value, for the picker before the next session.
            option.choices.firstOrNull { it.value == saved }?.let { rememberChatChoice(option.id, it.value, it.name) }
            if (saved != null && saved != option.current && option.choices.any { it.value == saved }) {
                chain = chain.thenCompose { chatAgent.setConfigOption(option.id, saved) }.exceptionally { }
            }
        }
        return chain
    }

    /** The picker's first tap before any message: opens a session so the agent lists its options. */
    fun loadChatOptions() {
        val workspace = guestWorkspace
        if (workspace == null || !vfs.isConnected() || chatOptionsLoading) return
        chatOptionsLoading = true
        ensureChatSession(workspace).whenComplete { _, error ->
            post {
                chatOptionsLoading = false
                scheduleChatStop()
                if (error != null) chatProblem(error, "${chatAgentKind.label} chat")
            }
        }
    }

    fun setChatOption(option: io.github.kinteshi.nookraide.ai.AcpConfigOption, value: String, name: String? = null) {
        // Autopilot is never carried over to a new session, so it isn't shown as the remembered mode either.
        if (option.category in rememberedChatCategories && !value.endsWith("#autopilot")) {
            rememberChatChoice(option.id, value, name ?: option.choices.firstOrNull { it.value == value }?.name)
        }
        chatAgent.setConfigOption(option.id, value).whenComplete { _, error ->
            post { if (error != null) status = "Could not change ${option.name}: ${(error.cause ?: error).message}" }
        }
    }

    /** Saves a choice to re-apply; the name is kept with the value it names, so it can't go stale. */
    private fun rememberChatChoice(id: String, value: String, name: String?) {
        preferences.edit()
            .putString(chatOptionKey(id), value)
            .apply {
                if (name != null) putString("${chatOptionKey(id)}-name", name).putString("${chatOptionKey(id)}-name-of", value)
                else remove("${chatOptionKey(id)}-name").remove("${chatOptionKey(id)}-name-of")
            }
            .apply()
    }

    /** What the picker shows before a session exists: the remembered choice's name, if it will be re-applied. */
    fun rememberedChatChoice(id: String): String? {
        val value = preferences.getString(chatOptionKey(id), null)?.takeUnless { it.endsWith("#autopilot") } ?: return null
        return preferences.getString("${chatOptionKey(id)}-name", null)
            ?.takeIf { preferences.getString("${chatOptionKey(id)}-name-of", null) == value }
            ?: chatValueLabel(value)
    }

    /** The agent holds about 300 MB in the guest; end it after the configured idle time. */
    private fun scheduleChatStop() {
        scheduledChatStop?.cancel(false)
        val minutes = settings.chatIdleMinutes
        scheduledChatStop = timer.schedule(
            {
                post {
                    if (!chatBusy && chatAgent.isStarted) {
                        chatAgent.stop()
                        chatEntries.add(ChatEntry.Notice("Agent stopped after $minutes idle minutes to free guest memory; ${nextMessageNote().replaceFirstChar { it.lowercase() }}."))
                    }
                }
            },
            minutes.toLong(),
            TimeUnit.MINUTES,
        )
    }

    fun cancelChat() = chatAgent.cancel()

    fun endChatSession() {
        chatAgent.stop()
        chatBusy = false
        chatEntries.add(ChatEntry.Notice("Agent stopped; ${nextMessageNote().replaceFirstChar { it.lowercase() }}."))
    }

    /** What the next message does once the agent stopped: agents that reload sessions go on with the chat. */
    private fun nextMessageNote(): String =
        if (settings.chatResume && chatAgent.canLoadSession && chatShownSession != null) {
            "The next message continues this chat"
        } else {
            "The next message starts a new chat"
        }

    // Chat context ------------------------------------------------------------------------------

    private fun attach(reference: ChatReference) {
        chatAttachments.removeAll { it.path == reference.path && it.startLine == reference.startLine && it.detail == reference.detail }
        chatAttachments.add(reference)
        chatVisible = true
        status = "Added ${reference.label} to chat"
    }

    fun attachFileToChat(path: String? = activePath) {
        if (path == null || !isGuestPath(path)) {
            status = "Save the file to the guest before adding it to chat"
            return
        }
        attach(ChatReference(path))
    }

    /** The editor selection (or the cursor's line), or the selected notebook cell, as an excerpt. */
    fun attachSelectionToChat() {
        val path = activePath?.takeIf(::isGuestPath) ?: run {
            status = "Save the file to the guest before adding it to chat"
            return
        }
        activeNotebook?.let { session ->
            val index = session.notebook.cells.indexOfFirst { it.id == session.selectedCell }
            val cell = session.notebook.cells.getOrNull(index) ?: return
            attach(ChatReference(path, text = cell.source, detail = "cell ${index + 1}"))
            return
        }
        val surface = editorSurface ?: return
        val range = surface.selectionOffsets
        val hasSelection = range.first != range.last
        val start = surface.positionAt(range.first)
        val end = surface.positionAt(range.last)
        val firstLine = start.line
        val lastLine = if (hasSelection && end.line > firstLine && end.character == 0) end.line - 1 else end.line
        val excerpt = if (hasSelection) surface.text.substring(range.first, range.last) else surface.lineText(firstLine)
        attach(ChatReference(path, firstLine + 1, lastLine + 1, excerpt))
    }

    fun pickFileForChat() {
        if (!vfs.isConnected()) {
            status = "Connect to a guest to attach files"
            return
        }
        quickOpenFilter = ""
        quickOpenAttachesToChat = true
        dialog = WorkbenchDialog.QuickOpen
    }

    fun removeChatAttachment(reference: ChatReference) {
        chatAttachments.remove(reference)
    }

    /** The pane's and Settings' Sign in: Copilot through the GitHub CLI, the others with their own CLI. */
    fun signInChatAgent() {
        val kind = chatAgentKind
        if (kind == ChatAgentKind.Copilot) {
            signInGitHubInTerminal()
            return
        }
        val dependency = GuestDependency.forAgent(kind)
        if (dependency != null && guestTool(dependency) == DependencyState.Missing) {
            offerInstall(dependency, "${kind.label} answers in the Chat view") { signInChatAgent() }
            return
        }
        chatAgent.stop()
        chatAuthMethods = emptyList()
        chatSignInNeeded = false
        chatVisible = true
        val output = StringBuilder()
        var shown = false
        var terminal: UUID? = null
        terminal = newTerminal(
            kind.loginCommand,
            onOutput = { text ->
                if (!shown) {
                    output.append(text)
                    if (output.length > 32_768) output.delete(0, output.length - 8_192)
                    val id = terminal
                    parseSignInLink(output.toString())?.takeIf { id != null }?.let { link ->
                        shown = true
                        post { chatEntries.add(ChatEntry.SignInLink(kind.label, link.url, id!!, quitAfterCode = false)) }
                    }
                }
            },
            onExit = { code ->
                post {
                    if (code == 0) finishChatSignIn(true, "Signed in to ${kind.label}. Send your message again.")
                    else finishChatSignIn(false, "${kind.label} sign-in did not finish; the terminal shows why.")
                }
            },
        )
        chatLoginTerminal = terminal
        if (terminal != null) chatEntries.add(ChatEntry.Notice("Signing in to ${kind.label} in the terminal…"))
    }

    /** Types the code the sign-in page showed into the waiting login. */
    fun sendSignInCode(entry: ChatEntry.SignInLink, code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        vfs.ptyInput(entry.terminal, (trimmed + "\r").toByteArray())
        val index = chatEntries.indexOf(entry)
        if (index >= 0) chatEntries[index] = entry.copy(codeSent = true)
    }

    /** Some CLIs stay open after signing in; this quits them, which ends the login's shell. */
    fun closeSignInAgent(entry: ChatEntry.SignInLink) {
        vfs.ptyInput(entry.terminal, "/quit".toByteArray())
        timer.schedule({ vfs.ptyInput(entry.terminal, "\r".toByteArray()) }, 400, TimeUnit.MILLISECONDS)
    }

    /** Copilot CLI keeps its own credentials, so chat sign-in runs `copilot login` in a terminal
     *  and lifts its device code into the chat pane. */
    fun signInChatInTerminal() {
        chatAgent.stop()
        chatAuthMethods = emptyList()
        val output = StringBuilder()
        var prompted = false
        chatLoginTerminal = newTerminal(
            COPILOT_LOGIN_COMMAND,
            onOutput = { text ->
                if (!prompted) {
                    output.append(text)
                    parseDeviceCodePrompt(output.toString())?.let { prompt ->
                        prompted = true
                        post { chatEntries.add(ChatEntry.DeviceCode(prompt.url, prompt.code)) }
                    } ?: run { if (output.length > 16_384) output.delete(0, output.length - 4_096) }
                }
            },
            onExit = { code ->
                post {
                    if (code == 0) finishChatSignIn(true, "Signed in. Send your message again.")
                    else finishChatSignIn(false, "Sign-in did not finish; the terminal shows why.")
                }
            },
        )
        if (chatLoginTerminal != null) chatEntries.add(ChatEntry.Notice("Starting `copilot login` in the terminal..."))
    }

    /**
     * One GitHub login for Copilot chat and Git through `gh` (see [GITHUB_SIGN_IN_COMMAND]). The
     * code appears as a card in chat; gh's "Press Enter to open the browser" is answered here.
     */
    fun signInGitHubInTerminal() {
        chatAgent.stop()
        chatAuthMethods = emptyList()
        chatVisible = true
        val output = StringBuilder()
        var prompted = false
        var enterSent = false
        var gitAnswered = false
        var terminal: UUID? = null
        terminal = newTerminal(
            GITHUB_SIGN_IN_COMMAND,
            onOutput = { text ->
                if (enterSent) return@newTerminal
                output.append(text)
                if (output.length > 16_384) output.delete(0, output.length - 4_096)
                val seen = output.toString()
                // gh asks before the code; its default (Yes) is what this flow is for.
                if (!gitAnswered && stripAnsi(seen).contains("Authenticate Git with your GitHub credentials")) {
                    gitAnswered = true
                    terminal?.let { vfs.ptyInput(it, "\r".toByteArray()) }
                }
                if (!prompted) {
                    parseDeviceCodePrompt(seen)?.let { prompt ->
                        prompted = true
                        post { chatEntries.add(ChatEntry.DeviceCode(prompt.url, prompt.code)) }
                    }
                }
                if (prompted && stripAnsi(seen).contains("Press Enter")) {
                    enterSent = true
                    terminal?.let { vfs.ptyInput(it, "\r".toByteArray()) }
                }
            },
            onExit = { code ->
                post {
                    if (code == 0) {
                        finishChatSignIn(true, "Signed in to GitHub. Copilot chat and Git use this account; send your message again.")
                        refreshGitStatus()
                    } else {
                        finishChatSignIn(false, "GitHub sign-in did not finish; the terminal shows why.")
                    }
                }
            },
        )
        chatLoginTerminal = terminal
        if (terminal != null) chatEntries.add(ChatEntry.Notice("Signing in to GitHub in the terminal (installs the GitHub CLI the first time)…"))
    }

    fun openDeviceLogin(entry: ChatEntry.DeviceCode) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("GitHub code", entry.code))
        openLink(entry.url)
    }

    fun cancelChatSignIn() {
        chatLoginTerminal?.let(::closeTerminal)
    }

    private fun finishChatSignIn(success: Boolean, notice: String) {
        if (chatLoginTerminal == null) return
        chatLoginTerminal = null
        val index = chatEntries.indexOfLast { it is ChatEntry.DeviceCode || it is ChatEntry.SignInLink }
        if (success && index >= 0) {
            chatEntries[index] = when (val entry = chatEntries[index]) {
                is ChatEntry.DeviceCode -> entry.copy(done = true)
                is ChatEntry.SignInLink -> entry.copy(done = true)
                else -> entry
            }
        } else if (index >= 0) {
            chatEntries.removeAt(index)
        }
        chatEntries.add(ChatEntry.Notice(notice))
    }

    fun answerPermission(entry: ChatEntry.Permission, optionId: String?) {
        entry.respond(optionId)
        val index = chatEntries.indexOf(entry)
        if (index >= 0) {
            chatEntries[index] = entry.copy(answer = entry.options.firstOrNull { it.id == optionId }?.name ?: "Cancelled")
        }
    }

    // Terminals -------------------------------------------------------------------------------

    /** Opens a guest shell in the panel; [command] is typed into it once the shell is up.
     *  [onOutput] sees the decoded output (on the socket thread) and [onExit] the shell's exit code. */
    fun newTerminal(
        command: String? = null,
        onOutput: ((String) -> Unit)? = null,
        onExit: ((Int?) -> Unit)? = null,
        profile: TerminalProfile? = null,
    ): UUID? {
        if (!vfs.isConnected()) {
            status = "Connect to a guest to open a terminal"
            return null
        }
        val id = UUID.randomUUID()
        val shell = profile ?: defaultTerminalProfile
        val session = createTerminalSession(id, shell.name)
        session.profile = shell
        watchTerminalCommands(session)
        vfs.addPtyListener(id) { event ->
            onPtyEvent(session, event, command)
            when (event) {
                is PtyEvent.Output -> onOutput?.invoke(String(event.data, Charsets.UTF_8))
                is PtyEvent.Exit -> onExit?.invoke(event.code)
                else -> Unit
            }
        }
        if (!vfs.ptySpawn(id, guestWorkspace, 120, 32, shell.path, shell.args, settings.shellIntegration)) {
            status = "Could not start a terminal"
            vfs.removePtyListener(id)
            session.emulator.close()
            return null
        }
        terminals.add(session)
        rememberTerminal(session)
        showTerminal(id)
        return id
    }

    /** Shell integration's marks update the session's commands and the tab's exit status. */
    private fun watchTerminalCommands(session: TerminalSession) {
        session.textLog.onCommandsChanged = {
            post {
                session.commandsRevision++
                val commands = session.textLog.commands()
                // A command that just ended may have made or removed files; Explorer and the tabs show it.
                val finished = commands.count { it.exitCode != null }
                if (finished > session.commandsFinished) refreshExplorer()
                session.commandsFinished = finished
                session.lastExitCode = commands.lastOrNull()?.exitCode
            }
        }
    }

    // The guest keeps a shell running when the app closes, but knows only its folder: its name
    // and profile are kept here, by session id, for the app's next start.

    private fun rememberedTerminals(): JsonObject =
        runCatching { JsonParser.parseString(preferences.getString(TERMINALS_KEY, "{}")).asJsonObject }.getOrDefault(JsonObject())

    private fun rememberTerminal(session: TerminalSession) {
        val all = rememberedTerminals()
        all.add(session.id.toString(), JsonObject().apply {
            addProperty("title", session.title)
            session.profile?.let { profile ->
                addProperty("profile", profile.name)
                addProperty("path", profile.path)
                add("args", com.google.gson.JsonArray().apply { profile.args.forEach(::add) })
            }
        })
        preferences.edit().putString(TERMINALS_KEY, all.toString()).apply()
    }

    private fun forgetTerminal(id: UUID) {
        val all = rememberedTerminals()
        if (all.remove(id.toString()) != null) preferences.edit().putString(TERMINALS_KEY, all.toString()).apply()
    }

    /** Shells to start: the built-in ones and `terminal.integrated.profiles.linux`. */
    val terminalProfiles: List<TerminalProfile> get() = settings.terminalProfiles

    val defaultTerminalProfile: TerminalProfile
        get() = terminalProfiles.firstOrNull { it.name == settings.terminalDefaultProfile } ?: terminalProfiles.firstOrNull() ?: TerminalProfile("bash", "bash")

    /** Two terminals shown side by side (VS Code's split terminal), left first; either can be active. */
    var terminalSplit by mutableStateOf<Pair<UUID, UUID>?>(null)
        private set

    /** Split: a second terminal of the same shell beside the active one (Ctrl+Shift+5). */
    fun splitTerminal() {
        val active = activeTerminal
        val id = newTerminal(profile = active?.profile) ?: return
        if (active != null) terminalSplit = active.id to id
    }

    fun unsplitTerminal() {
        terminalSplit = null
    }

    fun renameTerminal(id: UUID, name: String) {
        val session = terminals.firstOrNull { it.id == id } ?: return
        session.title = name.trim().ifEmpty { return }
        rememberTerminal(session)
        dialog = null
    }

    /** Shell integration's commands in [session], oldest first. */
    fun terminalCommands(session: TerminalSession): List<ShellCommand> {
        session.commandsRevision
        return session.textLog.commands()
    }

    /**
     * Scrolls the terminal so [command]'s prompt is at the top. The library can only scroll by
     * rows, so the rows since it come from the text log (long lines wrapped at the width).
     */
    fun revealTerminalCommand(session: TerminalSession, command: ShellCommand) {
        val scroll = session.scroll ?: return
        val dimensions = session.emulator.dimensions
        val rows = session.textLog.rowsSince(command.startLine, dimensions.columns)
        val target = (rows - dimensions.rows).coerceIn(0, scroll.maxScrollback)
        scroll.scrollBy(target - scroll.position)
    }

    /** Ctrl+Up / Ctrl+Down: the previous or next command's prompt, as VS Code's shell integration does. */
    fun scrollToTerminalCommand(previous: Boolean) {
        val session = activeTerminal ?: return
        val commands = terminalCommands(session)
        if (commands.isEmpty()) {
            status = if (settings.shellIntegration) "No commands marked yet in this terminal" else "Turn on shell integration to move between commands"
            return
        }
        val current = session.commandCursor ?: commands.size
        val next = (if (previous) current - 1 else current + 1).coerceIn(0, commands.size)
        session.commandCursor = next
        if (next == commands.size) {
            session.scroll?.scrollToBottom()
            return
        }
        revealTerminalCommand(session, commands[next])
    }

    fun copyTerminalText(text: String, label: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Terminal", text))
        status = label
    }

    fun rerunTerminalCommand(session: TerminalSession, command: ShellCommand) {
        if (session.exited || command.command.isBlank()) return
        vfs.ptyInput(session.id, "${command.command}\r".toByteArray())
    }

    /** `terminal.integrated.copyOnSelection`: the finished selection goes to the clipboard. */
    fun copyTerminalSelection(session: TerminalSession) {
        if (!settings.terminalCopyOnSelection) return
        val selection = session.selection?.takeIf { it.isSelectionActive } ?: return
        selection.copySelection().takeIf { it.isNotEmpty() }?.let { copyTerminalText(it, "Copied the selection") }
    }

    private fun createTerminalSession(id: UUID, title: String): TerminalSession {
        lateinit var session: TerminalSession
        val emulator = TerminalEmulatorFactory.create(
            initialRows = 32,
            initialCols = 120,
            defaultForeground = Color.White,
            defaultBackground = Color.Black,
            onKeyboardInput = { bytes ->
                val replaying = SystemClock.uptimeMillis() < session.replayUntil
                if (!(replaying && isTerminalReply(bytes))) vfs.ptyInput(id, KeyBar.terminalBytes(bytes))
            },
            onResize = { dimensions ->
                if (dimensions.columns > 0 && dimensions.rows > 0) vfs.ptyResize(id, dimensions.columns, dimensions.rows)
            },
            onClipboardCopy = { text ->
                post {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("Terminal", text))
                }
            },
            autoDetectUrls = true,
        )
        session = TerminalSession(id, emulator, title)
        return session
    }

    private fun onPtyEvent(session: TerminalSession, event: PtyEvent, initialCommand: String?) {
        when (event) {
            is PtyEvent.Output -> {
                session.emulator.writeInput(event.data, 0, event.data.size)
                session.textLog.append(event.data)
            }
            is PtyEvent.Spawned -> {
                session.spawned = true
                if (initialCommand != null) {
                    timer.schedule({ vfs.ptyInput(session.id, "$initialCommand\r".toByteArray()) }, 400, TimeUnit.MILLISECONDS)
                }
            }
            is PtyEvent.Exit -> post {
                session.exited = true
                session.exitCode = event.code
                session.emulator.writeInput("\r\n[process exited with code ${event.code ?: "?"}]\r\n".toByteArray())
            }
            // The shell never started (a profile's program missing): say so, and how to get it.
            is PtyEvent.Error -> if (!session.spawned && event.message.startsWith("could not start shell")) {
                post {
                    session.exited = true
                    val program = session.profile?.path?.substringAfterLast('/') ?: "the shell"
                    val missing = "No viable candidates" in event.message || "No such file" in event.message
                    session.emulator.writeInput(
                        (if (missing) "[$program isn't installed in the guest: sudo apt install $program]\r\n" else "[${event.message}]\r\n").toByteArray(),
                    )
                    // A built-in shell from Debian: offer to install it, then open it.
                    val profile = session.profile
                    if (missing && profile != null && program in INSTALLABLE_SHELLS && dialog == null) {
                        dialog = WorkbenchDialog.GuestCommand(
                            title = "Install $program?",
                            text = "$program isn't installed in the guest. This installs it from Debian in a new terminal, then opens a $program terminal.",
                            command = aptInstall(program),
                            done = "Installed $program",
                            then = {
                                closeTerminal(session.id)
                                newTerminal(profile = profile)
                            },
                        )
                    }
                }
            } else if (event.message == "unknown terminal session") {
                // After the daemon restarts (an update, a guest reboot) its shells are gone. Every
                // key or resize sent to one gets this error back; say it once.
                post { endLostTerminal(session) }
            } else {
                session.emulator.writeInput("\r\n[terminal error: ${event.message}]\r\n".toByteArray())
            }
        }
    }

    private fun endLostTerminal(session: TerminalSession) {
        forgetTerminal(session.id)
        if (session.exited) return
        session.exited = true
        session.emulator.writeInput("\r\n[this terminal ended when the guest daemon restarted; open a new one with +]\r\n".toByteArray())
    }

    // Terminal find and links ---------------------------------------------------------------------

    /** The terminal panel's find bar (Ctrl+F in a terminal, as in VS Code). */
    var terminalFindVisible by mutableStateOf(false)
    var terminalFindQuery by mutableStateOf("")
    var terminalFindCaseSensitive by mutableStateOf(false)
    /** Bumped to put the keyboard in the find field. */
    var terminalFindFocus by mutableIntStateOf(0)
        private set

    fun showTerminalFind() {
        panelVisible = true
        panelTab = PanelTab.Terminal
        compactDestination = CompactDestination.Terminal
        terminalFindVisible = true
        terminalFindLine = null
        terminalFindFocus++
    }

    /** The active terminal's lines that have the find text (the view re-reads as output arrives). */
    fun terminalMatches(): List<TerminalMatch> {
        val session = activeTerminal ?: return emptyList()
        val (firstLine, lines) = session.textLog.numberedSnapshot()
        return findInTerminal(lines, terminalFindQuery, terminalFindCaseSensitive, firstLine = firstLine)
    }

    /** The match the find bar last went to (Enter, Shift+Enter or a tap), as its line; null for none yet. */
    var terminalFindLine by mutableStateOf<Long?>(null)

    /**
     * Scrolls the terminal so [line] (a text-log line) sits in the middle of the view, as VS Code's
     * terminal find reveals a match. Rows come from the text log, long lines wrapped at the width.
     */
    fun revealTerminalLine(session: TerminalSession, line: Long) {
        terminalFindLine = line
        val scroll = session.scroll ?: return
        val dimensions = session.emulator.dimensions
        val rows = session.textLog.rowsSince(line, dimensions.columns)
        val target = (rows - (dimensions.rows + 1) / 2).coerceIn(0, scroll.maxScrollback)
        scroll.scrollBy(target - scroll.position)
    }

    /** Enter / Shift+Enter in the find bar: the next (older is previous) match from the last one, newest first. */
    fun stepTerminalMatch(matches: List<TerminalMatch>, previous: Boolean) {
        val session = activeTerminal ?: return
        if (matches.isEmpty()) return
        val current = terminalFindLine?.let { line -> matches.indexOfFirst { it.line == line } }?.takeIf { it >= 0 }
        val next = when {
            current == null -> matches.size - 1
            previous -> (current - 1 + matches.size) % matches.size
            else -> (current + 1) % matches.size
        }
        revealTerminalLine(session, matches[next].line)
    }

    /**
     * A traceback reference in a notebook output: `Cell In[3], line 5` selects the cell that ran
     * as [3] (its line is named in the status bar); a file opens at its line.
     */
    fun openTracebackTarget(session: NotebookSession, target: TracebackTarget) {
        when (target) {
            is TracebackTarget.Cell -> {
                val cell = session.notebook.cells.firstOrNull { it.executionCount == target.executionCount }
                if (cell == null) {
                    status = "No cell ran as [${target.executionCount}] since the kernel started; it may have run again"
                    return
                }
                // The Interactive window's runs came from a .py file: go to the line there.
                interactiveOrigin(cell)?.let { (path, firstLine) ->
                    openGuestFileAt(path, firstLine + target.line, null)
                    return
                }
                session.selectedCell = cell.id
                session.caretAtEnd = false
                session.focusRequest++
                status = "Cell [${target.executionCount}], line ${target.line}"
            }
            is TracebackTarget.File -> {
                val root = workspaceRoot?.trimEnd('/') ?: return
                openGuestFileAt(guestPath(target.path, root), target.line, null)
            }
        }
    }

    /** A tapped find result: its first link opens; a line without one is copied. */
    fun openTerminalLine(text: String) {
        val link = detectTerminalLinks(listOf(text)).firstOrNull()
        if (link != null) {
            openTerminalLink(link)
        } else {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Terminal line", text))
            status = "Copied the line"
        }
    }

    /** Terminal: Open Detected Link…: the web addresses and file:line references in the terminal's output. */
    fun showTerminalLinks() {
        val session = activeTerminal
        if (session == null) {
            status = "Open a terminal first"
            return
        }
        val links = detectTerminalLinks(session.textLog.snapshot())
        if (links.isEmpty()) {
            status = "No links or file:line references in this terminal's output"
            return
        }
        commandFilter = ""
        dialog = WorkbenchDialog.TerminalLinks(links)
    }

    /**
     * Opens a link from the terminal: a web address in the browser; a file (relative ones from
     * the workspace folder, where terminals start) at its line, once the guest confirms it exists.
     */
    fun openTerminalLink(link: TerminalLink) {
        dialog = null
        when (link) {
            is TerminalLink.Web -> openLink(link.url)
            is TerminalLink.File -> {
                val root = workspaceRoot?.trimEnd('/') ?: return
                openGuestFileAt(guestPath(link.path, root), link.line, link.column)
            }
        }
    }

    /** The guest user's home, from the workspace path (/home/<user>/…). */
    private fun guestHome(root: String): String =
        Regex("^/home/[^/]+").find(root)?.value ?: root

    /** An absolute guest path for [path]: as is, `~/` from the home, else from [base]. */
    private fun guestPath(path: String, base: String): String = when {
        path.startsWith("/") -> path
        path == "~" || path.startsWith("~/") -> guestHome(base) + path.removePrefix("~")
        else -> java.io.File(base, path).normalize().path
    }

    /** Opens [path] at [line] and [column] (1-based) once the guest says it is a file. */
    private fun openGuestFileAt(path: String, line: Int?, column: Int?) {
        files.stat(path).whenComplete { entry, error ->
            post {
                if (error != null || entry.isDirectory) {
                    status = "No file at $path"
                    return@post
                }
                val position = JsonObject().apply {
                    addProperty("line", ((line ?: 1) - 1).coerceAtLeast(0))
                    addProperty("character", ((column ?: 1) - 1).coerceAtLeast(0))
                }
                navigateToLocation(LanguageLocation(java.net.URI("file", "", path, null).toASCIIString(), JsonObject().apply {
                    add("start", position)
                    add("end", position)
                }))
            }
        }
    }

    /** Reconnects the panel to shells the guest kept running, including ones from an earlier app session. */
    private fun reattachTerminals() {
        val remembered = rememberedTerminals()
        vfs.guestPtySessions.forEach { info ->
            val session = terminals.firstOrNull { it.id == info.sessionId }
                ?: run {
                    // One from an earlier app session: its remembered name and profile, else its folder.
                    val saved = remembered.getAsJsonObject(info.sessionId.toString())
                    val title = saved?.get("title")?.asString ?: info.cwd.substringAfterLast('/').ifEmpty { "bash" }
                    createTerminalSession(info.sessionId, title).also { session ->
                        session.spawned = true
                        session.profile = saved?.get("profile")?.asString?.let { name ->
                            TerminalProfile(
                                name,
                                saved.get("path")?.asString ?: name,
                                saved.getAsJsonArray("args")?.map { it.asString }.orEmpty(),
                            )
                        }
                        // The replay brings shell integration's marks back with the output.
                        watchTerminalCommands(session)
                        terminals += session
                    }
                }
            session.emulator.clearScreen()
            // The replay sends the scrollback again; the text copy starts over with it.
            session.textLog.clear()
            session.replayUntil = SystemClock.uptimeMillis() + TERMINAL_REPLAY_WINDOW_MS
            vfs.addPtyListener(session.id) { event -> onPtyEvent(session, event, null) }
            vfs.ptyReattach(session.id)
        }
        terminals.filter { session -> vfs.guestPtySessions.none { it.sessionId == session.id } }
            .forEach(::endLostTerminal)
        if (activeTerminalId == null) activeTerminalId = terminals.firstOrNull()?.id
    }

    fun showTerminal(id: UUID? = activeTerminalId) {
        activeTerminalId = id ?: terminals.firstOrNull()?.id
        panelVisible = true
        panelTab = PanelTab.Terminal
        compactDestination = CompactDestination.Terminal
    }

    fun closeTerminal(id: UUID) {
        if (terminalSplit?.let { id == it.first || id == it.second } == true) terminalSplit = null
        val session = terminals.firstOrNull { it.id == id } ?: return
        forgetTerminal(id)
        if (!session.exited) vfs.ptyKill(id)
        vfs.removePtyListener(id)
        session.emulator.close()
        terminals.remove(session)
        if (activeTerminalId == id) activeTerminalId = terminals.lastOrNull()?.id
        if (id == chatLoginTerminal) finishChatSignIn(false, "Sign-in cancelled.")
    }

    private fun toggleTerminal() {
        if (panelShown && panelTab == PanelTab.Terminal) {
            panelVisible = false
            return
        }
        if (terminals.isEmpty()) newTerminal() else showTerminal()
    }

    private fun runActiveFile() {
        val document = activeDocument ?: return
        if (!isGuestPath(document.path)) {
            status = "Save the file to the guest workspace before running it"
            return
        }
        val command = when (document.languageId) {
            "py" -> "python3 '${document.path}'"
            "sh" -> "bash '${document.path}'"
            "js", "mjs" -> "node '${document.path}'"
            else -> {
                status = "No run command for .${document.languageId} files"
                return
            }
        }
        saveActiveDocument()
        val target = activeTerminal?.takeUnless { it.exited }
        if (target == null) newTerminal(command) else {
            vfs.ptyInput(target.id, "$command\r".toByteArray())
            showTerminal(target.id)
        }
    }

    // Notebooks -------------------------------------------------------------------------------

    private fun openNotebook(document: DocumentSession): Boolean {
        val notebook = try {
            NotebookDocument.parse(document.path, document.text)
        } catch (error: RuntimeException) {
            status = "Could not open notebook: ${error.message}"
            return false
        }
        // A restored draft has unsaved cells.
        notebook.dirty = document.dirty
        notebooks[document.path] = notebookSession(document, notebook).also { session ->
            // Before its kernel runs, the cells resolve imports with the Python it ran last time.
            session.kernelPython = notebook.kernelName?.let { kernelPythons()[it] }?.takeIf { it.isJsonPrimitive }?.asString
            // Restore any saved metadata.widgets snapshot so widgets render immediately offline or before a run.
            session.widgets.loadSavedState(notebook.metadata)
        }
        return true
    }

    /** Kernelspec name → the Python it runs, kept from kernels started before (the bridge knows it only once asked). */
    private fun kernelPythons(): JsonObject =
        runCatching { JsonParser.parseString(preferences.getString(KERNEL_PYTHONS_KEY, "{}")).asJsonObject }.getOrDefault(JsonObject())

    /** A notebook and its kernel client, with the kernel's messages wired to its cells. */
    private fun notebookSession(document: DocumentSession, notebook: NotebookDocument): NotebookSession {
        val kernel = KernelClient(vfs)
        val session = NotebookSession(document, notebook, kernel)
        kernel.outputListener = { cellId, output, displayId -> post { appendCellOutput(session, cellId, output, displayId) } }
        kernel.updateDisplayListener = { displayId, output ->
            post { if (session.displays.update(notebook.cells, displayId, output)) notebook.dirty = true }
        }
        kernel.clearListener = { cellId, wait ->
            post { notebook.cells.firstOrNull { it.id == cellId }?.let { session.displays.clear(it, wait) } }
        }
        // The bridge runs executes one at a time, in the order sent, and says "busy" as each
        // starts: that starts the oldest cell still waiting (and its timer).
        kernel.busyListener = { busy ->
            post {
                session.busy = busy
                if (busy) {
                    session.executing.firstOrNull { !it.running }?.let { cell ->
                        cell.queued = false
                        cell.running = true
                        cell.runStartedAt = System.currentTimeMillis()
                    }
                }
            }
        }
        kernel.widgetListener = { message -> post { session.widgets.apply(message) } }
        kernel.exitListener = { message ->
            post {
                session.kernelState = message
                session.kernelName = null
                session.widgets.clearLive()
                val now = System.currentTimeMillis()
                notebook.cells.forEach { cell ->
                    if (cell.running) cell.lastRun = CellRun(failed = true, millis = cell.runStartedAt?.let { now - it }, finishedAt = now)
                    cell.running = false
                    cell.queued = false
                    cell.runStartedAt = null
                }
                session.executing.clear()
            }
        }
        return session
    }

    /** A widget the user changed (a slider moved, text typed): shown at once, linked, and sent to the kernel. */
    fun changeWidget(session: NotebookSession, model: io.github.kinteshi.nookraide.notebook.WidgetModel, change: JsonObject) {
        val messages = session.widgets.changeAndPropagate(model, change)
        messages.forEach { (commId, payload) -> sendToWidget(session, commId, payload) }
    }

    /** A widget event: "click" for a button, "submit" for Enter in a text box. */
    fun widgetEvent(session: NotebookSession, model: io.github.kinteshi.nookraide.notebook.WidgetModel, event: String) {
        sendToWidget(session, model.id, NotebookWidgets.event(event))
    }

    /** Raw comm message (JSON + base64 binary buffers) sent from an embedded WebView widget. */
    fun sendRawWidgetComm(session: NotebookSession, commId: String, dataJson: String, buffersJson: String) {
        val data = runCatching { JsonParser.parseString(dataJson).asJsonObject }.getOrNull() ?: return
        val buffers = runCatching {
            JsonParser.parseString(buffersJson).asJsonArray.mapNotNull { elem ->
                elem.takeIf { it.isJsonPrimitive }?.asString
            }
        }.getOrDefault(emptyList())
        sendToWidget(session, commId, data, buffers)
    }

    private fun sendToWidget(
        session: NotebookSession,
        commId: String,
        data: JsonObject,
        buffers: List<String> = emptyList(),
    ) {
        if (!session.kernel.isStarted) {
            status = "The widget's kernel isn't running; run the cell again"
            return
        }
        session.kernel.commMessage(commId, data, buffers).whenComplete { _, error ->
            if (error != null) post { status = "Widget: ${error.cause?.message ?: error.message}" }
        }
    }

    private fun appendCellOutput(session: NotebookSession, cellId: String, output: JsonObject, displayId: String? = null) {
        val cell = session.notebook.cells.firstOrNull { it.id == cellId } ?: return
        session.displays.beforeOutput(cell)
        val last = cell.outputs.lastOrNull()
        // Merge consecutive stream chunks the way Jupyter front ends do.
        if (output.get("output_type")?.asString == "stream" && last?.get("output_type")?.asString == "stream" &&
            last.get("name")?.asString == output.get("name")?.asString
        ) {
            val merged = last.deepCopy()
            merged.addProperty(
                "text",
                NotebookDocument.multiline(last.get("text")) + NotebookDocument.multiline(output.get("text")),
            )
            cell.outputs[cell.outputs.lastIndex] = merged
        } else {
            session.displays.append(cell, output, displayId)
        }
        session.notebook.dirty = true
    }

    /** Lists kernels from the guest (conda, venvs, system Python with ipykernel) and asks which to use. */
    /** Finds kernels; starts [preferredSpec] (or the notebook's own kernel) directly when it exists. */
    fun chooseKernel(session: NotebookSession, preferredSpec: String? = null) {
        if (onDevice(session.document.path) || !vfs.isConnected()) {
            status = if (onDevice(session.document.path)) {
                "Kernels run in the guest; a notebook on this device keeps its saved outputs"
            } else {
                "Running cells needs the guest; the outputs are kept"
            }
            return
        }
        val directory = session.document.path.substringBeforeLast('/')
        // Opening the picker while a kernel runs must not make it look stopped.
        val running = session.kernelName != null
        if (!running) session.kernelState = "Finding kernels…"
        val launched = if (session.kernel.isStarted) CompletableFuture.completedFuture(Unit) else session.kernel.launch(directory)
        launched.thenCompose { session.kernel.kernelSpecs() }.whenComplete { discovery, error ->
            post {
                if (error != null) {
                    val message = generateSequence(error) { it.cause }.last().message ?: "the bridge didn't start"
                    session.kernelState = "Kernel bridge unavailable"
                    if (missingDependencyIn(message) == GuestDependency.JupyterBridge) {
                        status = "Jupyter: the kernel bridge isn't installed in the guest"
                        offerInstall(GuestDependency.JupyterBridge, "Notebooks run through the Jupyter bridge, which isn't installed in the guest.") {
                            chooseKernel(session, preferredSpec)
                        }
                    } else {
                        status = "Jupyter: $message"
                    }
                    return@post
                }
                val specs = discovery.specs
                if (!running) session.kernelState = if (specs.isEmpty()) "No kernels yet" else "No kernel"
                val preferred = preferredSpec ?: session.notebook.kernelName ?: settings.jupyterDefaultKernel
                val match = specs.firstOrNull { it.name == preferred }
                // Rows that set up an environment, for a guest with no conda yet.
                val picker = {
                    checkGuestTools {
                        val setup = listOf(GuestDependency.Conda).filter { guestTool(it) == DependencyState.Missing }
                        if (specs.isEmpty() && discovery.installable.isEmpty() && setup.isEmpty()) {
                            session.kernelState = "No kernels found"
                            status = "No Python environment with ipykernel was found in the guest"
                        } else {
                            dialog = WorkbenchDialog.KernelPicker(session.document.path, specs, discovery.installable, setup)
                        }
                    }
                }
                if (match != null && session.kernelName == null) {
                    // A notebook from elsewhere (VS Code, Copilot) names a kernel such as "python3"
                    // that may not start here; fall back to asking instead of failing on every run.
                    startKernel(session, match, onFailure = picker)
                } else {
                    picker()
                }
            }
        }
    }

    fun startKernel(session: NotebookSession, spec: io.github.kinteshi.nookraide.notebook.KernelSpec, onFailure: (() -> Unit)? = null) {
        if (dialog is WorkbenchDialog.KernelPicker) dialog = null
        val directory = session.document.path.substringBeforeLast('/')
        session.kernelState = "Starting ${spec.displayName}…"
        val ready = if (session.kernelName != null) {
            // Switching kernels: restart the bridge so it owns exactly one kernel.
            session.kernel.stop()
            CompletableFuture.supplyAsync({ Unit }, CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS))
                .thenCompose { session.kernel.launch(directory) }
        } else {
            CompletableFuture.completedFuture(Unit)
        }
        ready.thenCompose { session.kernel.startKernel(spec.name, directory, settings.plotlyDisplayIds) }.whenComplete { _, error ->
            post {
                if (error != null) {
                    session.kernelState = "Kernel failed to start"
                    status = "Kernel ${spec.displayName}: ${error.cause?.message ?: error.message}"
                    // Queued cells wait for the kernel picked next instead of retrying this one.
                    if (onFailure != null) onFailure() else pendingExecution.remove(session.document.path)?.forEach { it.queued = false }
                    documentRevision++
                } else {
                    session.kernelName = spec.displayName
                    session.kernelState = "Idle"
                    onKernelPython(session, spec.name, spec.python)
                    session.variables = null
                    refreshVariablesIfShown(session)
                    session.focusRequest++
                    if (session.notebook.kernelName != spec.name) session.notebook.setKernel(spec.name, spec.displayName, spec.language)
                    documentRevision++
                    pendingExecution.remove(session.document.path)?.forEach { pendingCell ->
                        pendingCell.queued = false
                        runCell(session, pendingCell)
                    }
                }
            }
        }
    }

    private val pendingExecution = mutableMapOf<String, MutableList<NotebookCell>>()

    /** Drops cells waiting for a kernel (the picker was dismissed), so the next run asks again. */
    fun cancelPendingExecution(session: NotebookSession) {
        pendingExecution.remove(session.document.path)
        session.notebook.cells.forEach { it.queued = false }
        documentRevision++
    }

    /**
     * Installs ipykernel into a guest environment in a visible terminal, so nothing changes
     * silently. When pip succeeds the terminal closes its shell and the new kernel starts.
     */
    fun installKernelPackage(session: NotebookSession, candidate: io.github.kinteshi.nookraide.notebook.InstallableKernel) {
        dialog = null
        session.notebook.cells.forEach { it.queued = false }
        pendingExecution.remove(session.document.path)
        // Debian's system Python refuses pip (PEP 668, "externally managed"): give it a venv in
        // ~/.venv, which the bridge discovers, instead of installing into the system.
        val systemPython = candidate.label == "system"
        val uv = guestTool(GuestDependency.Uv) is DependencyState.Found
        val command = if (systemPython) {
            createVenvCommand(candidate.python, uv) + " && exit"
        } else {
            ipykernelInstallCommand(candidate.python, (guestTool(GuestDependency.Conda) as? DependencyState.Found)?.path, uv) + " && exit"
        }
        newTerminal(command, onExit = { code ->
            post {
                if (code == 0) {
                    chooseKernel(session, generatedKernelName(if (systemPython) ".venv" else candidate.label))
                } else {
                    session.kernelState = "ipykernel install failed"
                    status = "pip could not install ipykernel into ${candidate.label}; the terminal shows why"
                }
            }
        })
        session.kernelState = "Installing ipykernel…"
        status = "Installing ipykernel into ${candidate.label}…"
    }

    fun runCell(session: NotebookSession, cell: NotebookCell, advance: Boolean = false) {
        if (advance) selectNextCell(session, cell, insertIfLast = true)
        if (cell.type != CellType.Code || cell.running || cell.queued) return
        // Kernels run in the guest. Offline or on this device, a run would clear the outputs, then fail: they're kept instead.
        if (onDevice(session.document.path) || !vfs.isConnected()) {
            status = if (onDevice(session.document.path)) {
                "Kernels run in the guest; a notebook on this device keeps its saved outputs"
            } else {
                "Running cells needs the guest; the outputs are kept"
            }
            return
        }
        if (session.kernelName == null) {
            val pending = pendingExecution.getOrPut(session.document.path) { mutableListOf() }
            val firstRequest = pending.isEmpty()
            pending.add(cell)
            cell.queued = true
            if (firstRequest) chooseKernel(session)
            return
        }
        cell.queued = true
        cell.lastRun = null
        cell.outputs.clear()
        cell.outputPresentation.clear()
        // An earlier run's saved timing no longer applies (JupyterLab drops it too).
        clearTiming(cell.metadata)
        session.executing.addLast(cell)
        session.notebook.dirty = true
        documentRevision++
        session.kernel.execute(cell.id, cell.source).whenComplete { reply, error ->
            post {
                val now = System.currentTimeMillis()
                val started = cell.runStartedAt
                session.executing.remove(cell)
                cell.queued = false
                cell.running = false
                cell.runStartedAt = null
                val millis = started?.let { now - it }
                when {
                    error != null -> {
                        status = "Execution failed: ${error.cause?.message ?: error.message}"
                        cell.lastRun = CellRun(failed = true, millis = millis, finishedAt = now)
                    }
                    // Skipped after an earlier cell failed (stop_on_error): it didn't run.
                    reply.status == "aborted" -> cell.lastRun = null
                    else -> {
                        cell.executionCount = reply.executionCount
                        cell.lastRun = CellRun(failed = reply.status == "error", millis = millis, finishedAt = now)
                        if (settings.recordTiming && started != null) recordTiming(cell.metadata, started, now)
                    }
                }
                session.kernelState = when {
                    !connected || !session.kernel.isStarted -> "Disconnected"
                    session.executing.isEmpty() -> "Idle"
                    else -> "Busy"
                }
                documentRevision++
                if (session.executing.isEmpty()) refreshVariablesIfShown(session)
            }
        }
        session.kernelState = "Busy"
    }

    // Interactive window ------------------------------------------------------------------------

    /** The .py file whose Interactive window the panel shows. */
    var interactivePath by mutableStateOf<String?>(null)

    private fun interactiveKey(path: String) = "$path$INTERACTIVE_SUFFIX"

    /** A .py file's Interactive window: a notebook of its runs that is never saved, kept in [notebooks] under its own key. */
    fun interactiveSession(path: String): NotebookSession? = notebooks[interactiveKey(path)]

    /** The active .py file's Interactive window, once it has one. */
    val activeInteractive: NotebookSession?
        get() = activeDocument?.takeIf { activeNotebook == null && it.languageId == "py" }?.path?.let(::interactiveSession)

    val shownInteractive: NotebookSession? get() = interactivePath?.let(::interactiveSession)

    private fun interactiveFor(path: String): NotebookSession =
        interactiveSession(path) ?: run {
            val key = interactiveKey(path)
            val document = DocumentSession(key, "", null, dirty = false)
            notebookSession(document, NotebookDocument(key, emptyList(), JsonObject(), 5)).also { notebooks[key] = it }
        }

    /** The `# %%` cells of the active Python file (none for other files). */
    fun activePythonCells(): List<PythonCell> {
        editRevision
        documentRevision
        val document = activeDocument?.takeIf { !it.binary && activeNotebook == null && it.languageId == "py" } ?: return emptyList()
        return pythonCellsCache.of(document.text, ::pythonCells)
    }

    /** The .py file and the 0-based line of the first code line a run of the Interactive window came from. */
    fun interactiveOrigin(cell: NotebookCell): Pair<String, Int>? {
        val origin = cell.metadata.getAsJsonObject(INTERACTIVE_ORIGIN) ?: return null
        val path = origin.get("path")?.asString ?: return null
        return path to (origin.get("line")?.asInt ?: return null)
    }

    /** Goes to the line of the .py file a run came from. */
    fun openInteractiveOrigin(cell: NotebookCell) {
        val (path, line) = interactiveOrigin(cell) ?: return
        openGuestFileAt(path, line + 1, null)
    }

    /** Runs the cells at the cursor ([range]) of the active .py file in its Interactive window. */
    fun runPythonCells(range: CellRange, advance: Boolean = false) {
        val document = activeDocument?.takeIf { it.languageId == "py" && activeNotebook == null } ?: return
        val cells = pythonCells(document.text)
        val line = editorSurface?.selection?.active?.line ?: 0
        val chosen = cellsToRun(cells, line, range)
        if (chosen.isEmpty()) {
            status = if (cells.isEmpty()) "No # %% cells in this file" else "No cell to run here"
            return
        }
        chosen.forEach { cell -> runInteractive(document.path, pythonCellCode(document.text, cell), cell.firstCodeLine) }
        if (advance) {
            val next = cells.firstOrNull { it.marker > (cells.cellAt(line)?.marker ?: line) }
            val target = next?.firstCodeLine ?: cells.cellAt(line)?.end ?: line
            editorSurface?.moveCursor(LspPosition(target.coerceAtMost((editorSurface?.lineCount ?: 1) - 1), 0))
        }
    }

    /** Runs the lenses' cell (Run Cell above a `# %%` line). */
    fun runPythonCell(cell: PythonCell, range: CellRange = CellRange.Current) {
        val document = activeDocument?.takeIf { it.languageId == "py" } ?: return
        val cells = cellsToRun(pythonCells(document.text), cell.marker, range)
        cells.forEach { runInteractive(document.path, pythonCellCode(document.text, it), it.firstCodeLine) }
    }

    /** The selection, or the cursor's line, in the Interactive window. */
    fun runSelectionInteractive() {
        val document = activeDocument?.takeIf { it.languageId == "py" && activeNotebook == null } ?: run {
            status = "Open a Python file to run its code in the Interactive window"
            return
        }
        val surface = editorSurface ?: return
        val range = surface.selectionOffsets
        val (code, line) = if (range.first != range.last) {
            surface.text.substring(range.first, range.last) to surface.positionAt(range.first).line
        } else {
            val line = surface.selection.active.line
            surface.lineText(line) to line
        }
        if (code.isBlank()) return
        runInteractive(document.path, code.trimEnd(), line)
    }

    /** Adds a run to [path]'s Interactive window and sends it to its kernel (asking for one first). */
    fun runInteractive(path: String, code: String, firstLine: Int?) {
        if (code.isBlank()) return
        val session = interactiveFor(path)
        val cell = NotebookCell.empty().also { it.source = code }
        if (firstLine != null) {
            cell.metadata.add(INTERACTIVE_ORIGIN, JsonObject().apply {
                addProperty("path", path)
                addProperty("line", firstLine)
            })
        }
        session.notebook.cells.add(cell)
        session.selectedCell = cell.id
        showInteractive(path)
        runCell(session, cell)
    }

    /** Opens the panel on [path]'s Interactive window ("Jupyter: Create Interactive Window"). */
    fun showInteractive(path: String? = activeDocument?.path?.takeIf { it.endsWith(".py") } ?: interactivePath) {
        if (path != null) {
            interactivePath = path
            interactiveFor(path)
        }
        panelVisible = true
        panelTab = PanelTab.Interactive
        compactDestination = CompactDestination.Terminal
    }

    fun clearInteractive(session: NotebookSession) {
        session.notebook.cells.removeAll { !it.running && !it.queued }
        documentRevision++
    }

    /** Ends the window's kernel and forgets its runs. */
    fun closeInteractive(path: String) {
        notebooks.remove(interactiveKey(path))?.kernel?.stop()
        if (interactivePath == path) interactivePath = null
        documentRevision++
    }

    /** The Interactive window's runs as a notebook next to the file ("Export as Jupyter Notebook"). */
    fun exportInteractive(session: NotebookSession) {
        val path = interactivePath ?: return
        exportInteractive(session, path, 1)
    }

    /** Writes to `name.ipynb`, or `name-2.ipynb` and on when that exists (never over a file). */
    private fun exportInteractive(session: NotebookSession, path: String, attempt: Int) {
        val target = path.removeSuffix(".py") + (if (attempt == 1) "" else "-$attempt") + ".ipynb"
        val cells = session.notebook.cells.map { cell ->
            val metadata = cell.metadata.deepCopy().apply { remove(INTERACTIVE_ORIGIN) }
            NotebookCell(cell.id, cell.type, cell.source, cell.outputs.toList(), cell.executionCount, metadata)
        }
        val text = NotebookDocument(target, cells, session.notebook.metadata.deepCopy(), 5).toJson()
        files.stat(target).whenComplete { _, missing ->
            if (missing == null) {
                if (attempt < 20) exportInteractive(session, path, attempt + 1) else post { status = "Export failed: too many notebooks named like ${target.substringAfterLast('/')}" }
                return@whenComplete
            }
            // writeAll flushes: the daemon keeps a write buffered until then (a bare write left 0 bytes).
            files.create(target, false)
                .thenCompose { repository.writeAll(target, text.toByteArray(), null) }
                .whenComplete { _, error ->
                    post {
                        if (error != null) {
                            status = "Export failed: ${error.cause?.message ?: error.message}"
                        } else {
                            afterFileSystemChange()
                            openPath(target)
                        }
                    }
                }
        }
    }

    // Plot viewer -------------------------------------------------------------------------------

    /** The plot viewer's notebook (or Interactive window) and which of its plots it shows. */
    data class PlotViewerState(
        val session: NotebookSession,
        val index: Int,
        val nativePlotly: Boolean,
        val imageOnlyIndex: Int? = null,
    )

    var plotViewer by mutableStateOf<PlotViewerState?>(null)
        private set

    fun openPlotViewer(session: NotebookSession, cell: NotebookCell, outputIndex: Int, imageOnly: Boolean) {
        val nativePlotly = !imageOnly || (settings.renderPlotly && settings.nativePlotly)
        val index = notebookPlots(session.notebook.cells, nativePlotly)
            .indexOfFirst { it.cellId == cell.id && it.outputIndex == outputIndex }
        if (index < 0) {
            status = "This output is not available in the plot viewer"
            return
        }
        plotViewer = PlotViewerState(session, index, nativePlotly, imageOnlyIndex = index.takeIf { imageOnly })
    }

    /** "Jupyter: Show Plot Viewer": the newest plot of the active notebook or Interactive window. */
    fun showPlotViewer() {
        val session = activeNotebook ?: activeInteractive ?: shownInteractive
        val nativePlotly = settings.renderPlotly && settings.nativePlotly
        val count = session?.let { notebookPlots(it.notebook.cells, nativePlotly).size } ?: 0
        if (session == null || count == 0) {
            status = "No plots in this notebook yet"
            return
        }
        plotViewer = PlotViewerState(session, count - 1, nativePlotly)
    }

    fun showPlot(index: Int) {
        plotViewer = plotViewer?.copy(index = index)
    }

    fun closePlotViewer() {
        plotViewer = null
    }

    /** Writes the plot beside the notebook as `name-plot-1.png` (the next free number), as VS Code's Save does. */
    fun savePlotToWorkspace(session: NotebookSession, plot: NotebookPlot, attempt: Int = 1) {
        val path = session.notebook.path.substringBefore(" · ")
        if (isDevicePath(path) || !files.isConnected(path)) {
            status = "Connect to the guest to save beside the notebook"
            return
        }
        val stem = if ('.' in path.substringAfterLast('/')) path.substringBeforeLast('.') else path
        val target = "$stem-plot-$attempt.${plot.extension}"
        files.stat(target).whenComplete { _, missing ->
            if (missing == null) {
                if (attempt < 200) savePlotToWorkspace(session, plot, attempt + 1) else post { status = "Save failed: too many plots named like ${target.substringAfterLast('/')}" }
                return@whenComplete
            }
            files.create(target, false)
                .thenCompose { repository.writeAll(target, plotBytes(plot), null) }
                .whenComplete { _, error ->
                    post {
                        if (error != null) {
                            status = "Save failed: ${error.cause?.message ?: error.message}"
                        } else {
                            afterFileSystemChange()
                            status = "Saved ${target.substringAfterLast('/')}"
                        }
                    }
                }
        }
    }

    /** A PNG of [plot] for other apps (an SVG drawn at twice its size; most apps don't take SVG). */
    private fun plotPng(plot: NotebookPlot): Pair<ByteArray, String> {
        if (plot.mime != SVG_MIME) return plotBytes(plot) to plot.mime
        val svg = com.caverock.androidsvg.SVG.getFromString(plot.data)
        val box = svg.documentViewBox
        val width = svg.documentWidth.takeIf { it > 0 } ?: box?.width()?.takeIf { it > 0 } ?: 640f
        val height = svg.documentHeight.takeIf { it > 0 } ?: box?.height()?.takeIf { it > 0 } ?: 480f
        if (box == null) svg.setDocumentViewBox(0f, 0f, width, height)
        // A set width and height draw at that size whatever the canvas; 100% fills the bitmap.
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        val scale = minOf(2f, 4096f / maxOf(width, height))
        val bitmap = android.graphics.Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        svg.renderToCanvas(android.graphics.Canvas(bitmap), android.graphics.RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()))
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray() to "image/png"
    }

    private fun plotName(plot: NotebookPlot, mime: String): String {
        val notebook = (plotViewer?.session?.notebook?.path ?: "plot").substringAfterLast('/').substringBefore(" · ").substringBeforeLast('.')
        return "$notebook-plot-${java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date())}" +
            if (mime == "image/jpeg") ".jpg" else ".png"
    }

    /** Pictures/NookraIDE on this device, where the gallery finds it. */
    fun savePlotToPictures(plot: NotebookPlot) {
        io.execute {
            val result = runCatching {
                val (bytes, mime) = plotPng(plot)
                val resolver = context.contentResolver
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, plotName(plot, mime))
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_PICTURES}/NookraIDE")
                }
                val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw java.io.IOException("Android refused to create the picture")
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw java.io.IOException("Could not write the picture")
            }
            post { status = result.fold({ "Saved to Pictures/NookraIDE" }, { "Save failed: ${it.message}" }) }
        }
    }

    /** The plot as a file other apps can read, through the app's FileProvider. */
    private fun sharedPlotUri(plot: NotebookPlot): Pair<android.net.Uri, String> {
        val (bytes, mime) = plotPng(plot)
        val folder = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        val file = java.io.File(folder, plotName(plot, mime))
        file.writeBytes(bytes)
        return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file) to mime
    }

    fun sharePlot(plot: NotebookPlot) {
        io.execute {
            val result = runCatching { sharedPlotUri(plot) }
            post {
                result.onSuccess { (uri, mime) ->
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        android.content.Intent.createChooser(send, "Share plot").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { status = "Share failed: ${it.message}" }
            }
        }
    }

    fun copyPlot(plot: NotebookPlot) {
        io.execute {
            val result = runCatching { sharedPlotUri(plot) }
            post {
                result.onSuccess { (uri, _) ->
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Plot", uri))
                    status = "Plot copied"
                }.onFailure { status = "Copy failed: ${it.message}" }
            }
        }
    }

    // Variables ---------------------------------------------------------------------------------

    /** The notebook the Variables view shows: the active one, else the last one looked at. */
    private var variablesNotebook: String? = null

    val variablesSession: NotebookSession?
        get() = (activeNotebook ?: activeInteractive)?.also { variablesNotebook = it.document.path } ?: variablesNotebook?.let(notebooks::get)

    private val variablesShown: Boolean
        get() = panelTab == PanelTab.Variables && (panelVisible || compactDestination == CompactDestination.Terminal)

    /** After a run, the view follows the kernel; a closed view asks nothing (it costs the kernel a moment). */
    private fun refreshVariablesIfShown(session: NotebookSession) {
        if (variablesShown && variablesSession === session) refreshVariables(session)
    }

    fun refreshVariables(session: NotebookSession? = variablesSession) {
        session ?: return
        if (!session.kernel.isStarted || session.kernelName == null) {
            session.variables = null
            session.variablesError = null
            return
        }
        if (session.variablesLoading) return
        session.variablesLoading = true
        session.kernel.variables().whenComplete { result, error ->
            post {
                session.variablesLoading = false
                session.variablesError = error?.let { it.cause?.message ?: it.message ?: "The kernel didn't answer" }
                if (error == null) session.variables = result
            }
        }
    }

    /** Opens the Variables view (the notebook toolbar's button, "Jupyter: Show Variables"). */
    fun showVariables() {
        panelVisible = true
        panelTab = PanelTab.Variables
        compactDestination = CompactDestination.Terminal
        refreshVariables()
    }

    /** A DataFrame, Series or array in the data viewer, [DATA_VIEWER_ROWS] rows a page. */
    fun openDataViewer(session: NotebookSession, variable: io.github.kinteshi.nookraide.notebook.KernelVariable) {
        dataViewerSession = session
        loadDataViewer(WorkbenchDialog.DataViewer(variable.name))
    }

    private var dataViewerSession: NotebookSession? = null
    private var dataViewerRequest = 0L

    /** Asks the kernel for [request]'s page (filter, sort, offset); the table shown stays until it comes. */
    fun loadDataViewer(request: WorkbenchDialog.DataViewer) {
        val session = dataViewerSession ?: activeNotebook ?: return
        val id = ++dataViewerRequest
        dialog = request.copy(loading = true, error = null)
        session.kernel.table(request.name, DATA_VIEWER_ROWS, request.offset, request.query.trim(), request.sort, request.ascending).whenComplete { table, error ->
            post {
                val shown = dialog as? WorkbenchDialog.DataViewer
                if (id != dataViewerRequest || shown?.name != request.name) return@post
                dialog = when {
                    error != null -> shown.copy(loading = false, error = error.cause?.message ?: error.message ?: "The kernel didn't answer")
                    table == null -> shown.copy(loading = false, error = "${request.name} can't be shown as a table")
                    else -> shown.copy(loading = false, table = table)
                }
            }
        }
    }

    /** The status bar says when the cell's last run finished, how, and how long it took. */
    fun describeCellRun(session: NotebookSession, cell: NotebookCell) {
        val run = cell.lastRun ?: return
        val number = session.notebook.cells.indexOf(cell) + 1
        val at = run.finishedAt?.let {
            " at " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it))
        }.orEmpty()
        val took = run.millis?.let { " in ${formatRunDuration(it)}" }.orEmpty()
        status = "Cell $number ${if (run.failed) "failed" else "finished"}$at$took"
    }

    fun setOutputsHidden(session: NotebookSession, cell: NotebookCell, hidden: Boolean) {
        cell.hideOutputs(hidden)
        session.notebook.dirty = true
        documentRevision++
    }

    fun copyOutputText(text: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Cell output", text))
        status = "Output copied"
    }

    fun clearOutput(session: NotebookSession, cell: NotebookCell, index: Int) {
        if (index !in cell.outputs.indices) return
        cell.outputs.removeAt(index)
        // Picked views follow their outputs down by one.
        val shifted = cell.outputPresentation.mapNotNull { (key, value) ->
            when {
                key < index -> key to value
                key > index -> key - 1 to value
                else -> null
            }
        }
        cell.outputPresentation.clear()
        cell.outputPresentation.putAll(shifted)
        session.notebook.dirty = true
        documentRevision++
    }

    fun clearCellOutputs(session: NotebookSession, cell: NotebookCell) {
        cell.outputs.clear()
        cell.outputPresentation.clear()
        session.notebook.dirty = true
        documentRevision++
    }

    fun runAllCells(session: NotebookSession) = session.notebook.cells.forEach { runCell(session, it) }

    fun interruptKernel(session: NotebookSession) {
        if (session.kernelName == null || !session.kernel.isStarted) {
            status = "No kernel is running"
            return
        }
        session.kernel.interrupt().whenComplete { _, error -> post { if (error != null) status = "Interrupt failed: ${error.message}" } }
    }

    fun restartKernel(session: NotebookSession) {
        if (session.kernelName == null || !session.kernel.isStarted) {
            status = "No kernel is running"
            return
        }
        session.kernelState = "Restarting…"
        session.kernel.restart().whenComplete { _, error ->
            post {
                session.kernelState = if (error == null) "Idle" else "Restart failed"
                if (error == null) {
                    session.notebook.cells.forEach { it.executionCount = null }
                    session.variables = null
                    refreshVariablesIfShown(session)
                }
            }
        }
    }

    fun clearAllOutputs(session: NotebookSession) {
        session.notebook.cells.forEach { cell ->
            cell.outputs.clear()
            cell.outputPresentation.clear()
            cell.executionCount = null
            // As VS Code: clearing outputs also clears the run marks and their saved timing.
            if (!cell.running && !cell.queued) cell.lastRun = null
            clearTiming(cell.metadata)
        }
        session.notebook.dirty = true
        documentRevision++
    }

    fun addCell(session: NotebookSession, after: NotebookCell?, type: CellType = CellType.Code) {
        val cell = NotebookCell.empty(type)
        val index = after?.let { session.notebook.cells.indexOf(it) + 1 } ?: session.notebook.cells.size
        session.notebook.cells.add(index.coerceIn(0, session.notebook.cells.size), cell)
        session.selectedCell = cell.id
        session.notebook.dirty = true
        documentRevision++
    }

    fun deleteCell(session: NotebookSession, cell: NotebookCell) {
        val index = session.notebook.cells.indexOf(cell)
        if (index < 0) return
        session.notebook.cells.remove(cell)
        val placeholder = if (session.notebook.cells.isEmpty()) NotebookCell.empty().also { session.notebook.cells.add(it) } else null
        session.selectedCell = session.notebook.cells.getOrNull(index.coerceAtMost(session.notebook.cells.lastIndex))?.id
        val deleted = DeletedCell(cell, index, placeholder?.id)
        session.deletedCells.addLast(deleted)
        while (session.deletedCells.size > DELETED_CELLS_KEPT) session.deletedCells.removeFirst()
        session.lastDeleted = deleted
        timer.schedule({ post { if (session.lastDeleted === deleted) session.lastDeleted = null } }, 10, TimeUnit.SECONDS)
        session.notebook.dirty = true
        documentRevision++
    }

    /** Puts the last deleted cell back where it was, with its source and outputs (VS Code's notebook undo). */
    fun undoDeleteCell(session: NotebookSession) {
        val deleted = session.deletedCells.removeLastOrNull()
        if (deleted == null) {
            status = "No deleted cell to restore"
            return
        }
        val cells = session.notebook.cells
        // The empty cell that stood in for the last one goes again if nothing was typed into it.
        cells.firstOrNull { it.id == deleted.placeholder }?.takeIf { it.source.isEmpty() && cells.size == 1 }?.let(cells::remove)
        cells.add(deleted.index.coerceIn(0, cells.size), deleted.cell)
        session.selectedCell = deleted.cell.id
        session.lastDeleted = null
        session.notebook.dirty = true
        documentRevision++
    }

    /** Selects and focuses the cell [delta] away from [cell]; false at either end of the notebook. */
    fun selectAdjacentCell(session: NotebookSession, cell: NotebookCell, delta: Int, goalX: Float? = null): Boolean {
        val cells = session.notebook.cells
        val target = cells.getOrNull(cells.indexOf(cell) + delta) ?: return false
        session.selectedCell = target.id
        session.caretAtEnd = delta < 0
        session.caretGoalX = goalX
        session.focusRequest++
        return true
    }

    fun moveCell(session: NotebookSession, cell: NotebookCell, delta: Int) {
        val cells = session.notebook.cells
        val index = cells.indexOf(cell)
        val target = index + delta
        if (index < 0 || target !in cells.indices) return
        cells.removeAt(index)
        cells.add(target, cell)
        session.notebook.dirty = true
        documentRevision++
    }

    /** Drag and drop: [cell] to position [target]. */
    fun moveCellTo(session: NotebookSession, cell: NotebookCell, target: Int) {
        val index = session.notebook.cells.indexOf(cell)
        if (index >= 0) moveCell(session, cell, target.coerceIn(session.notebook.cells.indices) - index)
    }

    /**
     * Code, Markdown or Raw (nbconvert's raw cells: text kept as is, never run or rendered). A cell
     * leaving Code drops its outputs and count when saved, as nbformat has them only on code cells.
     */
    fun setCellType(session: NotebookSession, cell: NotebookCell, type: CellType) {
        if (cell.type == type) return
        cell.type = type
        onCellEdited(session)
    }

    fun onCellEdited(session: NotebookSession) {
        session.notebook.dirty = true
        documentRevision++
        scheduleFindRefresh()
        // Keep a draft like text files do, so a restart (the tablet has rebooted mid-session)
        // doesn't lose unsaved cells.
        val path = session.document.path
        scheduleAutoSave(path)
        synchronized(scheduledDraftWrites) {
            scheduledDraftWrites.remove(path)?.cancel(false)
            scheduledDraftWrites[path] = timer.schedule(
                {
                    post {
                        if (notebooks[path] !== session || !session.notebook.dirty) return@post
                        session.widgets.writeSavedState(session.notebook)
                        session.document.updateText(session.notebook.toJson())
                        io.execute { repository.persistDraft(session.document) }
                    }
                    synchronized(scheduledDraftWrites) { scheduledDraftWrites.remove(path) }
                },
                500,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    // Copilot in notebooks ----------------------------------------------------------------------

    /** Notebook path → the text last sent to Copilot for its mirror document, and its version. */
    private val notebookMirrors = mutableMapOf<String, Pair<String, Long>>()
    private var scheduledCellRequest: ScheduledFuture<*>? = null

    private fun mirrorPath(notebookPath: String) = "$notebookPath.avf-copilot.py"

    /** Sends the notebook's cells to Copilot as one Python document; returns its line map and version. */
    private fun syncNotebookMirror(session: NotebookSession): Pair<NotebookMirror, Long> {
        val path = session.document.path
        val mirror = notebookMirror(session.notebook.cells)
        val previous = notebookMirrors[path]
        val version = when {
            previous == null -> 1L.also { copilot.language.didOpen(mirrorPath(path), "python", it, mirror.text) }
            previous.first != mirror.text -> (previous.second + 1).also { copilot.language.didChange(mirrorPath(path), it, mirror.text) }
            else -> previous.second
        }
        notebookMirrors[path] = mirror.text to version
        return mirror to version
    }

    private fun closeNotebookMirror(path: String) {
        if (notebookMirrors.remove(path) != null) copilot.language.didClose(mirrorPath(path))
        cellMirrors.remove(path)?.let { it.client.didClose(cellMirrorPath(path)) }
        // The notebook server goes once no notebook uses it.
        if (notebookServer.isStarted && notebooks.values.none { it.document.path != path && cellServer(it) === notebookServer }) {
            notebookServer.close()
            notebookServerPython = null
        }
    }

    // Language intelligence in notebook cells -----------------------------------------------------
    // The Python server (ty) sees a notebook as one file of its cells (magics as comments), as
    // Copilot does; its problems, hover and definitions are mapped back to the cells.

    /** A notebook's cells file as its server has it: the text, version, the cells' first lines, and which server. */
    private class CellMirror(val text: String, val version: Long, val mirror: NotebookMirror, val client: LanguageClient)

    /** Notebook path → its cells file. */
    private val cellMirrors = mutableMapOf<String, CellMirror>()

    /**
     * A second Python server for notebooks whose kernel runs another Python than the workspace's
     * interpreter, so imports resolve as the kernel sees them; one at a time ([notebookServerPython]).
     */
    private val notebookServer = LanguageClient(vfs).also(::bindLanguageClient)
    private var notebookServerPython: String? = null

    /** The server for [session]'s cells: the workspace's, or the notebook one for its kernel's Python. */
    private fun cellServer(session: NotebookSession): LanguageClient {
        val python = session.kernelPython?.takeIf { it.isNotBlank() && it != settings.pythonInterpreter }
        return if (python == null) languageClients.getValue("python") else notebookServer
    }
    private var scheduledCellMirrorSync: ScheduledFuture<*>? = null

    private fun cellMirrorPath(notebookPath: String) = "$notebookPath.avf-cells.py"

    private fun cellMirrorNotebook(uri: String): String? =
        notebooks.keys.firstOrNull { diagnosticUri(cellMirrorPath(it)) == uri }

    /** After typing (or cells added, moved, deleted): the server gets the cells again. */
    fun scheduleCellMirrorSync(session: NotebookSession, delayMs: Long = 400) {
        if (!settings.notebookLanguageServer) return
        scheduledCellMirrorSync?.cancel(false)
        scheduledCellMirrorSync = timer.schedule({ post { syncCellMirror(session) } }, delayMs, TimeUnit.MILLISECONDS)
    }

    /** Sends the cells to the Python server (starting it if needed); the mirror, or null while it starts. */
    private fun syncCellMirror(session: NotebookSession): NotebookMirror? {
        val path = session.document.path
        if (onDevice(path) || !settings.notebookLanguageServer || notebooks[path] !== session || !vfs.isConnected()) return null
        val client = cellServer(session)
        val python = if (client === notebookServer) session.kernelPython else null
        if (!client.isStarted || (python != null && python != notebookServerPython)) {
            startNotebookLanguageServer(session, client, python)
            return null
        }
        if (!client.isReady) return null
        // The kernel changed servers: the file moves from the old one.
        val previous = cellMirrors[path]?.takeIf { it.client === client }
        if (previous == null) cellMirrors.remove(path)?.let { it.client.didClose(cellMirrorPath(path)) }
        val mirror = notebookMirror(session.notebook.cells, forLanguageServer = true)
        val version = when {
            previous == null -> 1L.also { client.didOpen(cellMirrorPath(path), "python", it, mirror.text) }
            previous.text != mirror.text -> (previous.version + 1).also { client.didChange(cellMirrorPath(path), it, mirror.text) }
            else -> previous.version
        }
        cellMirrors[path] = CellMirror(mirror.text, version, mirror, client)
        return mirror
    }

    /** Starts [client] (the notebook server with [python]'s environment, else the workspace's Python server). */
    private fun startNotebookLanguageServer(session: NotebookSession, client: LanguageClient, python: String?) {
        val workspace = guestWorkspace ?: return
        if (python != null && client.isStarted) {
            // Another kernel's Python: the notebook server starts again with it; its files open again.
            cellMirrors.entries.removeAll { it.value.client === client }
            client.close()
        } else if (client.isStarted) {
            return
        }
        if (python != null) notebookServerPython = python
        val tool = languageServerTool("python")
        val env = if (tool == "ty") pythonEnvironmentVariables(python ?: settings.pythonInterpreter) else emptyList()
        client.start(workspace, tool, env, initializationOptions("python", tool)).whenComplete { _, error ->
            post {
                reportLanguageServer("python", error)
                if (error == null) {
                    if (client !== notebookServer) documents.filter { client in languageClientsFor(it.path) }.forEach(::notifyDocumentOpened)
                    syncCellMirror(session)
                }
            }
        }
    }

    /** The kernel's Python is known (it started): the cells move to the server that resolves imports like it. */
    private fun onKernelPython(session: NotebookSession, spec: String, python: String?) {
        if (python != null) {
            val known = kernelPythons()
            if (known.get(spec)?.asString != python) {
                known.addProperty(spec, python)
                preferences.edit().putString(KERNEL_PYTHONS_KEY, known.toString()).apply()
            }
        }
        if (session.kernelPython == python) return
        session.kernelPython = python
        session.cellProblems.clear()
        scheduleCellMirrorSync(session, delayMs = 0)
    }

    private fun showCellProblems(notebookPath: String, updates: List<LanguageDiagnostic>) {
        val session = notebooks[notebookPath] ?: return
        val mirror = cellMirrors[notebookPath]?.mirror ?: return
        val cells = session.notebook.cells
        val byCell = mutableMapOf<String, MutableList<CellProblem>>()
        updates.filterNot { isNotebookOnlyProblem(it.message) }.forEach { diagnostic ->
            val range = diagnostic.range.toLspRange() ?: return@forEach
            val cell = cells.lastOrNull { (mirror.startLines[it.id] ?: Int.MAX_VALUE) <= range.start.line } ?: return@forEach
            if (cell.type != CellType.Code) return@forEach
            val first = mirror.startLines[cell.id] ?: return@forEach
            val start = cellOffset(cell.source, range.start.line - first, range.start.character) ?: return@forEach
            val end = cellOffset(cell.source, range.end.line - first, range.end.character)?.coerceAtLeast(start) ?: cell.source.length
            val code = diagnostic.code?.takeIf { it.isJsonPrimitive }?.asString
            val origin = listOfNotNull(diagnostic.source, code?.let { "($it)" }).joinToString(separator = "")
            byCell.getOrPut(cell.id) { mutableListOf() } += CellProblem(cell.id, start, end, diagnostic.severity, diagnostic.message, origin)
        }
        session.cellProblems.clear()
        session.cellProblems.putAll(byCell.mapValues { (_, problems) -> problems.sortedBy { it.start } })
    }

    /** The mirror's position of [offset] in [cell], syncing first so the server has the text shown. */
    private fun cellMirrorPosition(session: NotebookSession, cell: NotebookCell, offset: Int): LspPosition? {
        val mirror = syncCellMirror(session) ?: return null
        val first = mirror.startLines[cell.id] ?: return null
        val (line, column) = cellPosition(cell.source, offset)
        return LspPosition(first + line, column)
    }

    /** The hover card at [offset] in [cell]: its problems, and the server's hover (a resting pointer or Ctrl+K Ctrl+I). */
    fun showCellHover(session: NotebookSession, cell: NotebookCell, offset: Int, fromPointer: Boolean) {
        if (cell.type != CellType.Code) return
        // On its way to the card, the pointer may rest on another word for a moment.
        if (fromPointer && cellHoverHovered) return
        keepCellHover()
        val problems = session.cellProblems[cell.id].orEmpty().filter { offset in it.start..maxOf(it.start, it.end) }
        val client = cellServer(session).takeIf { it.isReady && settings.notebookLanguageServer }
        val position = client?.let { cellMirrorPosition(session, cell, offset) }
        if (client == null || position == null) {
            if (problems.isNotEmpty()) {
                session.cellHover = CellHover(cell.id, offset, problems, null)
            } else if (!fromPointer) {
                status = "Language intelligence in cells needs the Python language server (Settings → Notebooks)"
            }
            return
        }
        val request = ++hoverRequest
        client.hover(cellMirrorPath(session.document.path), position).whenComplete { response, error ->
            post {
                if (request != hoverRequest) return@post
                val text = response?.takeIf { error == null && it.isJsonObject }?.asJsonObject?.get("contents")
                    ?.let(::hoverContents)?.takeIf { it.isNotBlank() }
                session.cellHover = if (text == null && problems.isEmpty()) null else CellHover(cell.id, offset, problems, text)
                if (text == null && problems.isEmpty() && !fromPointer) status = "No hover information"
            }
        }
    }

    fun hideCellHover(session: NotebookSession) {
        keepCellHover()
        cellHoverHovered = false
        hoverRequest++
        session.cellHover = null
    }

    /** The pointer is on the cell's hover card (it stays while it is). */
    private var cellHoverHovered = false
    private var scheduledCellHoverHide: ScheduledFuture<*>? = null

    /** The pointer is back on the card's word, or on the card: no hiding after all. */
    fun keepCellHover() {
        scheduledCellHoverHide?.cancel(false)
        scheduledCellHoverHide = null
    }

    /** The pointer left the card's word or cell: the card goes shortly after, unless it went onto the card. */
    fun scheduleCellHoverHide(session: NotebookSession) {
        // The card is a window of its own: the cell's Exit can arrive after the card's Enter.
        if (session.cellHover == null || cellHoverHovered || scheduledCellHoverHide != null) return
        val delay = settings.editorHoverHidingDelay.toLong()
        scheduledCellHoverHide = timer.schedule({
            post {
                scheduledCellHoverHide = null
                if (!cellHoverHovered) hideCellHover(session)
            }
        }, delay, TimeUnit.MILLISECONDS)
    }

    fun enterCellHover() {
        cellHoverHovered = true
        keepCellHover()
    }

    fun leaveCellHover(session: NotebookSession) {
        cellHoverHovered = false
        scheduleCellHoverHide(session)
    }

    /** F12 in a cell: the definition, in another cell (selected) or a file (opened). */
    fun goToCellDefinition(session: NotebookSession, cell: NotebookCell, offset: Int) {
        val client = cellServer(session).takeIf { it.isReady && settings.notebookLanguageServer }
        val position = client?.let { cellMirrorPosition(session, cell, offset) }
        if (client == null || position == null) {
            status = "Go to Definition in cells needs the Python language server (Settings → Notebooks)"
            return
        }
        val mirrorUri = diagnosticUri(cellMirrorPath(session.document.path))
        client.definition(cellMirrorPath(session.document.path), position).whenComplete { response, error ->
            post {
                val location = response?.takeIf { error == null }?.toLocations()?.firstOrNull()
                if (location == null) {
                    status = if (error != null) "Go to Definition failed: ${error.cause?.message ?: error.message}" else "No definition found"
                    return@post
                }
                if (location.uri != mirrorUri) {
                    navigateToLocation(location)
                    return@post
                }
                val mirror = cellMirrors[session.document.path]?.mirror ?: return@post
                val range = location.range.toLspRange() ?: return@post
                val target = session.notebook.cells.lastOrNull { (mirror.startLines[it.id] ?: Int.MAX_VALUE) <= range.start.line } ?: return@post
                val first = mirror.startLines[target.id] ?: return@post
                val at = cellOffset(target.source, range.start.line - first, range.start.character) ?: return@post
                revealCellOffset(session, target, at)
            }
        }
    }

    /** Selects [cell] with the caret at [offset] (a definition or a problem in it). */
    fun revealCellOffset(session: NotebookSession, cell: NotebookCell, offset: Int) {
        session.cellCaretRequest = cell.id to offset
        session.selectedCell = cell.id
    }

    /** Ctrl+K Ctrl+I and F12 in the selected cell, at its caret. */
    private fun selectedCodeCell(): Pair<NotebookSession, NotebookCell>? {
        val session = activeNotebook ?: return null
        val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell && it.type == CellType.Code } ?: return null
        return session to cell
    }

    /** Every cell edit or caret move: drop a suggestion that no longer fits and ask again after typing. */
    /** Ctrl+Space, or Tab after a name: asks the running kernel what could come next. */
    fun requestCellCompletion(session: NotebookSession, cell: NotebookCell, value: TextFieldValue) {
        if (session.kernelName == null || !session.kernel.isStarted) {
            status = "Start a kernel to get completions (run a cell or pick one)"
            return
        }
        val code = value.text
        val caret = value.selection.start
        session.kernel.complete(code, caret).whenComplete { result, error ->
            post {
                when {
                    error != null -> status = "Completion failed: ${error.cause?.message ?: error.message}"
                    cell.source != code -> Unit
                    result.matches.isEmpty() -> status = "No completions here"
                    else -> session.cellCompletion = CellCompletion(cell.id, result.start.coerceIn(0, caret), result.matches)
                }
            }
        }
    }

    /**
     * A cell's text or cursor changed. [scheduleCopilot] off for Aardink cells, which ask Copilot through the editor's
     * own inline completions ([cellInlineCompletions]) instead of the text field's timer.
     */
    fun onCellInput(session: NotebookSession, cell: NotebookCell, value: TextFieldValue, textChanged: Boolean, scheduleCopilot: Boolean = true) {
        session.cellCompletion?.let { completion ->
            if (completion.cellId != cell.id || completion.visibleItems(value) == null) session.cellCompletion = null
        }
        val shown = session.cellSuggestion
        if (shown != null && (shown.cellId != cell.id || !value.selection.collapsed ||
                cellGhostText(value.text, value.selection.start, shown) == null)
        ) {
            session.cellSuggestion = null
        }
        session.cellCaret = value.selection.start
        session.cellHover?.takeIf { it.cellId != cell.id || textChanged }?.let { session.cellHover = null }
        if (!textChanged) return
        scheduleCellMirrorSync(session)
        scheduledCellRequest?.cancel(false)
        if (!scheduleCopilot || onDevice(session.document.path) || !copilotEnabled || !settings.notebookCopilot || !copilot.language.isReady || cell.type != CellType.Code ||
            !value.selection.collapsed
        ) return
        val caret = value.selection.start
        val source = value.text
        scheduledCellRequest = timer.schedule(
            { post { requestCellSuggestion(session, cell, source, caret) } },
            settings.inlineSuggestDelayMs.toLong(),
            TimeUnit.MILLISECONDS,
        )
    }

    /** Copilot's suggestions at [caret] in an Aardink cell, in the cell's offsets (A20); null when Copilot can't ask. */
    internal fun cellInlineCompletions(session: NotebookSession, cell: NotebookCell, caret: Int): CompletableFuture<List<CellSuggestion>>? {
        if (onDevice(session.document.path) || !copilotEnabled || !settings.notebookCopilot || !copilot.language.isReady || cell.type != CellType.Code) return null
        if (notebooks[session.document.path] !== session) return null
        val (mirror, version) = syncNotebookMirror(session)
        val startLine = mirror.startLines[cell.id] ?: return null
        val (line, column) = cellPosition(cell.source, caret)
        copilotLog { "aardink cell request ${cell.id} $line:$column v$version" }
        return copilot.inlineCompletion(
            mirrorPath(session.document.path), version, LspPosition(startLine + line, column),
            settings.tabSize, settings.insertSpaces, invoked = false,
        ).thenApply { suggestions ->
            suggestions.filter { it.insertText.isNotBlank() }.mapNotNull { cellSuggestion(cell, startLine, it) }
                .also { shown -> shown.firstOrNull()?.let { post { copilot.didShow(it.source) } } }
        }
    }

    /** Ctrl+Space in a cell: the kernel's completions at its cursor (an Aardink cell's, or the text field's last caret). */
    private fun triggerCellSuggest() {
        val session = activeNotebook ?: return
        val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return
        if (cell.type != CellType.Code) return
        val state = session.cellEditors[cell.id]?.takeIf { settings.cellEditor == "aardink" }
        val value = if (state != null) {
            TextFieldValue(state.text, state.selection)
        } else {
            TextFieldValue(cell.source, androidx.compose.ui.text.TextRange(session.cellCaret.coerceIn(0, cell.source.length)))
        }
        requestCellCompletion(session, cell, value)
    }

    /** Line numbers on or off in the selected cell, against `notebook.lineNumbers` (G21; VS Code's L in command mode). */
    fun toggleCellLineNumbers() {
        val session = activeNotebook ?: return
        val cellId = session.selectedCell ?: return
        if (!session.cellLineNumbersToggled.remove(cellId)) session.cellLineNumbersToggled.add(cellId)
        if (settings.cellEditor != "aardink") status = "Line numbers in cells need the code editor (Settings > Notebooks > Cell editor)"
    }

    private fun requestCellSuggestion(session: NotebookSession, cell: NotebookCell, source: String, caret: Int) {
        if (onDevice(session.document.path) || cell.source != source || notebooks[session.document.path] !== session) return
        val (mirror, version) = syncNotebookMirror(session)
        val startLine = mirror.startLines[cell.id] ?: return
        val (line, column) = cellPosition(source, caret)
        copilotLog { "cell request ${cell.id} $line:$column v$version" }
        copilot.inlineCompletion(
            mirrorPath(session.document.path), version, LspPosition(startLine + line, column),
            settings.tabSize, settings.insertSpaces, invoked = false,
        ).whenComplete { suggestions, error ->
            post {
                val suggestion = suggestions?.firstOrNull { it.insertText.isNotBlank() }
                    ?.let { cellSuggestion(cell, startLine, it) }
                copilotLog { "cell reply ${suggestions?.size} mapped=${suggestion != null} current=${cell.source == source} error=${error?.message}" }
                if (suggestion != null && cell.source == source && session.selectedCell == cell.id &&
                    cellGhostText(source, caret, suggestion) != null
                ) {
                    session.cellSuggestion = suggestion
                    copilot.didShow(suggestion.source)
                }
            }
        }
    }

    /** Ctrl+Right with a suggestion showing in a notebook cell: accepts one word while leaving the suffix as ghost text. */
    fun acceptCellSuggestionWord(session: NotebookSession, cell: NotebookCell, value: TextFieldValue? = null): TextFieldValue? {
        val suggestion = session.cellSuggestion?.takeIf { it.cellId == cell.id } ?: return null
        val currentText = value?.text ?: cell.source
        val selection = value?.selection ?: androidx.compose.ui.text.TextRange(session.cellCaret.coerceIn(0, currentText.length))
        if (!selection.collapsed) return null
        val caret = selection.start.coerceIn(0, currentText.length)
        val ghost = cellGhostText(currentText, caret, suggestion) ?: return null
        val word = nextInlineCompletionWord(ghost)
        if (word.isEmpty()) return null
        if (word.length >= ghost.length) {
            val accepted = acceptCellSuggestion(session, cell, TextFieldValue(currentText, selection)) ?: return null
            if (value == null) {
                cell.source = accepted.text
                onCellEdited(session)
                session.cellCaret = accepted.selection.start
                session.cellCaretRequest = cell.id to accepted.selection.start
            }
            return accepted
        }
        val nextText = currentText.substring(0, caret) + word + currentText.substring(caret)
        val nextCaret = caret + word.length
        session.cellSuggestion = suggestion.copy(end = (suggestion.end + word.length).coerceAtLeast(nextCaret))
        session.cellCaret = nextCaret
        if (value == null) {
            cell.source = nextText
            onCellEdited(session)
            session.cellCaretRequest = cell.id to nextCaret
        }
        return TextFieldValue(nextText, androidx.compose.ui.text.TextRange(nextCaret))
    }

    /** Accepts the next word of visible inline ghost text (`Ctrl+Right`); false when none is active. */
    fun acceptInlineSuggestionWord(): Boolean {
        if (focusArea == FocusArea.Notebook) {
            val session = activeNotebook ?: return false
            val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell && it.type == CellType.Code }
                ?: return false
            session.cellEditors[cell.id]?.takeIf { settings.cellEditor == "aardink" }?.let { state ->
                return acceptAardinkInlineCompletionWord(state)
            }
            return acceptCellSuggestionWord(session, cell) != null
        }
        val surface = editorSurface as? AardinkEditorSurface ?: return false
        return surface.acceptInlineCompletionWord()
    }

    /** Tab with a suggestion showing: the cell text with it applied, caret after it. */
    fun acceptCellSuggestion(session: NotebookSession, cell: NotebookCell, value: TextFieldValue): TextFieldValue? {
        val suggestion = session.cellSuggestion?.takeIf { it.cellId == cell.id } ?: return null
        if (cellGhostText(value.text, value.selection.start, suggestion) == null) return null
        session.cellSuggestion = null
        val end = suggestion.end.coerceIn(suggestion.start, value.text.length)
        val text = value.text.substring(0, suggestion.start) + suggestion.text + value.text.substring(end)
        copilot.accepted(suggestion.source)
        return TextFieldValue(text, TextRange(suggestion.start + suggestion.text.length))
    }

    /** `adb shell setprop log.tag.AVFLSP DEBUG` logs documents opened in language servers and their diagnostics. */
    private inline fun lspLog(message: () -> String) {
        if (android.util.Log.isLoggable("AVFLSP", android.util.Log.DEBUG)) android.util.Log.d("AVFLSP", message())
    }

    /** `adb shell setprop log.tag.AVFCOP DEBUG` logs inline suggestion requests and replies. */
    private inline fun copilotLog(message: () -> String) {
        if (android.util.Log.isLoggable("AVFCOP", android.util.Log.DEBUG)) android.util.Log.d("AVFCOP", message())
    }

    private fun selectNextCell(session: NotebookSession, cell: NotebookCell, insertIfLast: Boolean) {
        val cells = session.notebook.cells
        val index = cells.indexOf(cell)
        if (index == cells.lastIndex && insertIfLast) addCell(session, cell) else {
            session.selectedCell = cells.getOrNull(index + 1)?.id ?: cell.id
        }
    }

    fun saveNotebook(session: NotebookSession) {
        if (session.document.path in deletedFiles) {
            restoreDeletedFile(session.document) { saveNotebook(session) }
            return
        }
        session.widgets.writeSavedState(session.notebook)
        session.document.updateText(session.notebook.toJson())
        status = "Saving ${session.document.path}"
        repository.save(session.document).whenComplete { result, error ->
            post {
                when {
                    error != null -> status = "Save failed: ${error.cause?.message ?: error.message}"
                    result is SaveResult.Saved -> {
                        session.notebook.dirty = false
                        status = "Saved ${session.document.path}"
                        closeIfPendingAfterSave(session.document.path)
                    }
                    result is SaveResult.QueuedOffline -> {
                        status = "Saved locally; queued until guest reconnects"
                        closeIfPendingAfterSave(session.document.path)
                    }
                    result is SaveResult.Conflict -> {
                        dialog = WorkbenchDialog.Conflict(session.document)
                        status = "Save conflict: remote notebook changed"
                    }
                }
                documentRevision++
            }
        }
    }

    // Asset packs and themes ------------------------------------------------------------------

    // Language packs (syntax colours on demand) -------------------------------------------------

    /** Bumped when a grammar arrives or goes, so open editors are made again with it. */
    var grammarRevision by mutableIntStateOf(0)
        private set
    /** Packs being downloaded, by id. */
    val languagePackDownloads = mutableStateListOf<String>()
    /** File types the user said "Not now" to in this session. */
    private val languagePacksPostponed = mutableStateListOf<String>()
    private var languagePacksDeclined by mutableStateOf(preferences.getStringSet(LANGUAGES_DECLINED_KEY, emptySet()).orEmpty())
    var onboardingDone by mutableStateOf(preferences.getBoolean(ONBOARDING_DONE_KEY, false))
        private set

    fun completeOnboarding() {
        if (onboardingDone) return
        onboardingDone = true
        preferences.edit().putBoolean(ONBOARDING_DONE_KEY, true).apply()
    }

    private val packsDirectory: File get() = File(context.filesDir, "asset-packs")

    /** Whether Aardink's built-in languages or some TextMate grammar (Python's bundled one, or an installed pack) colour [path]. */
    fun hasGrammar(path: String): Boolean {
        if (AardinkSyntax.hasBuiltInLanguage(path)) return true
        val name = path.substringAfterLast('/')
        return name.substringAfterLast('.', "").lowercase() in setOf("py", "pyi") || AssetPackGrammarLoader.scopeNameFor(name) != null
    }

    /**
     * The pack the editor offers for the active file: a text file with no grammar whose type a
     * VS Code built-in extension colours, unless the user turned the offer down
     * (`avf.languages.download`: ask, always, never).
     */
    val languagePackOffer: LanguagePack?
        get() {
            grammarRevision
            val document = activeDocument?.takeUnless { it.binary || activeNotebook != null } ?: return null
            if (settings.languageDownloads != LanguageDownloads.Ask || hasGrammar(document.path)) return null
            val pack = languagePackFor(document.path.substringAfterLast('/')) ?: return null
            return pack.takeUnless { it.id in languagePacksPostponed || it.id in languagePacksDeclined }
        }

    /** With `always`, a file without colours fetches its pack as soon as it opens. */
    private fun fetchLanguagePackIfWanted(path: String) {
        if (settings.languageDownloads != LanguageDownloads.Always || hasGrammar(path)) return
        languagePackFor(path.substringAfterLast('/'))?.let(::installLanguagePack)
    }

    fun postponeLanguagePack(pack: LanguagePack) {
        languagePacksPostponed += pack.id
    }

    fun declineLanguagePack(pack: LanguagePack) {
        languagePacksDeclined = languagePacksDeclined + pack.id
        preferences.edit().putStringSet(LANGUAGES_DECLINED_KEY, languagePacksDeclined).apply()
        status = "${pack.languageName} files stay without colours; Settings → Languages can fetch them later"
    }

    /** Downloads [pack] from Open VSX, checks its pinned SHA-256, installs it, and colours open tabs. */
    fun installLanguagePack(pack: LanguagePack) {
        if (pack.id in languagePackDownloads) return
        languagePackDownloads += pack.id
        status = "Downloading ${pack.languageName} colours from Open VSX…"
        io.execute {
            val result = runCatching {
                val directory = File(packsDirectory, pack.id)
                if (!directory.isDirectory) {
                    val request = okhttp3.Request.Builder().url(pack.downloadUrl).build()
                    val bytes = languagePackHttp.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("Open VSX answered ${response.code}")
                        val body = response.body ?: throw IOException("Open VSX sent nothing")
                        if (body.contentLength() > MAX_LANGUAGE_PACK_BYTES) throw IOException("The pack is larger than expected")
                        body.byteStream().use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(16 * 1024)
                            while (output.size() <= MAX_LANGUAGE_PACK_BYTES) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                    }
                    if (bytes.size > MAX_LANGUAGE_PACK_BYTES) throw IOException("The pack is larger than expected")
                    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                    if (digest != pack.sha256) throw IOException("The download doesn't match the checksum Nookra IDE expects")
                    AssetPackInstaller(packsDirectory).install(bytes.inputStream())
                }
                AssetPackGrammarLoader.loadPack(directory)
            }
            post {
                languagePackDownloads -= pack.id
                result.onSuccess {
                    grammarRevision++
                    status = "${pack.languageName} files are coloured now"
                }.onFailure { error ->
                    status = "Couldn't get ${pack.languageName} colours: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    /** The language packs on this device (downloaded or imported .vsix files with grammars), for Settings. */
    fun installedLanguagePacks(): List<Pair<String, String>> {
        grammarRevision
        return packsDirectory.listFiles()?.filter { File(it, "extension/package.json").isFile }?.mapNotNull { directory ->
            val known = LANGUAGE_PACKS.firstOrNull { it.id == directory.name }
            val manifest = runCatching { JsonParser.parseString(File(directory, "extension/package.json").readText()).asJsonObject }.getOrNull()
            if (manifest?.getAsJsonObject("contributes")?.has("grammars") != true) return@mapNotNull null
            directory.name to (known?.languageName ?: manifest.get("displayName")?.asString?.takeUnless { it.startsWith("%") } ?: directory.name)
        }.orEmpty().sortedBy { it.second.lowercase() }
    }

    fun removeLanguagePack(id: String) {
        AssetPackGrammarLoader.forgetPack(id)
        File(packsDirectory, id).deleteRecursively()
        grammarRevision++
        status = "Removed $id; its files open without colours"
    }

    fun installAssetPack(uri: Uri, mode: String) {
        status = "Installing asset pack…"
        io.execute {
            try {
                val importer = VsCodeThemeImporter()
                val installed: InstalledAssetPack?
                val theme: ImportedTheme?
                if (mode == "theme") {
                    val json = context.contentResolver.openInputStream(uri)?.use { it.readUtf8Limited(MAX_IMPORTED_THEME_BYTES) }
                        ?: throw IOException("Could not open the selected theme")
                    theme = importer.importJson(json, uri.lastPathSegment ?: "Imported Theme")
                    installed = null
                } else {
                    installed = context.contentResolver.openInputStream(uri)?.use { input ->
                        AssetPackInstaller(File(context.filesDir, "asset-packs")).install(input)
                    } ?: throw IOException("Could not open the selected asset pack")
                    AssetPackGrammarLoader.loadPack(installed.directory)
                    theme = installed.themes.firstOrNull()?.let { contribution ->
                        importer.import(
                            File(installed.directory, "extension/${contribution.path.removePrefix("./")}"),
                            File(installed.directory, "extension"),
                        )
                    }
                }
                theme?.semanticTokenColors?.values?.forEach(::parseThemeColor)
                val iconThemes = installed?.let { pack -> FileIconTheme.installed(assetPacksDirectory).filter { it.pack == pack.id } }.orEmpty()
                post {
                    if (theme != null) {
                        saveImportedTheme(context, theme)
                        editorThemeRevision++
                        status = if (installed == null) "Applied syntax theme ${theme.name}" else {
                            "Installed ${installed.displayName} and applied syntax theme ${theme.name}"
                        }
                    } else if (installed == null || iconThemes.isEmpty()) {
                        status = "Installed ${installed?.displayName ?: "asset pack"}; no theme contribution was found"
                    }
                    // A pack with file icons: use them, as VS Code offers right after installing one.
                    iconThemes.firstOrNull()?.let { choice ->
                        refreshIconThemeChoices()
                        updateSetting(WorkbenchSettings.ICON_THEME, choice.id)
                        status = "Installed ${installed?.displayName}: file icons ${choice.label}"
                    }
                }
            } catch (error: Exception) {
                post { status = "Asset pack import failed: ${error.message ?: error.javaClass.simpleName}" }
            }
        }
    }

    fun clearImportedTheme() {
        clearSavedImportedTheme(context)
        editorThemeRevision++
        status = "Syntax colours follow the app theme again"
    }

    /** Bumped when the syntax theme changes so open editors re-apply their colour scheme. */
    var editorThemeRevision by mutableIntStateOf(0)
        private set

    // Keyboard shortcuts --------------------------------------------------------------------------

    /** Every command's bindings now: the user's rules over the defaults (several when a command has more than one). */
    val effectiveCommands: List<EditorCommand> get() = applyKeybindings(EditorCommands.all, keybindingRules)

    /** The first key [commandId] answers to, for menus and the palette; empty when it has none. */
    fun keybindingFor(commandId: String): String =
        effectiveCommands.firstOrNull { it.id == commandId && it.keybinding.isNotEmpty() }?.keybinding.orEmpty()

    /** Whether the user changed [commandId]'s binding (Keyboard Shortcuts marks it and offers Reset). */
    fun keybindingChanged(commandId: String): Boolean = keybindingRules.any { it.commandId == commandId }

    private fun applyKeybindingRules(rules: List<KeybindingRule>, text: String = formatKeybindings(rules)): Boolean {
        if (!preferences.edit().putString(KEYBINDINGS_KEY, text).commit()) {
            status = "Keyboard shortcuts could not be saved"
            return false
        }
        keybindingRules = rules
        editorDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.editor, rules))
        cellEditorDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.interactive + EditorCommands.editor, rules))
        globalDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.global, rules))
        notebookDispatcher = notebookDispatcherFor(rules)
        terminalDispatcher = EditorKeybindingDispatcher(applyKeybindings(EditorCommands.terminal + EditorCommands.global, rules))
        return true
    }

    /** Keys recorded for [WorkbenchDialog.RecordKeybinding]: one stroke, or two for a chord. */
    var recordedKeys by mutableStateOf(emptyList<KeyStroke>())
        private set

    fun beginRecordingKeybinding(commandId: String) {
        recordedKeys = emptyList()
        dialog = WorkbenchDialog.RecordKeybinding(commandId)
    }

    /**
     * A key pressed while Keyboard Shortcuts records (the dialog's own window gets it, so the
     * IME never does): modifiers alone wait, Enter saves, Escape cancels, a third stroke starts over.
     */
    fun recordKey(event: AndroidKeyEvent): Boolean {
        val recording = dialog as? WorkbenchDialog.RecordKeybinding ?: return false
        if (event.action != AndroidKeyEvent.ACTION_DOWN) return true
        if (AndroidKeyEvent.isModifierKey(event.keyCode)) return true
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isShiftPressed
        if (plain && event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE) {
            dialog = WorkbenchDialog.Keybindings
            return true
        }
        if (plain && event.keyCode == AndroidKeyEvent.KEYCODE_ENTER) {
            if (recordedKeys.isNotEmpty()) saveRecordedKeybinding(recording.commandId)
            return true
        }
        val stroke = editorKeyStroke(event.keyCode, event.isCtrlPressed, event.isShiftPressed, event.isAltPressed, allowUnmodified = true)
            ?: return true
        recordedKeys = if (recordedKeys.size >= 2) listOf(stroke) else recordedKeys + stroke
        return true
    }

    /** Other commands the recorded keys already run, shown under them in the recorder. */
    fun recordedKeyConflicts(commandId: String): List<String> {
        val keys = recordedKeys.joinToString(" ") { it.label() }
        if (keys.isEmpty()) return emptyList()
        val strokes = keys.split(' ').map(KeyStroke::parse)
        return effectiveCommands.filter { it.id != commandId && it.keybinding.isNotEmpty() && it.keybinding.split(' ').map(KeyStroke::parse) == strokes }
            .map { it.title }.distinct()
    }

    fun saveRecordedKeybinding(commandId: String) {
        val keys = recordedKeys.joinToString(" ") { it.label() }.ifEmpty { return }
        if (applyKeybindingRules(rebind(keybindingRules, commandId, keys))) {
            status = "${commandTitle(commandId)}: $keys"
            dialog = WorkbenchDialog.Keybindings
        }
    }

    fun removeKeybinding(commandId: String) {
        if (applyKeybindingRules(rebind(keybindingRules, commandId, null))) {
            status = "${commandTitle(commandId)} has no shortcut now"
            dialog = WorkbenchDialog.Keybindings
        }
    }

    fun resetKeybinding(commandId: String) {
        if (applyKeybindingRules(resetKeybinding(keybindingRules, commandId))) {
            status = "${commandTitle(commandId)} uses its default shortcut again"
            dialog = WorkbenchDialog.Keybindings
        }
    }

    private fun commandTitle(commandId: String) = EditorCommands.all.firstOrNull { it.id == commandId }?.title ?: commandId

    /** Preferences: Open Keyboard Shortcuts (JSON): the rules as VS Code writes them. */
    fun openKeybindingsJson() {
        settingsDraft = preferences.getString(KEYBINDINGS_KEY, null)?.takeIf(String::isNotBlank) ?: KEYBINDINGS_TEMPLATE
        dialog = WorkbenchDialog.KeybindingsJson
    }

    fun saveKeybindingsJson() {
        val parsed = try {
            parseKeybindings(settingsDraft)
        } catch (error: RuntimeException) {
            status = "keybindings.json: ${error.message}"
            return
        }
        // The text is kept as typed (comments too); rules that can't apply are only reported.
        if (!applyKeybindingRules(parsed.rules, settingsDraft)) return
        dialog = null
        status = if (parsed.problems.isEmpty()) "Keyboard shortcuts saved" else {
            "Keyboard shortcuts saved; skipped ${parsed.problems.size}: ${parsed.problems.joinToString("; ")}"
        }
    }

    // Quick Open --------------------------------------------------------------------------------

    /** Opens Quick Open in the mode [prefix] picks (`>` commands, `@` symbols, `#` workspace symbols, `:` line). */
    fun openQuickOpen(prefix: String = "") {
        quickOpenFilter = prefix
        workspaceSymbols = emptyList()
        cancelQuickOpenFileSearch()
        dialog = WorkbenchDialog.QuickOpen
    }

    private fun quickOpenExcludeGlobs(): List<String> =
        (skippedDirectories.filter { !it.startsWith('.') } + settings.filesExclude)
            .filter { it.isNotEmpty() && !it.startsWith('!') && '\u0000' !in it }
            .distinct()

    fun cancelQuickOpenFileSearch() {
        scheduledFindFiles?.cancel(false)
        scheduledFindFiles = null
        activeFindFiles?.let(vfs::cancelSearch)
        activeFindFiles = null
        findFilesGeneration++
        quickOpenRemoteSearching = false
        remoteQuickOpenQuery = ""
        remoteQuickOpenFiles = emptyList()
        quickOpenFilesCache = null
    }

    fun searchQuickOpenFiles(rawQuery: String) {
        val root = workspaceRoot
        val mode = quickOpenMode(rawQuery)
        val text = rawQuery.removePrefix(mode.prefix)
        if (root == null || mode != QuickOpenMode.Files || !canSearchAllFilesRemotely || text.isBlank()) {
            cancelQuickOpenFileSearch()
            return
        }
        if (text == remoteQuickOpenQuery && (quickOpenRemoteSearching || remoteQuickOpenFiles.isNotEmpty())) {
            return
        }
        scheduledFindFiles?.cancel(false)
        activeFindFiles?.let(vfs::cancelSearch)
        activeFindFiles = null
        val generation = ++findFilesGeneration
        remoteQuickOpenQuery = text
        remoteQuickOpenFiles = emptyList()
        quickOpenFilesCache = null
        quickOpenRemoteSearching = true
        scheduledFindFiles = timer.schedule(
            {
                post {
                    if (generation != findFilesGeneration || !canSearchAllFilesRemotely) return@post
                    val currentRoot = workspaceRoot ?: return@post
                    val requestId = vfs.findFiles(currentRoot, text, quickOpenExcludeGlobs(), maxResults = 200) { event ->
                        post {
                            if (generation != findFilesGeneration) return@post
                            when (event) {
                                is SearchEvent.FilesFound -> {
                                    activeFindFiles = null
                                    quickOpenRemoteSearching = false
                                    remoteQuickOpenFiles = event.paths.map { path ->
                                        FileEntry(
                                            name = path.substringAfterLast('/'),
                                            path = path,
                                            isDirectory = false,
                                            size = 0L,
                                            modifiedTs = 0L,
                                        )
                                    }
                                    quickOpenFilesCache = null
                                }
                                is SearchEvent.Done, is SearchEvent.Error -> {
                                    activeFindFiles = null
                                    quickOpenRemoteSearching = false
                                }
                                is SearchEvent.Match -> Unit
                            }
                        }
                    }
                    activeFindFiles = requestId
                    if (requestId == null) quickOpenRemoteSearching = false
                }
            },
            120,
            TimeUnit.MILLISECONDS,
        )
    }

    /** `workspace/symbol` matches for Quick Open's `#`, from every running server that offers them. */
    var workspaceSymbols by mutableStateOf(emptyList<QuickOpenItem.Symbol>())
        private set
    var workspaceSymbolsSearching by mutableStateOf(false)
        private set
    private var scheduledSymbolSearch: java.util.concurrent.ScheduledFuture<*>? = null
    private var symbolSearchGeneration = 0

    private fun workspaceSymbolClients(): List<LanguageClient> =
        languageClients.values.filter { it.isReady && it.supportsWorkspaceSymbols }

    fun searchWorkspaceSymbols(query: String) {
        scheduledSymbolSearch?.cancel(false)
        val generation = ++symbolSearchGeneration
        val clients = workspaceSymbolClients()
        if (query.isBlank() || clients.isEmpty()) {
            workspaceSymbols = emptyList()
            workspaceSymbolsSearching = false
            return
        }
        workspaceSymbolsSearching = true
        scheduledSymbolSearch = timer.schedule(
            {
                val requests = clients.map { client -> client.workspaceSymbols(query.trim()).exceptionally { null } }
                CompletableFuture.allOf(*requests.toTypedArray()).whenComplete { _, _ ->
                    val root = workspaceRoot.orEmpty().trimEnd('/')
                    val items = requests.flatMap { request ->
                        workspaceSymbolItems(request.getNow(null)) { path -> path.removePrefix("$root/") }
                    }.distinctBy { Triple(it.name, it.location.uri, it.detail) }
                    post {
                        if (generation != symbolSearchGeneration) return@post
                        workspaceSymbols = rankSymbols(items, query).take(200)
                        workspaceSymbolsSearching = false
                    }
                }
            },
            200,
            TimeUnit.MILLISECONDS,
        )
    }

    /** What Quick Open lists for [query] in its current mode. */
    fun quickOpenItems(query: String): List<QuickOpenItem> {
        val mode = quickOpenMode(query)
        val text = query.removePrefix(mode.prefix)
        return when (mode) {
            QuickOpenMode.Files -> {
                val root = workspaceRoot.orEmpty().trimEnd('/')
                val index = quickOpenIndex
                val remoteActive = canSearchAllFilesRemotely &&
                    text.isNotBlank() &&
                    remoteQuickOpenQuery == text &&
                    remoteQuickOpenFiles.isNotEmpty()
                quickOpenFilesCache?.takeIf { it.first == text && it.second === index }?.third
                    ?: run {
                        val matches = if (remoteActive) {
                            val localMatches = index.filter { fuzzyMatch(text, it.path.removePrefix(root)) }
                            (remoteQuickOpenFiles + localMatches)
                                .filter { !isExcluded(it.path) }
                                .distinctBy { it.path }
                                .sortedWith(compareBy<FileEntry>({ matchRank(text, it.name) }, { it.path.removePrefix(root).length }, { it.path }))
                        } else {
                            index
                                .filter { fuzzyMatch(text, it.path.removePrefix(root)) }
                                .sortedBy { matchRank(text, it.name) }
                        }
                        matches.take(200).map(QuickOpenItem::File)
                    }.also { quickOpenFilesCache = Triple(text, index, it) }
            }
            QuickOpenMode.Commands -> EditorCommands.all.distinctBy { it.id }
                .filter { fuzzyMatch(text.trim(), it.title) || it.id.contains(text.trim(), true) }
                .sortedBy { matchRank(text, it.title) }
                .map { QuickOpenItem.Command(it, keybindingFor(it.id)) }
            QuickOpenMode.EditorSymbols -> {
                val document = activeDocument
                when {
                    document == null || activeNotebook != null -> listOf(QuickOpenItem.Message("Open a text file to go to its symbols"))
                    languageClientFor(document.path)?.isReady != true ->
                        listOf(QuickOpenItem.Message("No language server for ${document.path.substringAfterLast('/')}; symbols come from Python and TypeScript servers"))
                    else -> editorSymbolItems(outlineSymbols, diagnosticUri(document.path), text)
                        .ifEmpty { listOf(QuickOpenItem.Message("No matching symbols")) }
                }
            }
            QuickOpenMode.WorkspaceSymbols -> when {
                workspaceSymbolClients().isEmpty() ->
                    listOf(QuickOpenItem.Message("Open a Python or TypeScript file first: its language server finds the workspace's symbols"))
                text.isBlank() -> listOf(QuickOpenItem.Message("Type the name of a class, function or variable"))
                workspaceSymbols.isEmpty() -> listOf(QuickOpenItem.Message(if (workspaceSymbolsSearching) "Searching…" else "No matching symbols"))
                else -> workspaceSymbols
            }
            QuickOpenMode.Line -> {
                val surface = editorSurface
                if (surface == null || activeDocument == null || activeNotebook != null) {
                    listOf(QuickOpenItem.Message("Open a text file to go to a line"))
                } else {
                    listOf(lineItem(text, surface.lineCount, (cursorPosition?.line ?: 0) + 1))
                }
            }
            QuickOpenMode.Help -> QuickOpenMode.entries.filter { it != QuickOpenMode.Help }.map(QuickOpenItem::Prefix)
        }
    }

    fun pickQuickOpen(item: QuickOpenItem) {
        when (item) {
            is QuickOpenItem.Message -> return
            is QuickOpenItem.Prefix -> {
                quickOpenFilter = item.mode.prefix
                return
            }
            else -> Unit
        }
        dialog = null
        when (item) {
            is QuickOpenItem.File -> if (quickOpenAttachesToChat) attachFileToChat(item.entry.path) else openPath(item.entry.path)
            is QuickOpenItem.Command -> runCommand(item.command.id)
            is QuickOpenItem.Symbol -> navigateToLocation(item.location)
            is QuickOpenItem.Line -> editorSurface?.let { surface ->
                val line = (item.line - 1).coerceIn(0, surface.lineCount - 1)
                // Past the line's end the cursor goes to its end, as in VS Code.
                val length = activeDocument?.text?.lineSequence()?.elementAtOrNull(line)?.length ?: 0
                surface.moveCursor(LspPosition(line, ((item.column ?: 1) - 1).coerceIn(0, length)))
            }
            else -> Unit
        }
        quickOpenAttachesToChat = false
    }

    // Commands and keys -------------------------------------------------------------------------

    /**
     * Handles a hardware key press. Both the root composable and the code editor call this, so a
     * key seen twice (same down time and key code) is consumed but not run again.
     */
    /**
     * Window-level entry point (see [KeyRouter]): runs before the IME and regardless of which view
     * has focus. In the code editor, plain Tab/Enter/Escape stay with the editor (completion
     * popup, inline suggestions); in a terminal, unbound Ctrl+letter goes to the shell as a
     * control byte so an IME can't swallow Ctrl+C.
     */
    fun routeHardwareKey(event: AndroidKeyEvent): Boolean {
        // Quick Open's window takes a moment to get focus; what's typed by then goes in its box, not the editor or terminal.
        if (dialog == WorkbenchDialog.QuickOpen && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            val character = event.unicodeChar
            if (character >= 32 && character != 127) {
                if (event.action == AndroidKeyEvent.ACTION_DOWN) quickOpenFilter += character.toChar()
                return true
            }
        }
        if (dialog != null) return false
        if (event.action == AndroidKeyEvent.ACTION_UP) return consumedKeyDowns.remove(event.keyCode)
        if (event.action != AndroidKeyEvent.ACTION_DOWN) return false
        // Our suggestion list in the Aardink editor takes its keys first (arrows, Enter, Tab, Escape),
        // before Tab, Enter and Escape are left to the editor below.
        if (focusArea == FocusArea.Editor && (editorSurface as? AardinkEditorSurface)?.suggestions?.handleKey(event) == true) {
            consumedKeyDowns += event.keyCode
            return true
        }
        // The workbench's cards over the editor close with Escape, as in VS Code: the peek, the hover card, then
        // parameter hints (Copilot's next edit just below).
        if (focusArea == FocusArea.Editor && editorSurface is AardinkEditorSurface && nextEdit == null &&
            event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE && !event.isCtrlPressed && !event.isAltPressed && !event.isShiftPressed &&
            (peek != null || hoverCard != null || signatureHint != null)
        ) {
            when {
                peek != null -> closePeek()
                hoverCard != null -> hideHoverCard()
                else -> closeParameterHints()
            }
            consumedKeyDowns += event.keyCode
            return true
        }
        // Copilot's next edit: Tab goes to it or accepts it, Escape dismisses it. Ghost text Aardink shows at the same
        // time is accepted or dismissed first.
        if (focusArea == FocusArea.Editor && nextEdit != null && editorSurface is AardinkEditorSurface &&
            !event.isCtrlPressed && !event.isAltPressed && !event.isShiftPressed &&
            (event.keyCode == AndroidKeyEvent.KEYCODE_TAB || event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE)
        ) {
            runCommand(if (event.keyCode == AndroidKeyEvent.KEYCODE_TAB) "editor.action.inlineSuggest.commit" else "editor.action.inlineSuggest.hide")
            consumedKeyDowns += event.keyCode
            return true
        }
        val modified = event.isCtrlPressed || event.isAltPressed
        if (focusArea == FocusArea.Editor && !modified &&
            event.keyCode in setOf(AndroidKeyEvent.KEYCODE_TAB, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_ESCAPE)
        ) {
            return false
        }
        val handled = backspaceToTabStop(event) || handleKeyDown(event) || sendTerminalControlKey(event) || typePairKey(event)
        if (handled) consumedKeyDowns += event.keyCode
        return handled
    }

    /**
     * Pairs on a hardware keyboard in the Aardink editor (closing, stepping over, surrounding), and `else:` moving back a
     * level as it's typed, before the input method sees the key.
     */
    private fun typePairKey(event: AndroidKeyEvent): Boolean {
        if (focusArea != FocusArea.Editor || event.isCtrlPressed || event.isAltPressed) return false
        val typed = event.unicodeChar.takeIf { it > 0 }?.toChar() ?: return false
        val surface = editorSurface as? AardinkEditorSurface ?: return false
        return surface.typePairKey(typed) || surface.typeOutdentKey(typed)
    }

    /** Backspace in the Aardink editor: a pair auto-closing made goes whole, leading spaces back a tab stop; before the input method. */
    private fun backspaceToTabStop(event: AndroidKeyEvent): Boolean {
        if (focusArea != FocusArea.Editor || event.keyCode != AndroidKeyEvent.KEYCODE_DEL || event.isCtrlPressed || event.isAltPressed || event.isShiftPressed) return false
        return (editorSurface as? AardinkEditorSurface)?.backspace() == true
    }

    /** Enter and the moving keys in the Aardink editor skip the input method (see [KeyRouter.bypassesIme]). */
    fun bypassesIme(event: AndroidKeyEvent): Boolean =
        (focusArea == FocusArea.Editor || focusArea == FocusArea.Notebook && settings.cellEditor == "aardink") && dialog == null &&
            event.keyCode in IME_BYPASS_KEYS

    private fun sendTerminalControlKey(event: AndroidKeyEvent): Boolean {
        if (focusArea != FocusArea.Terminal || !event.isCtrlPressed || event.isAltPressed || event.isShiftPressed) return false
        val code = when (event.keyCode) {
            in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z -> event.keyCode - AndroidKeyEvent.KEYCODE_A + 1
            AndroidKeyEvent.KEYCODE_LEFT_BRACKET -> 27
            AndroidKeyEvent.KEYCODE_BACKSLASH -> 28
            AndroidKeyEvent.KEYCODE_RIGHT_BRACKET -> 29
            else -> return false
        }
        val terminal = terminals.firstOrNull { it.id == activeTerminalId && !it.exited } ?: return false
        if (event.repeatCount == 0 || code != 3) vfs.ptyInput(terminal.id, byteArrayOf(code.toByte()))
        return true
    }

    fun handleKeyDown(event: AndroidKeyEvent): Boolean {
        if (event.action != AndroidKeyEvent.ACTION_DOWN) return false
        val identity = event.downTime to event.keyCode
        if (identity == lastHandledKey) return true
        activeNotebook?.takeIf { it.cellHover != null && focusArea == FocusArea.Notebook && event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE && event.hasNoModifiers() }?.let { session ->
            lastHandledKey = identity
            hideCellHover(session)
            return true
        }
        if (peek != null && focusArea == FocusArea.Editor && event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE && event.hasNoModifiers()) {
            lastHandledKey = identity
            closePeek()
            return true
        }
        if (hoverCard != null && focusArea == FocusArea.Editor && event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE && event.hasNoModifiers()) {
            lastHandledKey = identity
            hideHoverCard()
            return true
        }
        // Escape in the editor closes the find widget first, as in VS Code.
        if (findVisible && focusArea in setOf(FocusArea.Editor, FocusArea.Notebook) && event.keyCode == AndroidKeyEvent.KEYCODE_ESCAPE && event.hasNoModifiers()) {
            lastHandledKey = identity
            closeFind()
            return true
        }
        val dispatcher = when {
            focusArea == FocusArea.Editor -> if (activePythonCells().isNotEmpty()) cellEditorDispatcher else editorDispatcher
            activeNotebook != null && focusArea in setOf(FocusArea.Notebook, FocusArea.Other) -> notebookDispatcher
            focusArea == FocusArea.Terminal -> terminalDispatcher
            else -> globalDispatcher
        }
        val stroke = editorKeyStroke(
            event.keyCode,
            event.isCtrlPressed,
            event.isShiftPressed,
            event.isAltPressed,
            dispatcher.isAwaitingChord,
        ) ?: return false
        if (stroke.key == "TAB" && !stroke.ctrl && !stroke.alt && focusArea != FocusArea.Editor) return false
        val command = dispatcher.dispatch(stroke)
        if (command == null) {
            if (dispatcher.isAwaitingChord) lastHandledKey = identity
            return dispatcher.isAwaitingChord
        }
        if (command == "editor.action.inlineSuggest.acceptNextWord") {
            if (!acceptInlineSuggestionWord()) return false
            lastHandledKey = identity
            return true
        }
        lastHandledKey = identity
        runCommand(command)
        return true
    }

    fun runCommand(commandId: String) {
        val surface = editorSurface
        when (commandId) {
            "workbench.action.files.save" -> saveActiveDocument()
            "workbench.action.files.openFolder", "workbench.action.openRecent" -> showOpenFolder()
            "workbench.action.files.newUntitledFile" -> newUntitledFile()
            "workbench.action.files.saveAs" -> beginSaveAs()
            "workbench.action.debug.start" -> startOrContinueDebugging()
            "workbench.action.debug.stop" -> stopDebugging()
            "workbench.action.debug.restart" -> restartDebugging()
            "workbench.action.debug.pause" -> pauseDebugging()
            "workbench.action.debug.stepOver" -> debugStep("next")
            "workbench.action.debug.stepInto" -> debugStep("stepIn")
            "workbench.action.debug.stepOut" -> debugStep("stepOut")
            "editor.debug.action.toggleBreakpoint" -> toggleBreakpoint()
            "editor.debug.action.conditionalBreakpoint" -> editBreakpoint(focus = BreakpointField.Condition)
            "editor.debug.action.addLogPoint" -> editBreakpoint(focus = BreakpointField.LogMessage)
            "editor.debug.action.editBreakpoint" -> editBreakpoint()
            "editor.debug.action.selectionToWatch" -> addSelectionToWatch()
            "debug.addConfiguration", "workbench.action.debug.configure" -> openLaunchJson()
            "workbench.action.debug.selectandstart" -> {
                panelVisible = true
                panelTab = PanelTab.Debug
                status = "Pick a configuration in the Debug panel, then Start (F5)"
            }
            "python.setInterpreter" -> chooseInterpreter()
            "python.analysis.restartLanguageServer" -> restartServerCommand("python")
            "ruff.restart" -> restartServerCommand("python-format")
            "typescript.restartTsServer" -> restartServerCommand("typescript")
            "go.languageserver.restart" -> restartServerCommand(OtherLanguageServer.Go.id)
            "clangd.restart" -> restartServerCommand(OtherLanguageServer.C.id)
            "rust-analyzer.restartServer" -> restartServerCommand(OtherLanguageServer.Rust.id)
            // The app's former name's ids, which keybindings.json files may still use, run the same commands.
            "nookra.resetPaneSizes", "quirecode.resetPaneSizes", "materialcode.resetPaneSizes" -> resetPaneSizes()
            "nookra.welcomeTour", "quirecode.welcomeTour" -> dialog = WorkbenchDialog.OnboardingTour
            "nookra.copyDiagnostics", "quirecode.copyDiagnostics" -> copyDiagnostics()
            "nookra.shareSelection", "quirecode.shareSelection" -> shareText(focusedSelection())
            "nookra.shareActiveFile", "quirecode.shareActiveFile" -> shareActiveFile()
            "nookra.saveActiveFileToDevice", "quirecode.saveActiveFileToDevice" -> activePath?.takeIf(::isGuestPath)?.let { beginSaveToDevice(listOf(it)) }
                ?: run { status = "Only the guest's files can be saved to the device from here" }
            "nookra.importFiles", "quirecode.importFiles" -> beginImportFiles()
            "nookra.openDeviceFolder", "quirecode.openDeviceFolder" -> beginOpenDeviceFolder()
            "nookra.keepWorkspaceOffline", "quirecode.keepWorkspaceOffline" -> guestWorkspace?.let(::keepOffline) ?: run { status = "Open a guest folder to keep it offline" }
            "nookra.stopKeepingWorkspaceOffline", "quirecode.stopKeepingWorkspaceOffline" -> guestWorkspace?.let(::stopKeepingOffline)
            "nookra.importFolder", "quirecode.importFolder" -> beginImportFolder()
            "notebook.cell.toggleLineNumbers" -> toggleCellLineNumbers()
            "notebook.cell.triggerSuggest" -> triggerCellSuggest()
            "notebook.toggleLineNumbers" -> updateSetting(WorkbenchSettings.NOTEBOOK_LINE_NUMBERS, if (settings.notebookLineNumbers) "off" else "on")
            "nookra.restartLanguageServers", "quirecode.restartLanguageServers", "materialcode.restartLanguageServers" -> activePath?.let { path ->
                val languages = languageClientsFor(path).mapNotNull { client -> languageClients.entries.firstOrNull { it.value === client }?.key }
                if (languages.isEmpty()) status = "No language server works on ${path.substringAfterLast('/')}"
                languages.forEach(::restartServerCommand)
            }
            "workbench.view.scm" -> {
                sidebar = if (sidebar == SidebarView.SourceControl) null else SidebarView.SourceControl
                if (sidebar == SidebarView.SourceControl) refreshGitStatus()
            }
            "git.refresh" -> refreshGitStatus()
            "git.commit" -> commit()
            "git.checkout" -> showBranches()
            "git.pull" -> gitPull()
            "git.push" -> gitPush()
            "git.sync" -> gitSync()
            "git.fetch" -> gitFetch()
            "git.clone" -> dialog = WorkbenchDialog.GitClone
            "git.init" -> gitInit()
            "workbench.view.search" -> if (sidebar == SidebarView.Search && focusArea == FocusArea.Other) sidebar = null else showSearch()
            "explorer.newFile" -> beginNewEntry(folder = false)
            "explorer.newFolder" -> beginNewEntry(folder = true)
            "renameFile" -> beginRenameEntry()
            "deleteFile" -> beginDeleteEntry()
            "workbench.action.files.openFile", "workbench.action.quickOpen" -> openQuickOpen()
            "workbench.action.showCommands" -> openQuickOpen(">")
            "workbench.action.gotoSymbol" -> openQuickOpen("@")
            "workbench.action.showAllSymbols" -> openQuickOpen("#")
            "outline.focus" -> toggleSidebar(SidebarView.Outline)
            "workbench.action.closeActiveEditor" -> activePath?.let(::requestCloseDocument)
            "workbench.action.closeOtherEditors" -> activePath?.let(::closeOtherTabs)
            "workbench.action.closeAllEditors" -> closeAllTabs()
            "workbench.action.keepEditor" -> activePath?.let(::keepTab)
            "workbench.action.pinEditor" -> activePath?.let { if (it in pinnedTabs) unpinTab(it) else pinTab(it) }
            "workbench.action.unpinEditor" -> activePath?.let(::unpinTab)
            "workbench.action.reopenClosedEditor" -> closedDocuments.removeLastOrNull()?.let { document ->
                if (document.path.endsWith(".ipynb")) openPath(document.path) else {
                    documents.add(document)
                    selectDocument(document.path)
                    notifyDocumentOpened(document)
                }
            }
            "workbench.action.quickSwitchEditor", "workbench.action.nextEditor" -> cycleEditor(1)
            "workbench.action.previousEditor" -> cycleEditor(-1)
            "workbench.action.toggleSidebarVisibility" -> sidebar = if (sidebar == null) SidebarView.Explorer else null
            "workbench.action.togglePanel" -> panelVisible = !panelShown
            "workbench.view.explorer" -> toggleSidebar(SidebarView.Explorer)
            "workbench.actions.view.problems" -> {
                panelVisible = true
                panelTab = PanelTab.Problems
            }
            "workbench.action.output.toggleOutput" -> {
                panelVisible = !(panelShown && panelTab == PanelTab.Output)
                panelTab = PanelTab.Output
            }
            "avf.guest.showResources" -> dialog = WorkbenchDialog.GuestResources
            "workbench.action.terminal.toggleTerminal" -> toggleTerminal()
            "workbench.action.terminal.new" -> newTerminal()
            "workbench.action.chat.open" -> {
                chatVisible = !chatVisible
                if (chatVisible) compactDestination = CompactDestination.Chat
            }
            "workbench.action.openSettings" -> settingsVisible = true
            "workbench.action.openSettingsJson" -> openSettingsJson()
            "workbench.action.openGlobalKeybindings" -> {
                commandFilter = ""
                dialog = WorkbenchDialog.Keybindings
            }
            "workbench.action.openGlobalKeybindingsFile" -> openKeybindingsJson()
            "jupyter.showVariables" -> showVariables()
            "workbench.action.terminal.focusFind" -> showTerminalFind()
            "workbench.action.terminal.split" -> splitTerminal()
            "workbench.action.terminal.unsplit" -> unsplitTerminal()
            "workbench.action.terminal.rename" -> activeTerminal?.let { dialog = WorkbenchDialog.TerminalRename(it.id, it.title) }
            "workbench.action.terminal.newWithProfile" -> {
                commandFilter = ""
                dialog = WorkbenchDialog.TerminalProfiles
            }
            "workbench.action.terminal.copyLastCommandOutput" -> activeTerminal?.let { session ->
                val last = terminalCommands(session).lastOrNull { it.endLine != null }
                if (last == null) status = "No finished command in this terminal (shell integration marks them)"
                else copyTerminalText(session.textLog.output(last), "Copied the output of ${last.command.ifBlank { "the last command" }}")
            }
            "workbench.action.terminal.scrollToPreviousCommand" -> scrollToTerminalCommand(previous = true)
            "workbench.action.terminal.scrollToNextCommand" -> scrollToTerminalCommand(previous = false)
            "workbench.action.terminal.openDetectedLink" -> showTerminalLinks()
            "merge-conflict.accept.current", "merge-conflict.accept.incoming", "merge-conflict.accept.both" -> {
                val line = cursorPosition?.line ?: 0
                val conflict = activeConflicts().firstOrNull { line in it.start..it.end }
                val choice = when (commandId) {
                    "merge-conflict.accept.current" -> ConflictChoice.Current
                    "merge-conflict.accept.incoming" -> ConflictChoice.Incoming
                    else -> ConflictChoice.Both
                }
                if (conflict == null) status = "Put the cursor in a conflict first" else resolveConflict(conflict, choice)
            }
            "merge-conflict.accept.all-current" -> resolveAllConflicts(ConflictChoice.Current)
            "merge-conflict.accept.all-incoming" -> resolveAllConflicts(ConflictChoice.Incoming)
            "merge-conflict.next" -> goToConflict(forward = true)
            "merge-conflict.previous" -> goToConflict(forward = false)
            "ports.focus" -> {
                panelVisible = true
                panelTab = PanelTab.Ports
                compactDestination = CompactDestination.Terminal
            }
            "workbench.action.debug.run" -> runActiveFile()
            "editor.action.fontZoomIn" -> zoomEditorOrImage(1)
            "editor.action.fontZoomOut" -> zoomEditorOrImage(-1)
            "workbench.action.connect" -> openConnect()
            "undo" -> surface?.undo()
            "redo" -> surface?.redo()
            "editor.action.clipboardCopyAction" -> copySelection(false)
            "editor.action.clipboardCutAction" -> copySelection(true)
            "editor.action.clipboardPasteAction" -> pasteClipboard()
            "editor.action.selectAll" -> surface?.selectAll()
            "editor.action.indentLines" -> surface?.let { indentOrInsertTab(it, indentation().tabSize, indentation().insertSpaces) }
            "editor.action.outdentLines" -> surface?.outdentSelection(indentation().tabSize)
            "editor.action.indentUsingSpaces", "editor.action.indentUsingTabs", "changeEditorIndentation" ->
                if (activeDocument != null && activeNotebook == null) dialog = WorkbenchDialog.IndentationPicker
            "editor.action.detectIndentation" -> redetectIndentation()
            "editor.action.indentationToSpaces" -> convertIndentationTo(Indentation(true, indentation().tabSize))
            "editor.action.indentationToTabs" -> convertIndentationTo(Indentation(false, indentation().tabSize))
            "editor.action.commentLine" -> toggleLineComment()
            "editor.action.blockComment" -> toggleBlockComment()
            "editor.action.marker.next" -> goToProblem(forward = true)
            "editor.action.marker.prev" -> goToProblem(forward = false)
            "cursorUndo" -> undoCursorMove()
            "editor.action.moveLinesUpAction",
            "editor.action.moveLinesDownAction",
            "editor.action.copyLinesUpAction",
            "editor.action.copyLinesDownAction",
            "editor.action.deleteLines",
            "editor.action.insertLineAfter",
            "editor.action.insertLineBefore",
            -> activeDocument?.let { document ->
                if (surface != null && editCurrentLine(document, surface, commandId)) onDocumentEdited(document)
            }
            "actions.find" -> showFind(replace = false)
            "editor.action.startFindReplaceAction" -> showFind(replace = true)
            "editor.action.nextMatchFindAction" -> findNext(forward = true)
            "editor.action.previousMatchFindAction" -> findNext(forward = false)
            "closeFindWidget" -> closeFind()
            "editor.action.replaceAll" -> if (findVisible) replaceAll()
            "editor.action.replaceOne" -> if (findVisible) replaceOne()
            "toggleFindInSelection" -> if (findVisible) toggleFindInSelection()
            "workbench.action.gotoLine" -> openQuickOpen(":")
            "editor.action.formatDocument" -> formatActiveDocument()
            "editor.action.formatSelection" -> formatSelection()
            "editor.fold", "editor.unfold", "editor.toggleFold", "editor.foldAll", "editor.unfoldAll" ->
                if (surface?.runFoldCommand(commandId) != true) {
                    status = if (!settings.folding) "Folding is off in Settings" else if (settings.wordWrap) "Folding needs word wrap off" else "Nothing to fold here"
                }
            "editor.action.smartSelect.expand" -> expandSelection()
            "editor.action.smartSelect.shrink" -> shrinkSelection()
            "editor.action.joinLines", "editor.action.transposeLetters", "editor.action.sortLinesAscending",
            "editor.action.sortLinesDescending", "editor.action.removeDuplicateLines", "editor.action.trimTrailingWhitespace",
            in CASE_COMMANDS.keys,
            -> runTextTransform(commandId)
            "editor.action.goToDefinition" -> goToDefinition()
            "editor.action.peekDefinition" -> goToLocations(LocationKind.Definition, peek = true)
            "editor.action.goToTypeDefinition" -> goToLocations(LocationKind.TypeDefinition, peek = false)
            "editor.action.peekTypeDefinition" -> goToLocations(LocationKind.TypeDefinition, peek = true)
            "editor.action.goToImplementation" -> goToLocations(LocationKind.Implementation, peek = false)
            "editor.action.peekImplementation" -> goToLocations(LocationKind.Implementation, peek = true)
            "editor.action.revealDeclaration" -> goToLocations(LocationKind.Declaration, peek = false)
            "editor.action.peekDeclaration" -> goToLocations(LocationKind.Declaration, peek = true)
            "editor.action.goToReferences" -> goToLocations(LocationKind.References, peek = true)
            "references-view.findReferences" -> findReferences()
            "editor.showCallHierarchy", "editor.showIncomingCalls" -> showCallHierarchy(incoming = true)
            "editor.showOutgoingCalls" -> showCallHierarchy(incoming = false)
            "closeReferenceSearch" -> closePeek()
            "editor.action.rename" -> beginRename()
            "editor.action.triggerSuggest" -> if (focusArea == FocusArea.Notebook) triggerCellSuggest() else surface?.triggerSuggest()
            "editor.action.triggerParameterHints" -> activePath?.let { requestSignature(it, trigger = null, invoked = true) }
            "closeParameterHints" -> closeParameterHints()
            // Aardink's own hover only when the workbench's card can't be placed over it.
            "editor.action.showHover" -> if (aardinkGeometry() != null || aardinkState()?.execute(AardinkCommand.ShowHover) != true) showHover()
            "editor.action.insertSnippet" -> showInsertSnippet()
            "git.viewFileHistory" -> showFileHistory()
            "git.blame.toggleEditorDecoration" -> toggleBlame()
            "git.stash" -> stashChanges(includeUntracked = false)
            "git.stashIncludeUntracked" -> stashChanges(includeUntracked = true)
            "git.stashPopLatest" -> popLatestStash()
            "git.stashes" -> showStashes()
            "workbench.action.openSnippets" -> configureWorkspaceSnippets()
            "notebook.cell.showHover" -> selectedCodeCell()?.let { (session, cell) -> showCellHover(session, cell, session.cellCaret, fromPointer = false) }
            "notebook.cell.goToDefinition" -> selectedCodeCell()?.let { (session, cell) -> goToCellDefinition(session, cell, session.cellCaret) }
            "editor.action.quickFix" -> showCodeActions()
            "editor.action.inlineSuggest.trigger" -> when {
                !copilotEnabled || !copilot.language.isReady -> status = "Copilot is not ready; run GitHub Copilot: Sign In"
                else -> aardinkState()?.execute(AardinkCommand.CycleInlineCompletion(forward = true))
            }
            "editor.action.inlineSuggest.commit" -> if (aardinkState()?.execute(AardinkCommand.AcceptInlineCompletion) != true) jumpOrAcceptNextEdit()
            "editor.action.inlineSuggest.acceptNextWord" -> acceptInlineSuggestionWord()
            "editor.action.inlineSuggest.hide" -> if (aardinkState()?.execute(AardinkCommand.DismissInlineCompletion) != true) clearNextEdit()
            "editor.action.inlineSuggest.acceptNextEdit" -> acceptNextEdit()
            "editor.action.inlineSuggest.triggerNextEdit" -> requestNextEdit(invoked = true)
            "github.copilot.signIn" -> beginCopilotSignIn()
            "github.copilot.signOut" -> signOutCopilot()
            "github.copilot.toggleInlineSuggestions" -> {
                enableCopilot(!copilotEnabled)
                status = if (copilotEnabled) "Copilot inline suggestions on" else "Copilot inline suggestions off"
            }
            "github.copilot.chat.signIn" -> signInGitHubInTerminal()
            "github.copilot.chat.signInCli" -> signInChatInTerminal()
            "avf.chat.selectCopilot" -> selectChatAgent(ChatAgentKind.Copilot)
            "avf.chat.selectClaudeCode" -> selectChatAgent(ChatAgentKind.ClaudeCode)
            "avf.chat.selectAntigravity", "avf.chat.selectGemini" -> selectChatAgent(ChatAgentKind.Antigravity)
            "avf.chat.signIn" -> signInChatAgent()
            "markdown.showPreview" -> toggleMarkdownPreview(MarkdownPreviewMode.Only)
            "markdown.showPreviewToSide" -> toggleMarkdownPreview(MarkdownPreviewMode.Side)
            "workbench.action.files.openLocalFile" -> pickLocalFile?.invoke()
            "github.signIn" -> signInGitHubInTerminal()
            "github.copilot.chat.attachFile" -> attachFileToChat()
            "github.copilot.chat.attachSelection" -> attachSelectionToChat()
            "notebook.cell.executeAndSelectBelow", "notebook.cell.execute", "notebook.cell.executeAndInsertBelow" ->
                activeNotebook?.let { session ->
                    val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return@let
                    when (commandId) {
                        "notebook.cell.executeAndSelectBelow" -> runCell(session, cell, advance = true)
                        "notebook.cell.execute" -> runCell(session, cell)
                        else -> {
                            runCell(session, cell)
                            addCell(session, cell)
                        }
                    }
                }
            "notebook.cell.insertCodeCellBelow" -> activeNotebook?.let { session ->
                addCell(session, session.notebook.cells.firstOrNull { it.id == session.selectedCell })
            }
            "notebook.cell.moveUp", "notebook.cell.moveDown", "notebook.cell.delete" -> activeNotebook?.let { session ->
                val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return@let
                when (commandId) {
                    "notebook.cell.delete" -> deleteCell(session, cell)
                    else -> {
                        moveCell(session, cell, if (commandId == "notebook.cell.moveDown") 1 else -1)
                        session.focusRequest++
                    }
                }
            }
            "notebook.cell.changeToCode", "notebook.cell.changeToMarkdown", "notebook.cell.changeToRaw" -> activeNotebook?.let { session ->
                val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return@let
                setCellType(session, cell, when (commandId) {
                    "notebook.cell.changeToCode" -> CellType.Code
                    "notebook.cell.changeToMarkdown" -> CellType.Markdown
                    else -> CellType.Raw
                })
            }
            "notebook.undoDeleteCell" -> activeNotebook?.let(::undoDeleteCell)
            "notebook.outline" -> sidebar = SidebarView.Outline
            "notebook.focusPreviousEditor", "notebook.focusNextEditor" -> activeNotebook?.let { session ->
                val cell = session.notebook.cells.firstOrNull { it.id == session.selectedCell } ?: return@let
                selectAdjacentCell(session, cell, if (commandId == "notebook.focusNextEditor") 1 else -1)
            }
            "jupyter.runcurrentcell" -> runPythonCells(CellRange.Current)
            "jupyter.runcurrentcelladvance" -> runPythonCells(CellRange.Current, advance = true)
            "jupyter.runallcells" -> runPythonCells(CellRange.All)
            "jupyter.runallcellsabove" -> runPythonCells(CellRange.Above)
            "jupyter.runcurrentcellandallbelow" -> runPythonCells(CellRange.CurrentAndBelow)
            "jupyter.execSelectionInteractive" -> runSelectionInteractive()
            "jupyter.createnewinteractive" -> showInteractive()
            "jupyter.showPlotViewer" -> showPlotViewer()
            "jupyter.selectKernel" -> activeNotebook?.let(::chooseKernel)
            "jupyter.runAll" -> activeNotebook?.let(::runAllCells)
            "jupyter.restartKernel" -> activeNotebook?.let(::restartKernel)
            "jupyter.interruptKernel" -> activeNotebook?.let(::interruptKernel)
            "editor.action.jumpToBracket" -> {
                val matched = activeDocument?.let { document -> surface?.let { jumpToMatchingBracket(document, it) } } ?: false
                if (!matched) status = "No matching bracket"
            }
            "editor.action.selectHighlights" -> if (aardinkState()?.execute(AardinkCommand.SelectAllOccurrences) != true) status = "Select All Occurrences needs the editor"
            "editor.action.addSelectionToNextFindMatch",
            "editor.action.insertCursorAbove",
            "editor.action.insertCursorBelow",
            -> status = "${EditorCommands.all.firstOrNull { it.id == commandId }?.title ?: commandId} is not available yet"
            "editor.action.toggleWordWrap" -> updateSetting(WorkbenchSettings.WORD_WRAP, if (settings.wordWrap) "off" else "on")
            else -> status = "${EditorCommands.all.firstOrNull { it.id == commandId }?.title ?: commandId} is not available yet"
        }
    }

    private fun toggleSidebar(view: SidebarView) {
        sidebar = if (sidebar == view) null else view
    }

    private fun cycleEditor(delta: Int) {
        if (documents.size < 2) return
        val index = documents.indexOfFirst { it.path == activePath }.coerceAtLeast(0)
        selectDocument(documents[(index + delta).mod(documents.size)].path)
    }
}
