package com.mobprint.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mobprint.app.DocumentKind
import com.mobprint.app.DocumentStatus
import com.mobprint.app.DocumentUi
import com.mobprint.app.JobKind
import com.mobprint.app.PrintRunState
import com.mobprint.app.PrintSettings
import com.mobprint.app.PrinterUi
import com.mobprint.app.ProtocolMode
import com.mobprint.app.R
import com.mobprint.app.ScaleMode
import com.mobprint.app.Media
import dev.chrisbanes.haze.haze
import dev.jenil.capt.PageGeometry

/**
 * The main Print tab. The action bar and tab bar are provided by the app
 * shell; this screen scrolls underneath them and under the collapsing top bar.
 */
@Composable
fun PrintScreen(
    printer: PrinterUi?,
    document: DocumentUi?,
    settings: PrintSettings,
    engineMode: ProtocolMode,
    running: PrintRunState.Running?,
    busy: Boolean,
    onChooseFile: () -> Unit,
    onTestPage: () -> Unit,
    onPaperSize: (String) -> Unit,
    onScaleMode: (ScaleMode) -> Unit,
    onMedia: (Media) -> Unit,
    onCopies: (Int) -> Unit,
    onPageRange: (String) -> Unit,
    onTonerSave: (Boolean) -> Unit,
    onEngineMode: (ProtocolMode) -> Unit,
    scrollState: ScrollState,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val density = LocalDensity.current
    val statusBarHeight = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val hazeState = LocalHazeState.current
    var picker by remember { mutableStateOf<PickerKind?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hazeState != null) Modifier.haze(hazeState) else Modifier)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = statusBarHeight + 6.dp, bottom = bottomPadding),
        ) {
            LargeTitleHeader(
                title = stringResource(R.string.title_print),
                subtitle = stringResource(R.string.print_subtitle),
            )
            Spacer(Modifier.height(18.dp))

            if (running != null) {
                PrintingCard(running)
                Spacer(Modifier.height(14.dp))
            }

            PrinterCard(
                printer = printer,
                busy = busy,
                onTestPage = onTestPage,
            )

            SectionHeader(stringResource(R.string.section_document))
            DocumentCard(
                document = document,
                busy = busy,
                onChooseFile = onChooseFile,
            )

            SectionHeader(stringResource(R.string.section_paper))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.paper_size),
                    value = settings.paperSize,
                    onClick = { picker = PickerKind.PAPER_SIZE },
                    showChevron = true,
                    enabled = !busy,
                )
                IosDivider()
                IosRow(
                    title = stringResource(R.string.paper_type),
                    value = mediaLabel(settings.media),
                    onClick = { picker = PickerKind.PAPER_TYPE },
                    showChevron = true,
                    enabled = !busy,
                )
                IosDivider()
                IosRow(
                    title = stringResource(R.string.scale),
                    trailing = {
                        IosSegmentedControl(
                            options = listOf(
                                stringResource(R.string.scale_fit),
                                stringResource(R.string.scale_actual),
                            ),
                            selectedIndex = ScaleMode.entries.indexOf(settings.scaleMode),
                            onSelected = { onScaleMode(ScaleMode.entries[it]) },
                            modifier = Modifier.width(154.dp),
                            enabled = !busy,
                        )
                    },
                    enabled = !busy,
                )
            }

            SectionHeader(stringResource(R.string.section_output))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.copies),
                    trailing = {
                        CopiesStepper(
                            copies = settings.copies,
                            enabled = !busy,
                            onChange = onCopies,
                        )
                    },
                    enabled = !busy,
                )
                IosDivider()
                IosRow(
                    title = stringResource(R.string.pages),
                    trailing = {
                        PagesField(
                            value = settings.pageRange,
                            enabled = !busy,
                            onValueChange = onPageRange,
                        )
                    },
                    enabled = !busy,
                )
                IosDivider()
                IosRow(
                    title = stringResource(R.string.toner_save),
                    subtitle = stringResource(R.string.toner_save_desc),
                    trailing = {
                        IosSwitch(
                            checked = settings.tonerSave,
                            onCheckedChange = onTonerSave,
                            enabled = !busy,
                        )
                    },
                    enabled = !busy,
                )
            }
            Text(
                text = stringResource(R.string.pages_footer),
                style = MobType.caption,
                color = p.textTertiary,
                modifier = Modifier.padding(start = 4.dp, top = 7.dp),
            )

            SectionHeader(stringResource(R.string.section_advanced))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.engine_mode),
                    value = engineLabel(engineMode),
                    onClick = { picker = PickerKind.ENGINE },
                    showChevron = true,
                    enabled = !busy,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        CollapsingTopBar(
            title = stringResource(R.string.title_print),
            scrollState = scrollState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f),
        )
    }

    val activePicker = picker
    if (activePicker != null) {
        when (activePicker) {
            PickerKind.PAPER_SIZE -> MobPickerSheet(
                title = stringResource(R.string.paper_size),
                options = PageGeometry.ALL.map { PickerOption(it.name) },
                selectedIndex = PageGeometry.ALL.indexOfFirst { it.name == settings.paperSize }
                    .coerceAtLeast(0),
                onSelect = {
                    picker = null
                    onPaperSize(PageGeometry.ALL[it].name)
                },
                onDismiss = { picker = null },
            )
            PickerKind.PAPER_TYPE -> MobPickerSheet(
                title = stringResource(R.string.paper_type),
                options = Media.entries.map { PickerOption(mediaLabel(it)) },
                selectedIndex = Media.entries.indexOf(settings.media),
                onSelect = {
                    picker = null
                    onMedia(Media.entries[it])
                },
                onDismiss = { picker = null },
            )
            PickerKind.ENGINE -> MobPickerSheet(
                title = stringResource(R.string.engine_mode),
                options = ProtocolMode.entries.map {
                    PickerOption(engineLabel(it), engineDescription(it))
                },
                selectedIndex = ProtocolMode.entries.indexOf(engineMode),
                onSelect = {
                    picker = null
                    onEngineMode(ProtocolMode.entries[it])
                },
                onDismiss = { picker = null },
            )
        }
    }
}

