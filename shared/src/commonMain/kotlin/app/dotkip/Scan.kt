package app.dotkip

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.dotkip.resources.*
import org.jetbrains.compose.resources.*

@Composable
internal fun Scan(
    ui: UiState,
    system: SystemActions,
    paneHeight: Dp?,
    choose: (String) -> Unit,
    again: () -> Unit,
    complete: (List<String>, Problem?) -> Unit,
    photo: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val wide = paneHeight != null
    if (ui.results.isNotEmpty()) {
        val single = ui.results.singleOrNull()
        Panes(wide, gap = 16.dp, first = {
            Heading(title = if (single == null) Res.string.choose else Res.string.result)
            ui.scanProblem?.let { Message(problem = it) }
            if (single != null) {
                ResultText(
                    single,
                    maxHeight = paneHeight?.let { (it - 88.dp).coerceIn(120.dp, 320.dp) } ?: 260.dp)
            } else {
                for (value in ui.results) {
                    Surface(
                        { choose(value) },
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(value, Modifier.padding(16.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }, second = {
            val link = single != null && browserLink(single)
            if (single != null) {
                if (link) {
                    Action(
                        Res.string.browser,
                        Glyph.External,
                        Modifier.fillMaxWidth(),
                        true
                    ) { system.open(single) }
                    Spacer(Modifier.height(10.dp))
                }
                ActionPair {
                    Action(Res.string.copy, Glyph.Copy) { system.copy(single) }
                    Action(Res.string.share, Glyph.Share) { system.shareText(single) }
                }
                Spacer(Modifier.height(16.dp))
            }
            Action(
                Res.string.again,
                Glyph.Scan,
                Modifier.fillMaxWidth(),
                primary = !link,
                click = again
            )
        })
        return
    }
    val live = !ui.importing && ui.scanProblem == null
    key(ui.session) {
        var torch by remember { mutableStateOf(false) }
        var light by remember { mutableStateOf(false) }
        Panes(wide, 22.dp, first = {
            if (!wide || !live) Heading(Res.string.scanTitle)
            if (ui.importing) {
                Text(stringResource(Res.string.reading))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
            } else if (ui.scanProblem != null) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Message(ui.scanProblem)
                        if (ui.scanProblem == Problem.Permission) {
                            // Returning from Settings must not require a second tap or prompt.
                            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                                if (system.cameraAuthorized()) again()
                            }
                            TextButton(system::settings) { Text(stringResource(Res.string.settings)) }
                        }
                        TextButton(again) { Text(stringResource(Res.string.retry)) }
                    }
                }
            } else {
                LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { torch = false }
                val frame = if (paneHeight == null) Modifier.aspectRatio(.91f) else Modifier.height(
                    paneHeight
                )
                Box(
                    Modifier.fillMaxWidth().then(frame).clip(RoundedCornerShape(24.dp))
                        .background(Color(0xff102420)), contentAlignment = Alignment.Center
                ) {
                    system.Camera(Modifier.matchParentSize(), torch, { supported ->
                        light = supported
                        if (!supported) torch = false
                    }, complete)
                    Corners(
                        Modifier.fillMaxSize(.72f).wrapContentSize().aspectRatio(1f),
                        Color.White
                    )
                    if (light) {
                        FilledIconToggleButton(
                            torch, { torch = it },
                            Modifier.align(Alignment.BottomEnd).padding(10.dp).size(48.dp)
                        ) {
                            Symbol(
                                Glyph.Bolt,
                                stringResource(if (torch) Res.string.disableLight else Res.string.enableLight)
                            )
                        }
                    }
                }
            }
        }, second = {
            if (live) {
                if (wide) Heading(Res.string.scanTitle)
                Text(
                    stringResource(Res.string.align),
                    Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    color = colors.onSurfaceVariant,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center
                )
            }
            Action(
                Res.string.photo,
                Glyph.Photo,
                Modifier.fillMaxWidth(),
                enabled = !ui.importing,
                click = photo
            )
        })
    }
}

@Composable
private fun ResultText(value: String, maxHeight: Dp) {
    // Keep all of a dense payload selectable without pushing the actions down the page.
    val scroll = rememberScrollState()
    val thumb = MaterialTheme.colorScheme.outline
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        SelectionContainer(
            Modifier.padding(vertical = 16.dp).heightIn(max = maxHeight)
                .drawWithContent {
                    drawContent()
                    if (scroll.maxValue > 0) {
                        val height = (size.height * size.height / (size.height + scroll.maxValue))
                            .coerceAtLeast(20.dp.toPx())
                        val y = (size.height - height) * scroll.value / scroll.maxValue
                        drawRect(
                            thumb,
                            Offset(size.width - 7.dp.toPx(), y),
                            Size(3.dp.toPx(), height)
                        )
                    }
                }
                .verticalScroll(scroll)) {
            Text(value, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        }
    }
}
