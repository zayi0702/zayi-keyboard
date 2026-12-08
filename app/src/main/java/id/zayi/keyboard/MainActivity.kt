package id.zayi.keyboard

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ButtonDefaults as BtnDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.zayi.keyboard.data.DictionarySync
import id.zayi.keyboard.data.KbLang
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.KbTheme
import id.zayi.keyboard.data.KeyShape
import id.zayi.keyboard.data.SuggestionShape
import id.zayi.keyboard.data.ToolbarStyle
import id.zayi.keyboard.data.Store
import id.zayi.keyboard.data.UpdateChecker
import id.zayi.keyboard.data.UpdateInfo
import id.zayi.keyboard.data.parseChangelog
import id.zayi.keyboard.data.updateBadgeVersion
import id.zayi.keyboard.data.updateButtonLabel
import id.zayi.keyboard.data.updateCheckDue
import id.zayi.keyboard.ui.House
import id.zayi.keyboard.ui.ZayiTheme
import kotlinx.coroutines.launch

private const val REPO = "zayi0702/zayi-keyboard"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZayiTheme { SettingsScreen() } }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(House.Surface)
            .border(1.dp, House.Border, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = House.Text,
            style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun ToggleRow(
    label: String,
    help: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = House.Text,
                style = MaterialTheme.typography.bodyLarge)
            Text(help, style = MaterialTheme.typography.bodyMedium,
                color = House.Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = House.OnAccent,
                checkedTrackColor = House.AccentFill,
                uncheckedThumbColor = House.Text,
                uncheckedTrackColor = House.Card,
                uncheckedBorderColor = House.Border))
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) House.AccentFill else House.Card)
            .border(1.dp, House.Border, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(label, color = if (selected) House.OnAccent else House.Text,
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(store.mode) }
    var splitVariant by remember {
        mutableStateOf(store.splitVariant)
    }
    var language by remember { mutableStateOf(store.language) }
    var numberRow by remember { mutableStateOf(store.numberRow) }
    var haptics by remember { mutableStateOf(store.haptics) }
    var keyPreview by remember { mutableStateOf(store.keyPreview) }
    var keySound by remember { mutableStateOf(store.keySound) }
    var glide by remember { mutableStateOf(store.glide) }
    var learn by remember { mutableStateOf(store.learn) }
    var autocorrect by remember { mutableStateOf(store.autocorrect) }
    var suggestions by remember { mutableStateOf(store.suggestions) }
    var keyScale by remember { mutableStateOf(store.keyScale) }
    var theme by remember { mutableStateOf(store.theme) }
    var keyShape by remember { mutableStateOf(store.keyShape) }
    var suggestionShape by remember {
        mutableStateOf(store.suggestionShape) }
    var toolbarStyle by remember {
        mutableStateOf(store.toolbarStyle) }
    var keyBorders by remember { mutableStateOf(store.keyBorders) }
    var fontScale by remember { mutableStateOf(store.fontScale) }
    var installing by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf("") }
    var syncOn by remember { mutableStateOf(store.syncEnabled) }
    var syncUser by remember { mutableStateOf(store.syncUsername) }
    var syncPass by remember { mutableStateOf("") }
    var syncStatus by remember { mutableStateOf("") }
    var syncBusy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var wordsVersion by remember { mutableStateOf(0) }
    val dict = remember(wordsVersion) { store.loadDictionary() }
    val learned = remember(wordsVersion) {
        dict.words.entries.sortedByDescending { it.value }
    }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadPct by remember { mutableStateOf<Int?>(null) }
    var downloadedVersion by remember { mutableStateOf<String?>(null) }
    var showChangelog by remember { mutableStateOf(false) }
    val badge = updateBadgeVersion(
        store.savedUpdateVersion, BuildConfig.VERSION_NAME)

    fun checkUpdate(manual: Boolean) {
        if (checking) return
        checking = true
        updateError = ""
        scope.launch {
            try {
                val info = UpdateChecker(context).check(REPO)
                store.lastUpdateCheckMs = System.currentTimeMillis()
                if (info != null) {
                    updateInfo = info
                    store.savedUpdateVersion = info.version
                    status = "Update ${info.version} is ready."
                } else if (manual) {
                    status = "You are on the newest version."
                }
                downloadedVersion = UpdateChecker(context)
                    .downloadedUpdate(info?.version)?.version
            } catch (e: Exception) {
                updateError = e.message ?: "Update check failed."
                if (manual) status = updateError
            } finally {
                checking = false
            }
        }
    }

    // Reader parity: quiet check at launch when due, then
    // every six hours while the app stays open. A downloaded
    // update is shown as Install at once, never re-downloaded.
    LaunchedEffect(Unit) {
        downloadedVersion = UpdateChecker(context)
            .downloadedUpdate(null)?.version
        while (true) {
            if (updateCheckDue(store.lastUpdateCheckMs,
                    System.currentTimeMillis())) {
                checkUpdate(manual = false)
            }
            kotlinx.coroutines.delay(15L * 60L * 1000L)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(dict.exportText().toByteArray())
                }
                status = "Learned words exported."
            }.onFailure { status = "Export failed." }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver
                    .openInputStream(uri)?.bufferedReader()?.readText()
                    .orEmpty()
                val added = dict.importText(text)
                store.saveDictionary(dict)
                wordsVersion++
                status = "Imported $added entries."
            }.onFailure { status = "Import failed." }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(House.Bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Zayi Keyboard", color = House.Text,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f))
                if (badge != null) {
                    Box(Modifier.size(12.dp).clip(CircleShape)
                        .background(House.Red))
                }
            }
            Text("Ergonomic keyboard. Learns your words on this " +
                "device. Password fields never learn.",
                color = House.Muted)
            if (status.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(status, color = House.Accent)
            }
        }

        item {
            Section("Turn it on") {
                Text("1. Turn on Zayi Keyboard in system settings.\n" +
                    "2. Choose Zayi Keyboard as your keyboard.",
                    color = House.Muted)
                Button(onClick = {
                    context.startActivity(Intent(
                        Settings.ACTION_INPUT_METHOD_SETTINGS))
                }, colors = ButtonDefaults.buttonColors(
                    containerColor = House.AccentFill,
                    contentColor = House.OnAccent)) {
                    Text("Open keyboard settings")
                }
                OutlinedButton(colors = BtnDefaults.outlinedButtonColors(contentColor = House.Accent), onClick = {
                    val imm = context.getSystemService(
                        InputMethodManager::class.java)
                    imm?.showInputMethodPicker()
                }) { Text("Choose keyboard") }
            }
        }

        item {
            Section("Layout") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KbMode.entries.take(3).forEach { m ->
                        Chip(m.label, mode == m) {
                            mode = m; store.mode = m
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KbMode.entries.drop(3).forEach { m ->
                        Chip(m.label, mode == m) {
                            mode = m; store.mode = m
                        }
                    }
                }
                Text("Split style", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    SplitVariant.entries.forEach { v ->
                        Chip(v.short, splitVariant == v) {
                            splitVariant = v
                            store.splitVariant = v
                            mode = KbMode.SPLIT
                            store.mode = KbMode.SPLIT
                        }
                    }
                }
                Text("Thumb: angled halves. Docked: straight " +
                    "halves, wide gap. Numpad: number pad " +
                    "in the centre.", color = House.Muted)
                ToggleRow("Number row", "Off by default. Numbers: long-press a letter or tap ?123.",
                    numberRow) { numberRow = it; store.numberRow = it }
                ToggleRow("Vibration", "Small buzz on each key.",
                    haptics) { haptics = it; store.haptics = it }
                ToggleRow("Key preview",
                    "Big letter bubble above the key you press.",
                    keyPreview) {
                    keyPreview = it; store.keyPreview = it
                }
                ToggleRow("Key sound", "Soft click on each key.",
                    keySound) { keySound = it; store.keySound = it }
                ToggleRow("Glide typing",
                    "Slide across letters to write a word. " +
                        "Clipboard 📋 and voice 🎤 are in the " +
                        "keyboard toolbar.",
                    glide) { glide = it; store.glide = it }
                Text("Key height", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Slider(value = keyScale, onValueChange = {
                    keyScale = it; store.keyScale = it
                }, valueRange = 0.8f..1.3f,
                    colors = SliderDefaults.colors(
                        thumbColor = House.AccentFill,
                        activeTrackColor = House.AccentFill,
                        inactiveTrackColor = House.Border))
            }
        }


        item {
            Section("Look") {
                Text("Preview", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                key(theme, keyShape, suggestionShape,
                    toolbarStyle, keyBorders, fontScale,
                    keyScale, mode) {
                    AndroidView(
                        factory = { ctx ->
                            KeyboardView(ctx).apply {
                                this.mode = mode
                                this.theme = theme
                                this.keyShape = keyShape
                                this.suggestionShape =
                                    suggestionShape
                                this.toolbarStyle = toolbarStyle
                                this.keyBorders = keyBorders
                                this.fontScale = fontScale
                                this.keyScale = keyScale
                                this.suggestions = listOf(
                                    "could", "come", "country")
                                langLabel = language.short
                            }
                        },
                        modifier = Modifier.fillMaxWidth())
                }
                Text("Theme", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    KbTheme.entries.take(3).forEach { t ->
                        Chip(t.label, theme == t) {
                            theme = t; store.theme = t
                        }
                    }
                }
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    KbTheme.entries.drop(3).forEach { t ->
                        Chip(t.label, theme == t) {
                            theme = t; store.theme = t
                        }
                    }
                }
                Text("Key shape", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    KeyShape.entries.forEach { t ->
                        Chip(t.label, keyShape == t) {
                            keyShape = t; store.keyShape = t
                        }
                    }
                }
                Text("Suggestion shape", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    SuggestionShape.entries.forEach { t ->
                        Chip(t.label, suggestionShape == t) {
                            suggestionShape = t
                            store.suggestionShape = t
                        }
                    }
                }
                Text("Toolbar style", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement =
                    Arrangement.spacedBy(8.dp)) {
                    ToolbarStyle.entries.forEach { t ->
                        Chip(t.label, toolbarStyle == t) {
                            toolbarStyle = t
                            store.toolbarStyle = t
                        }
                    }
                }
                ToggleRow("Key borders",
                    "Outline around each key.",
                    keyBorders) {
                    keyBorders = it; store.keyBorders = it
                }
                Text("Font size", color = House.Text,
                    style = MaterialTheme.typography.bodyLarge)
                Slider(value = fontScale, onValueChange = {
                    fontScale = it; store.fontScale = it
                }, valueRange = 0.8f..1.3f,
                    colors = SliderDefaults.colors(
                        thumbColor = House.AccentFill,
                        activeTrackColor = House.AccentFill,
                        inactiveTrackColor = House.Border))
                Text("Key height is in Layout above.",
                    color = House.Muted)
            }
        }

        item {
            Section("Language") {
                Text("Dictionary for suggestions and autocorrect. " +
                    "Tap EN+ID on the keyboard to change fast.",
                    color = House.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KbLang.entries.forEach { lang ->
                        Chip(lang.short, language == lang) {
                            language = lang; store.language = lang
                        }
                    }
                }
                Text("Now: ${language.label}.",
                    color = House.Text)
                Text("Dictionaries are built in. No download needed. " +
                    "Suggestions match the selected language. " +
                    "Learned words are tagged by language.",
                    color = House.Muted)
            }
        }

        item {
            Section("Learning") {
                Text("Typed text stays on this device. No cloud " +
                    "upload unless sync below is on. Password " +
                    "fields never learn.", color = House.Muted)
                ToggleRow("Learn my words",
                    "Suggestions improve as you type.", learn) {
                    learn = it; store.learn = it
                }
                ToggleRow("Suggestions",
                    "Word suggestions above the keys.", suggestions) {
                    suggestions = it; store.suggestions = it
                }
                ToggleRow("Autocorrect",
                    "Fix typos. Tap undo in suggestions to revert.",
                    autocorrect) {
                    autocorrect = it; store.autocorrect = it
                }
                Text("${learned.size} learned words",
                    color = House.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(colors = BtnDefaults.outlinedButtonColors(contentColor = House.Accent), onClick = {
                        exportLauncher.launch("zayi-learned-words.txt")
                    }) { Text("Export") }
                    OutlinedButton(colors = BtnDefaults.outlinedButtonColors(contentColor = House.Accent), onClick = {
                        importLauncher.launch(arrayOf("text/plain"))
                    }) { Text("Import") }
                    OutlinedButton(colors = BtnDefaults.outlinedButtonColors(contentColor = House.Accent), onClick = {
                        dict.clear(); store.saveDictionary(dict)
                        wordsVersion++; status = "Learned words cleared."
                    }) { Text("Clear all") }
                }
            }
        }

        items(learned.take(100), key = { it.key }) { entry ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(House.Surface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(entry.key, Modifier.weight(1f), color = House.Text)
                Text("×${entry.value}", color = House.Muted)
                TextButton(colors = BtnDefaults.textButtonColors(contentColor = House.Accent), onClick = {
                    dict.deleteWord(entry.key)
                    store.saveDictionary(dict)
                    wordsVersion++
                }) { Text("Delete") }
            }
        }

        item {
            Section("Sync learned words") {
                Text("Optional. Off until you turn it on. Words " +
                    "are encrypted on this device with your " +
                    "password before upload. Server stores only " +
                    "the encrypted copy.", color = House.Muted)
                ToggleRow("Sync to my server",
                    "Same learned words on phone, tablet, B6.",
                    syncOn) {
                    syncOn = it; store.syncEnabled = it
                }
                if (syncOn) {
                    OutlinedTextField(syncUser, { syncUser = it },
                        label = { Text("ID", color = House.Muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = House.Text,
                            unfocusedTextColor = House.Text,
                            focusedBorderColor = House.Accent,
                            unfocusedBorderColor = House.Border,
                            cursorColor = House.Accent),
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(syncPass, { syncPass = it },
                        label = { Text("Password", color = House.Muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = House.Text,
                            unfocusedTextColor = House.Text,
                            focusedBorderColor = House.Accent,
                            unfocusedBorderColor = House.Border,
                            cursorColor = House.Accent),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement =
                        Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (syncUser.isBlank() ||
                                syncPass.isEmpty()) {
                                syncStatus = "Type ID and password first."
                                return@Button
                            }
                            scope.launch {
                                syncBusy = true
                                syncStatus = "Syncing…"
                                try {
                                    store.syncUsername = syncUser.trim()
                                    val merged = DictionarySync().sync(
                                        syncUser.trim(), syncPass, dict)
                                    store.saveDictionary(merged)
                                    wordsVersion++
                                    syncStatus = "Sync done. " +
                                        "${merged.words.size} words."
                                } catch (e: Exception) {
                                    syncStatus = e.message
                                        ?: "Sync failed. Tap Sync now to retry."
                                } finally {
                                    syncBusy = false
                                }
                            }
                        }, enabled = !syncBusy,
                            colors = ButtonDefaults.buttonColors(
                            containerColor = House.AccentFill,
                            contentColor = House.OnAccent)) {
                            Text(if (syncBusy) "Syncing…"
                                else "Sync now")
                        }
                        OutlinedButton(enabled = !syncBusy,
                            colors = BtnDefaults.outlinedButtonColors(contentColor = House.Accent), onClick = {
                            if (syncUser.isBlank() ||
                                syncPass.isEmpty()) {
                                syncStatus = "Type ID and password first."
                                return@OutlinedButton
                            }
                            scope.launch {
                                syncBusy = true
                                syncStatus = "Deleting server copy…"
                                try {
                                    val sync = DictionarySync()
                                    val token = sync.login(
                                        syncUser.trim(), syncPass)
                                    sync.deleteServerCopy(token)
                                    syncStatus = "Server copy deleted."
                                } catch (e: Exception) {
                                    syncStatus = e.message
                                        ?: "Delete failed. Tap again to retry."
                                } finally {
                                    syncBusy = false
                                }
                            }
                        }) { Text("Delete server copy") }
                    }
                    if (syncStatus.isNotEmpty()) {
                        Text(syncStatus, color = House.Accent)
                    }
                }
            }
        }

        item {
            Section("About") {
                Text("Version ${BuildConfig.VERSION_NAME}",
                    color = House.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        val info = updateInfo
                        when {
                            info == null -> checkUpdate(manual = true)
                            else -> scope.launch {
                                downloading = true
                                updateError = ""
                                downloadPct = null
                                try {
                                    val checker = UpdateChecker(context)
                                    if (!checker.canInstall()) {
                                        context.startActivity(
                                            checker.installPermissionIntent())
                                        status = "Allow installs, " +
                                            "then tap again."
                                    } else {
                                        val file = checker.download(info)
                                        { done, total ->
                                            downloadPct = if (total > 0) {
                                                (done * 100 / total)
                                                    .toInt()
                                            } else null
                                        }
                                        downloadedVersion = info.version
                                        installing = true
                                        if (!checker.install(file)) {
                                            status = "Installer did " +
                                                "not open. Tap again."
                                        }
                                    }
                                } catch (e: Exception) {
                                    updateError = e.message
                                        ?: "Download failed."
                                    status = updateError
                                } finally {
                                    downloading = false
                                    installing = false
                                }
                            }
                        }
                    }, colors = ButtonDefaults.buttonColors(
                        containerColor = House.AccentFill,
                        contentColor = House.OnAccent)) {
                        Text(
                            if (downloading && downloadPct != null) {
                                "Downloading update $downloadPct%"
                            } else {
                                updateButtonLabel(
                                    updateInfo?.version, checking,
                                    downloading, downloadedVersion)
                            })
                    }
                    if (badge != null) {
                        Box(Modifier.size(10.dp).clip(CircleShape)
                            .background(House.Red))
                    }
                    TextButton(colors = BtnDefaults.textButtonColors(contentColor = House.Accent), onClick = { showChangelog = true }) {
                        Text("Changelog")
                    }
                }
                if (checking) {
                    Row(horizontalArrangement =
                        Arrangement.spacedBy(8.dp),
                        verticalAlignment =
                            Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = House.AccentFill,
                            modifier = Modifier.size(20.dp))
                        Text("Checking for updates…",
                            color = House.Muted)
                    }
                    LinearProgressIndicator(
                        color = House.AccentFill,
                        trackColor = House.Border,
                        modifier = Modifier.fillMaxWidth())
                }
                if (downloading) {
                    val pct = downloadPct
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            color = House.AccentFill,
                            trackColor = House.Border,
                            modifier = Modifier.fillMaxWidth())
                        Text("Downloading update $pct%",
                            color = House.Muted)
                    } else {
                        LinearProgressIndicator(
                            color = House.AccentFill,
                            trackColor = House.Border,
                            modifier = Modifier.fillMaxWidth())
                        Text("Downloading update…",
                            color = House.Muted)
                    }
                }
                if (installing) {
                    Row(horizontalArrangement =
                        Arrangement.spacedBy(8.dp),
                        verticalAlignment =
                            Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = House.AccentFill,
                            modifier = Modifier.size(20.dp))
                        Text("Opening installer…",
                            color = House.Muted)
                    }
                }
                if (updateError.isNotEmpty() && !checking &&
                    !downloading) {
                    Text(updateError, color = House.Red)
                    OutlinedButton(onClick = {
                        updateError = ""
                        checkUpdate(manual = true)
                    }, colors = BtnDefaults
                        .outlinedButtonColors(
                            contentColor = House.Accent)) {
                        Text("Retry")
                    }
                }
                updateInfo?.let {
                    Text(it.changelog, color = House.Muted)
                }
            }
        }
    }

    if (showChangelog) {
        val text = remember {
            runCatching {
                context.assets.open("CHANGELOG.md")
                    .bufferedReader().readText()
            }.getOrDefault("")
        }
        val releases = remember(text) { parseChangelog(text) }
        AlertDialog(
            containerColor = House.Surface,
            titleContentColor = House.Text,
            textContentColor = House.Text,
            onDismissRequest = { showChangelog = false },
            title = { Text("What changed", color = House.Text) },
            text = {
                LazyColumn {
                    items(releases, key = { it.version }) { rel ->
                        Column(Modifier.padding(bottom = 12.dp)) {
                            Text("${rel.version} — ${rel.date}" +
                                if (rel.version ==
                                    BuildConfig.VERSION_NAME) {
                                    " (you are on this version)"
                                } else "",
                                color = House.Text,
                                style = MaterialTheme.typography
                                    .titleMedium)
                            rel.blocks.forEach { Text(it, color = House.Text) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(colors = BtnDefaults.textButtonColors(contentColor = House.Accent), onClick = { showChangelog = false }) {
                    Text("Close")
                }
            },
        )
    }
}