private enum class PickerKind { PAPER_SIZE, PAPER_TYPE, ENGINE }

@Composable
private fun PrintingCard(running: PrintRunState.Running) {
    val p = colors
    val status = when {
        running.stopping -> stringResource(R.string.status_stopping)
        running.kind == JobKind.TEST_PAGE -> stringResource(
            if (running.sheet == 0) R.string.status_preparing_test else R.string.status_printing_test,
        )
        running.sheet == 0 -> stringResource(R.string.status_preparing_print)
        else -> stringResource(R.string.status_printing_page, running.sheet, running.totalSheets)
    }
    val fraction = if (running.totalSheets > 0) {
        (running.completed.toFloat() / running.totalSheets).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow),
        label = "printProgress",
    )

    IosCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = if (running.stopping) p.warning else p.accent,
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = status,
                        style = MobType.cardTitle,
                        color = p.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            if (running.stopping) R.string.status_stop_hint
                            else R.string.status_keep_connected,
                        ),
                        style = MobType.footnote,
                        color = p.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(p.secondarySurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedFraction)
                        .clip(CircleShape)
                        .background(if (running.stopping) p.warning else p.accent),
                )
            }
        }
    }
}

@Composable
private fun PrinterCard(
    printer: PrinterUi?,
    busy: Boolean,
    onTestPage: () -> Unit,
) {
    val p = colors
    val connected = printer != null
    IosCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IosIconBadge(
                icon = Icons.Rounded.Print,
                tint = if (connected) p.accent else p.textTertiary,
                filled = connected,
                modifier = Modifier.size(48.dp),
                iconSize = 24.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (connected) {
                        printer.displayName ?: stringResource(R.string.printer_unknown)
                    } else {
                        stringResource(R.string.printer_none_title)
                    },
                    style = MobType.cardTitle,
                    color = p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (connected) {
                        stringResource(R.string.printer_usb_id, printer.usbId)
                    } else {
                        stringResource(R.string.printer_none_body)
                    },
                    style = MobType.footnote,
                    color = p.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(connected)
        }
        if (connected) {
            IosDivider(startIndent = 16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                MobTintedButton(
                    text = stringResource(R.string.action_test_page),
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    onClick = onTestPage,
                    enabled = !busy,
                )
            }
        }
    }
}

