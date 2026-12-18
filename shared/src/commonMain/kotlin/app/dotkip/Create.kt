package app.dotkip

import androidx.compose.foundation.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.flow.dropWhile
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.dotkip.resources.*
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.*

@Composable
internal fun Create(ui: UiState, busy: Boolean, paneHeight: Dp?, edit: ((Draft) -> Draft) -> Unit, export: (Boolean) -> Unit) {
    Panes(paneHeight != null, 22.dp, first = {
        Form(ui, paneHeight != null && paneHeight < 250.dp, edit)
    }, second = {
        Preview(ui, busy, paneHeight, export)
    })
    PrivacyPolicy()
}

@Composable
private fun PrivacyPolicy() {
    val focus = LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        TextButton(onClick = { focus.clearFocus(); open = true }) {
            Text(stringResource(Res.string.privacy), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(Res.string.privacy)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (paragraph in listOf(Res.string.privacyLocal, Res.string.privacyCamera,
                        Res.string.privacyStorage, Res.string.privacySharing, Res.string.privacyServices,
                        Res.string.privacyContact)) {
                        Text(stringResource(paragraph))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(Res.string.closePolicy)) }
            }
        )
    }
}

@Composable
private fun Form(ui: UiState, compact: Boolean, edit: ((Draft) -> Draft) -> Unit) {
    val d = ui.draft
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Heading(Res.string.title, compact)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (mode in Mode.entries) {
            val selected = mode == d.mode
            val shape = RoundedCornerShape(14.dp)
            val tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
            Row(Modifier.weight(1f).clip(shape)
                .background(if (selected) colors.primaryContainer else colors.surface)
                .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
                .selectable(selected, role = Role.Tab) {
                    focus.clearFocus()
                    if (!selected) edit { it.copy(mode = mode) }
                }.heightIn(min = 50.dp).padding(5.dp),
                Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                val (icon, title) = when (mode) {
                    Mode.Text -> Glyph.Text to Res.string.text
                    Mode.Link -> Glyph.Link to Res.string.link
                    Mode.Wifi -> Glyph.Wifi to Res.string.wifi
                }
                if (LocalDensity.current.fontScale < 1.25f) Symbol(icon, tint = tint)
                Text(stringResource(title), color = tint, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(when (d.mode) {
            Mode.Text -> Res.string.textLabel
            Mode.Link -> Res.string.linkLabel
            Mode.Wifi -> Res.string.network
        }), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        TextButton({ edit(Draft::cleared) }, enabled = d.activeValue.isNotEmpty() || d.mode == Mode.Wifi && d.password.isNotEmpty()) {
            Text(stringResource(Res.string.clear))
        }
    }
    key(d.mode) {
        Field(d.activeValue, when (d.mode) {
            Mode.Text -> Res.string.hint
            Mode.Link -> Res.string.url
            Mode.Wifi -> Res.string.network
        }, multiline = d.mode == Mode.Text, compact = compact, uri = d.mode == Mode.Link) { value ->
            edit { latest ->
                when (d.mode) {
                    Mode.Text -> latest.copy(text = value)
                    Mode.Link -> latest.copy(link = value)
                    Mode.Wifi -> latest.copy(ssid = value)
                }
            }
        }
        if (d.mode == Mode.Wifi) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(if (d.secured) Res.string.security else Res.string.openWifi), Modifier.weight(1f))
                val security = stringResource(Res.string.secured)
                Switch(d.secured, { secured -> edit { it.copy(secured = secured, password = "") } },
                    Modifier.semantics { contentDescription = security })
            }
            if (d.secured) {
                Field(d.password, Res.string.password, secret = true) { password ->
                    edit { if (it.secured) it.copy(password = password) else it }
                }
                Text(stringResource(Res.string.wifiNote), Modifier.padding(top = 8.dp),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    ui.problem?.let { Message(it) }
}

@Composable
private fun Preview(ui: UiState, busy: Boolean, paneHeight: Dp?, export: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val inset = if (paneHeight == null) 16.dp else 8.dp
    val gap = if (paneHeight == null) 18.dp else 12.dp
    // Keep enough pixels for all 185 modules of a version 40 code, including the quiet zone.
    val minimum = with(LocalDensity.current) { 185.toDp().coerceAtLeast(132.dp) }
    val side = paneHeight?.let { (it - 54.dp - gap - inset * 2).coerceIn(minimum, 280.dp) } ?: 232.dp
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = if (ui.preview != null) Color.White else colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Box(Modifier.padding(inset), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = side).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Spacer(Modifier.fillMaxWidth().aspectRatio(1f))
                if (ui.preview != null) CodeImage(ui.preview, Modifier.matchParentSize())
                else {
                    Corners(Modifier.matchParentSize().padding(12.dp), colors.outlineVariant)
                    Column(Modifier.fillMaxWidth().padding(if (side < 180.dp) 14.dp else 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Box(Modifier.size(if (side < 180.dp) 36.dp else 50.dp).background(colors.primaryContainer, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center) { Symbol(Glyph.Plus, tint = colors.primary) }
                        Text(stringResource(if (ui.encoding) Res.string.typing else Res.string.empty),
                            fontSize = 15.sp, lineHeight = 21.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(gap))
    val enabled = ui.preview != null && !busy
    ActionPair {
        Action(Res.string.save, Glyph.Save, primary = true, enabled = enabled) { export(false) }
        Action(Res.string.share, Glyph.Share, enabled = enabled) { export(true) }
    }
}

@Composable
private fun Field(value: String, hint: StringResource, multiline: Boolean = false,
                  compact: Boolean = false, uri: Boolean = false, secret: Boolean = false, change: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val palette = OutlinedTextFieldDefaults.colors(focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface, unfocusedBorderColor = colors.outlineVariant)
    val label = stringResource(hint)
    val layout = Modifier.fillMaxWidth().semantics { contentDescription = label }
    if (secret) {
        // Do not persist credentials to a saved-state bundle.
        val state = remember { TextFieldState(value) }
        val changePassword by rememberUpdatedState(change)
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(state) {
            // An autofill can arrive before the first snapshot is observed.
            snapshotFlow { state.text.toString() }.dropWhile { it == value }.collect { changePassword(it) }
        }
        LaunchedEffect(value) { if (value.isEmpty() && state.text.isNotEmpty()) state.clearText() }
        OutlinedSecureTextField(state, layout,
            placeholder = { Text(label) },
            textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            shape = RoundedCornerShape(16.dp), colors = palette,
            trailingIcon = {
                IconButton({ visible = !visible }) {
                    Symbol(if (visible) Glyph.Hide else Glyph.Eye,
                        stringResource(if (visible) Res.string.hide else Res.string.reveal))
                }
            })
    } else {
        OutlinedTextField(value, change, layout, placeholder = { Text(label) },
            singleLine = !multiline, minLines = if (!multiline) 1 else if (compact) 2 else 3,
            maxLines = if (multiline) 5 else 1,
            shape = RoundedCornerShape(16.dp), colors = palette,
            keyboardOptions = KeyboardOptions(keyboardType = if (uri) KeyboardType.Uri else KeyboardType.Text))
    }
}
