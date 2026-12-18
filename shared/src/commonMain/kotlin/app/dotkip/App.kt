package app.dotkip

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dotkip.resources.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.*

@Composable
internal fun Dotkip(model: DotkipModel, system: SystemActions, notices: Flow<Notice>) {
    val ui = model.state.collectAsStateWithLifecycle().value
    val snackbar = remember { SnackbarHostState() }
    val saved = stringResource(Res.string.saved)
    val copied = stringResource(Res.string.copied)
    val failed = stringResource(Res.string.failed)
    LaunchedEffect(notices) {
        notices.collect {
            snackbar.showSnackbar(
                when (it) {
                    Notice.Saved -> saved
                    Notice.Copied -> copied
                    Notice.Failed -> failed
                }
            )
        }
    }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(
                Modifier.safeDrawingPadding().imePadding()
                .pointerInput(focus) { detectTapGestures { focus.clearFocus() } },
                contentAlignment = Alignment.TopCenter
            ) {
                // Use the window aspect, so opening the keyboard won't move a field to a new pane.
                val window = LocalWindowInfo.current.containerSize
                val wide =
                    (maxWidth >= 536.dp && window.width > window.height) || maxWidth >= 840.dp
                val paneHeight = if (wide) (maxHeight - 84.dp).coerceIn(214.dp, 420.dp) else null
                val margin = when {
                    wide && maxWidth < 600.dp -> 8.dp
                    maxWidth < 360.dp || wide -> 16.dp
                    else -> 22.dp
                }
                val scroll = key(wide, ui.scanning, ui.results.isEmpty()) { rememberScrollState() }
                Column(
                    Modifier.widthIn(max = if (wide) 928.dp else 552.dp).fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = margin, vertical = if (wide) 8.dp else 16.dp)
                ) {
                    Header(ui.scanning) {
                        focus.clearFocus()
                        model.switch(it)
                    }
                    Spacer(Modifier.height(if (wide) 12.dp else 26.dp))
                    if (ui.scanning) {
                        Scan(
                            ui, system, paneHeight, model::choose, { model.switch(true) },
                            { values, error -> model.finish(ui.session, values, error) },
                            {
                                model.startImport()
                                val token = model.state.value.session
                                system.pick { values, error -> model.finish(token, values, error) }
                            })
                    } else {
                        Create(ui, exporting, paneHeight, model::edit) { share ->
                            val matrix = ui.preview ?: return@Create
                            focus.clearFocus()
                            exporting = true
                            scope.launch {
                                try {
                                    val bytes = withContext(Dispatchers.Default) { matrix.png() }
                                    if (model.state.value.preview === matrix && !model.state.value.scanning) {
                                        if (share) system.share(bytes) else system.save(bytes)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    snackbar.showSnackbar(failed)
                                } finally {
                                    exporting = false
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun Header(scan: Boolean, switch: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val brand: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Mark(Modifier.size(34.dp))
            Text(
                stringResource(Res.string.brand), fontSize = 23.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp
            )
        }
    }
    val tabs: @Composable () -> Unit = {
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant)
                .padding(4.dp).selectableGroup()
        ) {
            for (isScan in listOf(false, true)) {
                val active = scan == isScan
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (active) colors.surface else Color.Transparent)
                    .selectable(active, role = Role.Tab) { if (!active) switch(isScan) }
                    .heightIn(min = 48.dp).widthIn(min = 76.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(if (isScan) Res.string.scan else Res.string.create),
                        color = if (active) colors.primary else colors.onSurfaceVariant,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp || (maxWidth < 460.dp && LocalDensity.current.fontScale > 1.1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { brand(); tabs() }
        } else Row(
            Modifier.fillMaxWidth(),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) { brand(); tabs() }
    }
}

@Composable
internal fun Panes(
    wide: Boolean,
    gap: Dp,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit
) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) { first() }
            Column(Modifier.weight(1f)) { second() }
        }
    } else {
        first()
        Spacer(Modifier.height(gap))
        second()
    }
}

@Composable
internal fun ActionPair(content: @Composable () -> Unit) {
    // Measure both labels with their actual fonts, icons and padding. Android scales text nonlinearly.
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { children, constraints ->
        val gap = 12.dp.roundToPx()
        val half = (constraints.maxWidth - gap).coerceAtLeast(0) / 2
        val stack = children.any { it.maxIntrinsicWidth(Constraints.Infinity) > half }
        val width = if (stack) constraints.maxWidth else half
        val buttons = children.map { it.measure(Constraints.fixedWidth(width)) }
        val (first, second) = buttons
        val height =
            if (stack) first.height + gap + second.height else maxOf(first.height, second.height)
        layout(constraints.maxWidth, height) {
            first.placeRelative(0, 0)
            if (stack) second.placeRelative(0, first.height + gap)
            else second.placeRelative(constraints.maxWidth - width, 0)
        }
    }
}

@Composable
internal fun Heading(title: StringResource, compact: Boolean = false) {
    Text(
        stringResource(title),
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.9).sp,
        modifier = Modifier.padding(bottom = if (compact) 8.dp else 20.dp)
    )
}

@Composable
internal fun Action(
    label: StringResource, icon: Glyph, modifier: Modifier = Modifier,
    primary: Boolean = false, enabled: Boolean = true, click: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable RowScope.() -> Unit = {
        Symbol(icon)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(label),
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
    val layout = modifier.heightIn(min = 54.dp)
    val shape = RoundedCornerShape(16.dp)
    val padding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    if (primary) Button(click, layout, enabled, shape, contentPadding = padding, content = content)
    else OutlinedButton(
        click,
        layout,
        enabled,
        shape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.outlineVariant),
        contentPadding = padding,
        content = content
    )
}

@Composable
internal fun Message(problem: Problem) {
    Text(
        stringResource(
            when (problem) {
                Problem.Link -> Res.string.invalidLink
                Problem.NetworkName -> Res.string.invalidNetworkName
                Problem.Password -> Res.string.invalidPassword
                Problem.TooLong -> Res.string.tooLong
                Problem.Encoding -> Res.string.encodeError
                Problem.Permission -> Res.string.permission
                Problem.Camera -> Res.string.unavailable
                Problem.Binary -> Res.string.binary
                Problem.Read -> Res.string.readError
                Problem.NoCode -> Res.string.noCode
                Problem.Action -> Res.string.failed
            }
        ), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 10.dp)
    )
}