@Composable
private fun StatusPill(connected: Boolean) {
    val p = colors
    val foreground = if (connected) p.success else p.textTertiary
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(foreground.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(foreground),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = stringResource(
                if (connected) R.string.printer_ready else R.string.printer_offline,
            ),
            style = MobType.captionMedium,
            color = if (connected) p.success else p.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DocumentCard(
    document: DocumentUi?,
    busy: Boolean,
    onChooseFile: () -> Unit,
) {
    val p = colors
    val canChoose = !busy
    IosCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        onClick = if (canChoose) onChooseFile else null,
        enabled = canChoose,
    ) {
        if (document == null) {
            DocumentRow(
                icon = Icons.Rounded.UploadFile,
                tint = p.accent,
                error = false,
                title = stringResource(R.string.action_choose_file),
                subtitle = stringResource(R.string.document_formats),
                trailing = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = p.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        } else {
            val error = document.status == DocumentStatus.ERROR
            val subtitle = when (document.status) {
                DocumentStatus.PREPARING -> stringResource(R.string.document_preparing)
                DocumentStatus.READY -> {
                    val pages = pluralStringResource(
                        R.plurals.pages_count, document.pageCount, document.pageCount,
                    )
                    "${stringResource(document.kind.labelRes)} · $pages"
                }
                DocumentStatus.ERROR -> stringResource(R.string.document_error)
            }
            DocumentRow(
                icon = iconForKind(document.kind),
                tint = if (error) p.destructive else p.accent,
                error = error,
                title = document.name,
                subtitle = subtitle,
                trailing = {
                    when (document.status) {
                        DocumentStatus.PREPARING -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = p.accent,
                            strokeWidth = 2.dp,
                        )
                        else -> Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = p.textTertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun DocumentRow(
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    error: Boolean,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
) {
    val p = colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IosIconBadge(
            icon = icon,
            tint = tint,
            filled = false,
            modifier = Modifier.size(44.dp),
            iconSize = 22.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MobType.cardTitle,
                color = p.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MobType.footnote,
                color = if (error) p.destructive else p.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

private fun iconForKind(kind: DocumentKind): ImageVector = when (kind) {
    DocumentKind.PDF -> Icons.Rounded.PictureAsPdf
    DocumentKind.DOCX -> Icons.Rounded.Description
    DocumentKind.TXT -> Icons.AutoMirrored.Rounded.TextSnippet
    DocumentKind.SVG -> Icons.Rounded.Code
    DocumentKind.IMAGE -> Icons.Rounded.Image
    DocumentKind.UNSUPPORTED -> Icons.Rounded.Description
}

@Composable
private fun CopiesStepper(
    copies: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    val p = colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepperButton(
            icon = Icons.Rounded.Remove,
            contentDescription = stringResource(R.string.decrease_copies),
            onClick = { onChange(copies - 1) },
            enabled = enabled && copies > 1,
        )
        Text(
            text = copies.toString(),
            style = MobType.listValue,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) p.textPrimary else p.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(38.dp),
        )
        StepperButton(
            icon = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.increase_copies),
            onClick = { onChange(copies + 1) },
            enabled = enabled && copies < 99,
        )
    }
}

@Composable
private fun PagesField(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val p = colors
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = { raw ->
            val normalized = buildString {
                for (char in raw) {
                    append(
                        when (char) {
                            in '٠'..'٩' -> '0' + (char - '٠')
                            in '۰'..'۹' -> '0' + (char - '۰')
                            '،' -> ','
                            else -> char
                        },
                    )
                }
            }.filter { it in '0'..'9' || it == ',' || it == '-' || it == ' ' }.take(80)
            onValueChange(normalized)
        },
        enabled = enabled,
        singleLine = true,
        textStyle = MobType.listValue.copy(
            color = if (enabled) p.textPrimary else p.textTertiary,
            textAlign = TextAlign.End,
        ),
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.width(118.dp),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.pages_placeholder),
                        style = MobType.listValue,
                        color = p.textTertiary,
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun mediaLabel(media: Media): String = stringResource(
    when (media) {
        Media.PLAIN -> R.string.media_plain
        Media.THICK -> R.string.media_thick
        Media.THICK_H -> R.string.media_thick_h
        Media.ENVELOPE -> R.string.media_envelope
    },
)

@Composable
private fun engineLabel(mode: ProtocolMode): String = stringResource(
    when (mode) {
        ProtocolMode.AUTO -> R.string.mode_auto
        ProtocolMode.LBP3010 -> R.string.mode_lbp3010
        ProtocolMode.LEGACY -> R.string.mode_lbp2900
    },
)

@Composable
private fun engineDescription(mode: ProtocolMode): String = stringResource(
    when (mode) {
        ProtocolMode.AUTO -> R.string.engine_auto_desc
        ProtocolMode.LBP3010 -> R.string.engine_lbp3010_desc
        ProtocolMode.LEGACY -> R.string.engine_lbp2900_desc
    },
)
