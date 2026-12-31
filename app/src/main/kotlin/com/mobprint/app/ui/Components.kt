package com.mobprint.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mobprint.app.BannerMessage
import com.mobprint.app.BannerTone
import com.mobprint.app.MainTab
import com.mobprint.app.R
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.launch

/** Shared backdrop state for the frosted top, action and tab bars. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** An option shown in a bottom-sheet picker. */
data class PickerOption(
    val title: String,
    val subtitle: String? = null,
)

@Composable
fun LargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val p = colors
    Column(modifier) {
        Text(
            text = title,
            style = MobType.largeTitle,
            color = p.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MobType.largeTitleSubtitle,
                color = p.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MobType.sectionHeader,
        color = colors.textSecondary,
        modifier = modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
fun IosDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(colors.hairline.copy(alpha = 0.75f)),
    )
}

@Composable
fun IosIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    iconSize: Dp = 16.dp,
) {
    val shape = RoundedCornerShape(percent = 30)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (filled) tint else tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (filled) Color.White else tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Rounded "grouped list" card with a hairline border and a soft shadow.
 * When [onClick] is present the whole card is the tap target.
 */
@Composable
fun IosCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = colors
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "cardScale",
    )
    val cardModifier = modifier
        .then(
            if (onClick != null) {
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            } else {
                Modifier
            },
        )
        .shadow(
            elevation = if (p.isDark) 0.dp else 7.dp,
            shape = shape,
            clip = false,
            ambientColor = p.shadow,
            spotColor = p.shadow,
        )
        .clip(shape)
        .background(p.surface)
        .border(BorderStroke(0.5.dp, p.cardBorder), shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
            } else {
                Modifier
            },
        )
        .alpha(if (enabled) 1f else 0.5f)
        .padding(contentPadding)

    Column(modifier = cardModifier, content = content)
}

/**
 * A row inside [IosCard]. With [onClick] it highlights while pressed, shows
 * a value/chevron and exposes button semantics. With [trailing] it hosts a
 * switch, stepper or text field instead.
 */
@Composable
fun IosRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = colors.textSecondary,
    value: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = colors.accent,
    iconFilled: Boolean = true,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    minHeight: Dp = 52.dp,
) {
    val p = colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = Role.Button,
        ) { onClick() }
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .background(
                if (pressed && enabled && onClick != null) p.textPrimary.copy(alpha = 0.045f)
                else Color.Transparent,
            )
            .then(clickModifier)
            .padding(contentPadding)
            .alpha(if (enabled) 1f else 0.42f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IosIconBadge(
                icon = icon,
                tint = iconTint,
                filled = iconFilled,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MobType.listTitle,
                color = p.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MobType.footnote,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Text(
                text = value,
                style = MobType.listValue,
                color = p.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .widthIn(max = 170.dp),
            )
        }
        if (trailing != null) {
            Row(
                modifier = Modifier.padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = p.textTertiary,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(20.dp),
            )
        }
    }
}

@Composable
fun IosSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = colors
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(p.segmentedTrack)
            .padding(2.dp)
            .alpha(if (enabled) 1f else 0.45f),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val background by animateColorAsState(
                targetValue = if (selected) p.segmentedSelected else Color.Transparent,
                animationSpec = tween(durationMillis = 180),
                label = "segmentBackground",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) p.textPrimary else p.textSecondary,
                animationSpec = tween(durationMillis = 180),
                label = "segmentText",
            )
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val segmentModifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .then(
                    if (selected) {
                        Modifier.shadow(
                            elevation = 2.dp,
                            shape = RoundedCornerShape(7.dp),
                            clip = false,
                            ambientColor = p.shadow,
                            spotColor = p.shadow,
                        )
                    } else {
                        Modifier
                    },
                )
                .background(background)
                .alpha(if (pressed && enabled) 0.75f else 1f)
                .then(
                    if (enabled) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                        ) { onSelected(index) }
                    } else {
                        Modifier
                    },
                )
            Box(modifier = segmentModifier, contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    style = MobType.footnoteMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = p.success,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = p.switchOff,
            uncheckedBorderColor = Color.Transparent,
            uncheckedIconColor = Color.Transparent,
            disabledCheckedThumbColor = Color.White.copy(alpha = 0.75f),
            disabledCheckedTrackColor = p.success.copy(alpha = 0.45f),
            disabledCheckedBorderColor = Color.Transparent,
            disabledCheckedIconColor = Color.Transparent,
            disabledUncheckedThumbColor = Color.White.copy(alpha = 0.7f),
            disabledUncheckedTrackColor = p.switchOff.copy(alpha = 0.6f),
            disabledUncheckedBorderColor = Color.Transparent,
            disabledUncheckedIconColor = Color.Transparent,
        ),
    )
}

@Composable
fun MobPrimaryButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    val p = colors
    val container = if (containerColor == Color.Unspecified) p.accent else containerColor
    val content = if (contentColor == Color.Unspecified) Color.White else contentColor
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "primaryButtonScale",
    )
    val background = when {
        loading -> container.copy(alpha = 0.72f)
        enabled -> container
        else -> p.textTertiary.copy(alpha = 0.22f)
    }
    val foreground = when {
        enabled || loading -> content
        else -> p.textSecondary
    }
    val shadowAlpha = if (enabled && !loading) 0.32f else 0f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = container.copy(alpha = shadowAlpha),
                spotColor = container.copy(alpha = shadowAlpha),
            )
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = foreground,
                    strokeWidth = 2.dp,
                    strokeCap = StrokeCap.Round,
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (loading || icon != null) Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MobType.button,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MobTintedButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = colors
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "tintedButtonScale",
    )
    Row(
        modifier = modifier
            .height(38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (enabled) p.accentSoft else p.secondarySurface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) p.accent else p.textTertiary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MobType.subheadline,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) p.accent else p.textTertiary,
            maxLines = 1,
        )
    }
}

