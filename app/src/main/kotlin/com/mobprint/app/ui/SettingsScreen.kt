package com.mobprint.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mobprint.app.R
import dev.chrisbanes.haze.haze

@Composable
fun SettingsScreen(
    language: String,
    version: String,
    bottomPadding: Dp,
    scrollState: ScrollState = rememberScrollState(),
    onLanguageSelected: (String) -> Unit,
    onCopyLog: () -> Unit,
    onOpenSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val density = LocalDensity.current
    val statusBarHeight = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val hazeState = LocalHazeState.current
    var showLanguagePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hazeState != null) Modifier.haze(hazeState) else Modifier)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = statusBarHeight + 6.dp, bottom = bottomPadding),
        ) {
            LargeTitleHeader(title = stringResource(R.string.title_settings))

            SectionHeader(stringResource(R.string.section_general))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.language),
                    value = stringResource(
                        if (language == "ar") R.string.language_arabic
                        else R.string.language_english,
                    ),
                    icon = Icons.Rounded.Language,
                    onClick = { showLanguagePicker = true },
                    showChevron = true,
                )
            }

            SectionHeader(stringResource(R.string.section_diagnostics))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.copy_log),
                    subtitle = stringResource(R.string.copy_log_desc),
                    icon = Icons.Rounded.ContentCopy,
                    onClick = onCopyLog,
                )
            }

            SectionHeader(stringResource(R.string.section_about))
            IosCard(Modifier.fillMaxWidth()) {
                IosRow(
                    title = stringResource(R.string.version),
                    value = version,
                    icon = Icons.Rounded.Info,
                )
                IosDivider()
                IosRow(
                    title = stringResource(R.string.source_code),
                    // The URL is Latin text inside an RTL screen. Bidi
                    // isolates keep its punctuation in the right order while
                    // the row itself stays right-to-left.
                    subtitle = "\u2066${stringResource(R.string.source_code_desc)}\u2069",
                    icon = Icons.Rounded.Code,
                    onClick = onOpenSource,
                    showChevron = true,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp, bottom = 8.dp)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.settings_footer, version),
                    style = MobType.caption,
                    color = p.textTertiary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.settings_privacy),
                    style = MobType.caption,
                    color = p.textTertiary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        CollapsingTopBar(
            title = stringResource(R.string.title_settings),
            scrollState = scrollState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f),
        )
    }

    if (showLanguagePicker) {
        MobPickerSheet(
            title = stringResource(R.string.language),
            options = listOf(
                PickerOption(stringResource(R.string.language_english)),
                PickerOption(stringResource(R.string.language_arabic)),
            ),
            selectedIndex = if (language == "ar") 1 else 0,
            onSelect = { index ->
                showLanguagePicker = false
                onLanguageSelected(if (index == 0) "en" else "ar")
            },
            onDismiss = { showLanguagePicker = false },
        )
    }
}
