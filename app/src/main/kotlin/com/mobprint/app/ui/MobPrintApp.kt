package com.mobprint.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mobprint.app.BannerMessage
import com.mobprint.app.BannerTone
import com.mobprint.app.BuildConfig
import com.mobprint.app.DocumentStatus
import com.mobprint.app.MainTab
import com.mobprint.app.PrintRunState
import com.mobprint.app.PrintViewModel
import com.mobprint.app.R
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.LocalHazeStyle
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.delay

@Composable
fun MobPrintApp(
    viewModel: PrintViewModel,
    onLanguageSelected: (String) -> Unit,
) {
    val p = colors
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val language = configuration.locales[0].language
    val density = LocalDensity.current

    val printer by viewModel.printer.collectAsStateWithLifecycle()
    val document by viewModel.document.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val engineMode by viewModel.engineMode.collectAsStateWithLifecycle()
    val printState by viewModel.printState.collectAsStateWithLifecycle()
    val usbPermissionPending by viewModel.usbPermissionPending.collectAsStateWithLifecycle()
    val message by viewModel.banner.collectAsStateWithLifecycle()
    val selectedTab by viewModel.mainTab.collectAsStateWithLifecycle()

    // Keep the printer card in sync when the activity returns to foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPrinter()
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.openDocument(uri)
    }
    val pickFile = { filePicker.launch(arrayOf("*/*")) }

    val copyLog = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val label = context.getString(R.string.app_name) + " log"
        clipboard.setPrimaryClip(ClipData.newPlainText(label, viewModel.logText()))
        viewModel.notifyLogCopied()
    }
    val openSource = {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ahmedammar58/mobPRINT")),
            )
        }
        Unit
    }

    val running = printState as? PrintRunState.Running
    val busy = running != null || usbPermissionPending
    val canPrint = !busy && printer != null && document?.status == DocumentStatus.READY

    val navBarInset = with(density) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val tabBarHeight = navBarInset + 50.dp
    val actionBarHeight = 67.dp
    val showActionBar = running != null || selectedTab == MainTab.PRINT
    val bottomPadding = tabBarHeight + (if (showActionBar) actionBarHeight else 0.dp) + 24.dp
    val printScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()
    val hazeState = remember { HazeState() }
    val hazeStyle = HazeStyle(
        backgroundColor = p.background,
        tint = HazeTint(p.surface.copy(alpha = if (p.isDark) 0.64f else 0.7f)),
        blurRadius = 28.dp,
        noiseFactor = 0.04f,
        fallbackTint = HazeTint(p.surface.copy(alpha = 0.97f)),
    )

    BackHandler(enabled = selectedTab == MainTab.SETTINGS) {
        viewModel.selectTab(MainTab.PRINT)
    }

    CompositionLocalProvider(
        LocalHazeState provides hazeState,
        LocalHazeStyle provides hazeStyle,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.background)
                .imePadding(),
        ) {
            when (selectedTab) {
            MainTab.PRINT -> PrintScreen(
                printer = printer,
                document = document,
                settings = settings,
                engineMode = engineMode,
                running = running,
                busy = busy,
                onChooseFile = pickFile,
                onTestPage = viewModel::printTestPage,
                onPaperSize = viewModel::setPaperSize,
                onScaleMode = viewModel::setScaleMode,
                onMedia = viewModel::setMedia,
                onCopies = viewModel::setCopies,
                onPageRange = viewModel::setPageRange,
                onTonerSave = viewModel::setTonerSave,
                onEngineMode = viewModel::setEngineMode,
                scrollState = printScroll,
                bottomPadding = bottomPadding,
            )
            MainTab.SETTINGS -> SettingsScreen(
                language = language,
                version = BuildConfig.VERSION_NAME,
                bottomPadding = bottomPadding,
                scrollState = settingsScroll,
                onLanguageSelected = onLanguageSelected,
                onCopyLog = copyLog,
                onOpenSource = openSource,
            )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(5f),
            ) {
                if (showActionBar) {
                    if (running != null) {
                        StopActionBar(running = running, onStop = viewModel::stopPrinting)
                    } else {
                        PrintActionBar(canPrint = canPrint, onPrint = viewModel::printDocument)
                    }
                }
                IosTabBar(
                    selected = selectedTab,
                    onSelect = viewModel::selectTab,
                )
            }

            BannerHost(
                message = message,
                onDismiss = { viewModel.dismissBanner(it) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun PrintActionBar(canPrint: Boolean, onPrint: () -> Unit) {
    ActionBarSurface {
        MobPrimaryButton(
            text = stringResource(R.string.action_print),
            icon = Icons.Rounded.Print,
            onClick = onPrint,
            enabled = canPrint,
        )
    }
}

@Composable
private fun StopActionBar(running: PrintRunState.Running, onStop: () -> Unit) {
    val p = colors
    ActionBarSurface {
        MobPrimaryButton(
            text = stringResource(
                if (running.stopping) R.string.action_stopping else R.string.action_stop_printing,
            ),
            icon = Icons.Rounded.StopCircle,
            onClick = onStop,
            enabled = !running.stopping,
            loading = running.stopping,
            containerColor = p.destructive,
        )
    }
}

@Composable
private fun ActionBarSurface(content: @Composable () -> Unit) {
    val p = colors
    val hazeState = LocalHazeState.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (hazeState != null) {
                    Modifier.hazeChild(hazeState)
                } else {
                    Modifier.background(p.glass)
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(p.hairline.copy(alpha = 0.8f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 7.dp),
        ) {
            content()
        }
    }
}

/**
 * Shows one banner at a time with a soft drop-in animation and removes it
 * after a short read window. Errors stay a little longer.
 */
@Composable
private fun BannerHost(
    message: BannerMessage?,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf<BannerMessage?>(null) }
    LaunchedEffect(message?.id) {
        val current = message ?: return@LaunchedEffect
        visible = current
        delay(if (current.tone == BannerTone.ERROR) 4200 else 3000)
        onDismiss(current.id)
    }

    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(180)) +
            slideInVertically(tween(260, easing = FastOutSlowInEasing)) { -it },
        exit = fadeOut(tween(160)) +
            slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it },
        modifier = modifier
            .fillMaxWidth()
            .zIndex(10f)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            visible?.let { current ->
                MobBanner(
                    banner = current,
                    onDismiss = { onDismiss(current.id) },
                    modifier = Modifier.widthIn(max = 560.dp),
                )
            }
        }
    }
}
