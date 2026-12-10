package app.deepreel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.deepreel.AppViewModel
import app.deepreel.data.Settings
import app.deepreel.data.Topic
import app.deepreel.data.Topics
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s = vm.settings
    val context = LocalContext.current
    // A voice sample shouldn't keep talking after you leave this tab.
    DisposableEffect(Unit) { onDispose { if (vm.narrator.speakingId == AppViewModel.PREVIEW_ID) vm.pauseVoice() } }
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            // Insets first: the page scrolls inside the area below the status bar, not underneath its clock.
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = TextMain, modifier = Modifier.padding(start = 4.dp))

        // ---------- Topics ----------
        Section("Topics", "Pick what you want to see, or none for a bit of everything. Your reels refresh when you go back to them.") {
            val toggle = { id: String, on: Boolean ->
                vm.updateSettings(s.copy(topics = if (on) s.topics - id else s.topics + id))
            }
            TopicChips(Topics.all.filter { it.group == null }, s.topics, toggle)
            // Technology has sections of its own, under a small heading.
            Topics.groups.forEach { (name, sections) ->
                Spacer(Modifier.height(6.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextDim,
                    modifier = Modifier.semantics { heading() },
                )
                TopicChips(sections, s.topics, toggle)
            }
        }

        // ---------- Sources ----------
        Section("Where facts come from", null) {
            SwitchRow(
                title = "Wikipedia",
                body = "Live articles that Wikipedia's editors rated Good or Featured, with photos. Needs internet.",
                checked = s.useWikipedia,
                onChange = { vm.updateSettings(s.copy(useWikipedia = it)) },
            )
            Divider()
            SwitchRow(
                title = "Built-in library",
                body = "${vm.librarySize} hand-picked facts that work offline. Used anyway when you have no internet.",
                checked = s.useLibrary,
                onChange = { vm.updateSettings(s.copy(useLibrary = it)) },
            )
            Divider()
            SwitchRow(
                title = "AI-written",
                body = "Fresh facts from your own AI key. Every one is labelled and links to Wikipedia, because AI can make mistakes.",
                checked = s.useAi,
                onChange = { vm.updateSettings(s.copy(useAi = it)) },
            )
            if (s.useAi) {
                Spacer(Modifier.height(8.dp))
                AiKeyEditor(s, onSave = { vm.updateSettings(it) }, onOpen = { openUrl(context, it) })
            }
        }

        // ---------- Voice ----------
        Section("Voice", "Tap the speaker on a reel to have it read aloud. It stays on as you swipe, like sound on Reels.") {
            val previewing = vm.narrator.speakingId == AppViewModel.PREVIEW_ID
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Speed  ${"%.1f".format(s.speechRate)}×",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = TextMain,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { if (previewing) vm.pauseVoice() else vm.previewVoice() }) {
                    Icon(
                        if (previewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (previewing) "Stop" else "Hear it")
                }
            }
            Slider(
                value = s.speechRate,
                onValueChange = { vm.updateSettings(s.copy(speechRate = (it * 10).roundToInt() / 10f)) },
                valueRange = 0.7f..1.5f,
                steps = 7,
            )
            SwitchRow(
                title = "Swipe on by itself",
                body = "Move to the next reel when the voice finishes reading.",
                checked = s.autoAdvance,
                onChange = { vm.updateSettings(s.copy(autoAdvance = it)) },
            )
        }

        // ---------- History ----------
        Section("History", "DeepReel remembers which reels you've seen so it doesn't repeat them.") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { vm.forgetSeen() }) { Text("Forget what I've seen") }
                OutlinedButton(onClick = { vm.freshFeedFromSettings() }) { Text("Fresh feed") }
            }
        }

        // ---------- About ----------
        Section("About", null) {
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
            }
            Text("DeepReel $version", style = MaterialTheme.typography.titleSmall, color = TextMain)
            Text(
                "Wikipedia text and photos come from Wikipedia contributors under CC BY-SA and other free licences; " +
                    "tap Source on a reel to see the article. Font: Barlow, SIL Open Font License.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Text(
                "Source code on GitHub",
                style = MaterialTheme.typography.labelLarge,
                color = Accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { openUrl(context, "https://github.com/kokortino123456-sudo/DeepReel") }
                    .padding(vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** What the key editor shows for each AI provider. */
private class ProviderInfo(
    val id: String,
    val label: String,
    val keyLabel: String,
    val defaultModel: String,
    val modelHint: String,
    val linkText: String,
    val linkUrl: String,
    val note: String? = null,
)

private val PROVIDERS = listOf(
    ProviderInfo(
        id = "gemini",
        label = "Gemini",
        keyLabel = "Gemini API key",
        defaultModel = "gemini-flash-latest",
        modelHint = "gemini-flash-latest is free and fast.",
        linkText = "Get a free key at aistudio.google.com",
        linkUrl = "https://aistudio.google.com/apikey",
    ),
    ProviderInfo(
        id = "openrouter",
        label = "OpenRouter",
        keyLabel = "OpenRouter API key",
        defaultModel = "openrouter/free",
        modelHint = "openrouter/free picks a free model for you.",
        linkText = "Get a key at openrouter.ai",
        linkUrl = "https://openrouter.ai/keys",
    ),
    ProviderInfo(
        id = "claude",
        label = "Claude",
        keyLabel = "Claude API key (sk-ant-...)",
        defaultModel = "claude-haiku-5-5",
        modelHint = "claude-haiku-5-5 is the fastest and cheapest. claude-sonnet-5-5 writes a little better.",
        linkText = "Get a key at platform.claude.com",
        linkUrl = "https://platform.claude.com/settings/keys",
        note = "An API key is separate from a Claude.ai subscription: it needs credit on an Anthropic Console account and is billed per use.",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiKeyEditor(s: Settings, onSave: (Settings) -> Unit, onOpen: (String) -> Unit) {
    val info = PROVIDERS.firstOrNull { it.id == s.provider } ?: PROVIDERS.first()
    val savedKey = s.keyFor(info.id)
    val savedModel = s.modelFor(info.id)
    var key by remember(info.id) { mutableStateOf(savedKey) }
    var model by remember(info.id) { mutableStateOf(savedModel) }
    var showKey by remember { mutableStateOf(false) }
    val dirty = key.trim() != savedKey || model.trim() != savedModel

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.inner))
            .background(Surface2)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PROVIDERS.forEachIndexed { i, p ->
                SegmentedButton(
                    selected = s.provider == p.id,
                    onClick = { if (s.provider != p.id) onSave(s.copy(provider = p.id)) },
                    shape = SegmentedButtonDefaults.itemShape(i, PROVIDERS.size),
                ) { Text(p.label, maxLines = 1) }
            }
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(info.keyLabel) },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(
                        if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showKey) "Hide key" else "Show key",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("Model") },
            singleLine = true,
            supportingText = { Text(info.modelHint) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                info.linkText,
                style = MaterialTheme.typography.labelLarge,
                color = Accent,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpen(info.linkUrl) }
                    .padding(vertical = 6.dp),
            )
            Button(
                onClick = { onSave(s.withKey(info.id, key.trim(), model.trim().ifBlank { info.defaultModel })) },
                enabled = dirty,
            ) {
                if (!dirty && savedKey.isNotBlank()) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Saved")
                } else {
                    Text("Save")
                }
            }
        }
        info.note?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
        Text(
            if (savedKey.isBlank()) "No key yet, so the feed uses Wikipedia and the library for now."
            else "Your key stays on this phone and is only sent to ${info.label}'s own servers.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicChips(topics: List<Topic>, selected: Set<String>, onToggle: (String, Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        topics.forEach { t ->
            val on = t.id in selected
            val look = topicLook(t.id)
            FilterChip(
                selected = on,
                onClick = { onToggle(t.id, on) },
                label = { Text(t.label) },
                leadingIcon = { Icon(look.icon, null, modifier = Modifier.size(18.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Surface2,
                    labelColor = TextDim,
                    iconColor = TextMuted,
                    selectedContainerColor = Accent,
                    selectedLabelColor = Ink,
                    selectedLeadingIconColor = Ink,
                ),
                border = null,
            )
        }
    }
}

@Composable
private fun Section(title: String, hint: String?, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Radius.card)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, BorderFlat, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextMain)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = TextDim)
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.inner))
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextMain)
            Text(body, style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Divider() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Hairline)
    )
}