@Composable
fun StepperButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    val p = colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (pressed && enabled) p.accentSoft else p.secondarySurface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = p.accent,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Top navigation bar that fades from transparent into a translucent glass
 * strip as the content scrolls, revealing a centred inline title.
 */
@Composable
fun CollapsingTopBar(
    title: String,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 38.dp.toPx() }
    val backgroundFraction by remember(scrollState, collapseRangePx) {
        derivedStateOf {
            (scrollState.value / collapseRangePx).coerceIn(0f, 1f)
        }
    }
    val titleFraction by remember(scrollState, collapseRangePx) {
        derivedStateOf {
            ((scrollState.value - collapseRangePx * 0.45f) / (collapseRangePx * 0.55f))
                .coerceIn(0f, 1f)
        }
    }
    val statusBarHeight = with(density) {
        WindowInsets.statusBars.getTop(this).toDp()
    }
    val hazeState = LocalHazeState.current
    Column(modifier = modifier.fillMaxWidth()) {
        // Keep the status bar clean: scrolling content disappears underneath
        // it instead of colliding with the clock and battery icons.
        Box(
            Modifier
                .fillMaxWidth()
                .height(statusBarHeight)
                .background(p.background),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .then(
                    if (hazeState != null) {
                        Modifier.hazeChild(hazeState) { alpha = backgroundFraction }
                    } else {
                        Modifier.background(p.glass.copy(alpha = p.glass.alpha * backgroundFraction))
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (titleFraction > 0.02f) {
                Text(
                    text = title,
                    style = MobType.navTitle,
                    color = p.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.alpha(titleFraction),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(p.hairline.copy(alpha = 0.8f * backgroundFraction)),
        )
    }
}

@Composable
fun IosTabBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val density = LocalDensity.current
    val bottomInset = with(density) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val hazeState = LocalHazeState.current
    Column(
        modifier = modifier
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
                .height(49.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(),
            ) {
                TabItem(
                    label = androidx.compose.ui.res.stringResource(R.string.tab_print),
                    selected = selected == MainTab.PRINT,
                    selectedIcon = Icons.Rounded.Print,
                    outlinedIcon = Icons.Outlined.Print,
                    onClick = { onSelect(MainTab.PRINT) },
                    modifier = Modifier.weight(1f),
                )
                TabItem(
                    label = androidx.compose.ui.res.stringResource(R.string.tab_settings),
                    selected = selected == MainTab.SETTINGS,
                    selectedIcon = Icons.Rounded.Settings,
                    outlinedIcon = Icons.Outlined.Settings,
                    onClick = { onSelect(MainTab.SETTINGS) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun TabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    outlinedIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (selected) p.accent else p.textTertiary,
        animationSpec = tween(durationMillis = 180),
        label = "tabTint",
    )
    val iconScale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.88f
            selected -> 1f
            else -> 0.94f
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "tabIconScale",
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else outlinedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            style = MobType.tabLabel,
            color = tint,
            maxLines = 1,
        )
    }
}

/** Floating glass notification used for success, error and info feedback. */
@Composable
fun MobBanner(
    banner: BannerMessage,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = colors
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val toneColor = when (banner.tone) {
        BannerTone.SUCCESS -> p.success
        BannerTone.ERROR -> p.destructive
        BannerTone.INFO -> p.accent
    }
    val icon = when (banner.tone) {
        BannerTone.SUCCESS -> Icons.Rounded.CheckCircle
        BannerTone.ERROR -> Icons.Rounded.Error
        BannerTone.INFO -> Icons.Rounded.Info
    }
    val text = remember(banner.messageRes, banner.args, context) {
        context.getString(banner.messageRes, *banner.args.toTypedArray())
    }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (pressed) 0.94f else 1f)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                clip = false,
                ambientColor = p.shadow,
                spotColor = p.shadow,
            )
            .clip(shape)
            .background(p.surface.copy(alpha = 0.97f))
            .border(BorderStroke(0.5.dp, p.cardBorder), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = toneColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MobType.banner,
            color = p.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobPickerSheet(
    title: String,
    options: List<PickerOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    fun closeThen(action: () -> Unit) {
        scope.launch {
            runCatching { sheetState.hide() }
            action()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shape,
        containerColor = p.surface,
        contentColor = p.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.28f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(p.textTertiary.copy(alpha = 0.38f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 14.dp),
        ) {
            Text(
                text = title,
                style = MobType.sheetTitle,
                color = p.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.background),
            ) {
                options.forEachIndexed { index, option ->
                    PickerRow(
                        option = option,
                        selected = index == selectedIndex,
                        onClick = { closeThen { onSelect(index) } },
                    )
                    if (index != options.lastIndex) IosDivider(startIndent = 16.dp)
                }
            }
            Spacer(Modifier.height(12.dp))
            val cancelInteraction = remember { MutableInteractionSource() }
            val cancelPressed by cancelInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (cancelPressed) p.accentSoft else p.background)
                    .clickable(
                        interactionSource = cancelInteraction,
                        indication = null,
                        role = Role.Button,
                    ) { closeThen(onDismiss) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = androidx.compose.ui.res.stringResource(R.string.option_sheet_cancel),
                    style = MobType.button,
                    color = p.accent,
                )
            }
        }
    }
}


@Composable
private fun PickerRow(
    option: PickerOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val p = colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    selected -> p.accentSoft
                    pressed -> p.textPrimary.copy(alpha = 0.04f)
                    else -> Color.Transparent
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .defaultMinSize(minHeight = 30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.title,
                style = MobType.listTitle,
                color = p.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = option.subtitle,
                    style = MobType.footnote,
                    color = p.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = p.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
