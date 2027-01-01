package com.boxtv.features.shell.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.boxtv.R
import com.boxtv.ui.components.BrowseMode
import com.boxtv.ui.components.RemoteBackgroundDialog
import com.boxtv.features.settings.Header
import com.boxtv.features.settings.Row2
import com.boxtv.features.settings.SettingsViewModel
import com.boxtv.ui.components.StorageBrowser
import com.boxtv.ui.components.FocusableSurface
import com.boxtv.ui.components.OwnTVButton
import com.boxtv.ui.components.OwnTVButtonStyle
import com.boxtv.ui.components.OwnTVIcon
import com.boxtv.ui.components.OwnTVPopup
import com.boxtv.ui.components.BackgroundImageChooserDialog
import com.boxtv.ui.components.dialogPanel
import com.boxtv.ui.components.ingestBackgroundImage
import com.boxtv.ui.components.modalScrim
import com.boxtv.ui.components.roundedPanel
import com.boxtv.ui.components.trapAllFocusExit
import java.io.File
import com.boxtv.ui.theme.ALL_GLASS_SURFACES
import com.boxtv.ui.theme.GlassInteraction
import com.boxtv.ui.theme.glass
import com.boxtv.ui.theme.OwnTVTheme
import com.boxtv.ui.theme.PopupFontTheme
import tv.own.owntv.core.theme.GlassConfig
import tv.own.owntv.core.theme.GlassPreset
import tv.own.owntv.core.theme.GlassSurface
import kotlin.math.roundToInt

/**
 * Glass Effect settings, split out of [SettingsScreen]: the dedicated destination opened from the
 * Appearance group and the Browsing & lists dialog. Neither reads root-list state — they talk to
 * [SettingsViewModel] directly — which is what made them liftable without touching the root list.
 */
@Composable
internal fun GlassEffectSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val settingsVm: SettingsViewModel = koinViewModel()
    val glassConfig by settingsVm.glassConfig.collectAsStateWithLifecycle()
    val bgImagePath by settingsVm.bgImagePath.collectAsStateWithLifecycle()
    var showBackgroundChooser by remember { mutableStateOf(false) }
    var showLocalPicker by remember { mutableStateOf(false) }
    var showRemotePicker by remember { mutableStateOf(false) }
    val ingestScope = rememberCoroutineScope()

    GlassEffectDesignedScreen(
        glassOn = glassConfig.enabled,
        preset = glassConfig.preset,
        alphaPercent = (glassConfig.alpha * 100).roundToInt(),
        blurPercent = (glassConfig.blurStrength * 100).roundToInt(),
        highlightPercent = (glassConfig.highlightStrength * 100).roundToInt(),
        allowFullTransparency = glassConfig.allowFullTransparency,
        depthEffects = glassConfig.depthEffects,
        bgOn = bgImagePath.isNotBlank(),
        scope = glassConfig.scope,
        onToggleGlass = {
            settingsVm.setGlassScopeBitmask(
                if (glassConfig.enabled) 0 else GlassConfig(ALL_GLASS_SURFACES).toBitmask(),
            )
        },
        onSetPreset = settingsVm::setGlassPreset,
        onSetAlpha = {
            settingsVm.setGlassAlphaPercent(it, (glassConfig.blurStrength * 100).roundToInt())
        },
        onSetBlur = {
            settingsVm.setGlassBlurPercent(it, (glassConfig.alpha * 100).roundToInt())
        },
        onSetHighlight = settingsVm::setGlassHighlightPercent,
        onSetAllowFullTransparency = settingsVm::setGlassAllowFullTransparency,
        onSetDepthEffects = settingsVm::setGlassDepthEffects,
        onSetScope = settingsVm::setGlassScopeBitmask,
        onOpenBackground = { showBackgroundChooser = true },
        onBack = onBack,
        modifier = modifier,
    )

    if (showBackgroundChooser) {
        com.boxtv.ui.components.OwnTVPopup(onDismissRequest = { showBackgroundChooser = false }) {
            BackgroundImageChooserDialog(
                hasImage = bgImagePath.isNotBlank(),
                onPickLocal = { showBackgroundChooser = false; showLocalPicker = true },
                onPickRemote = { showBackgroundChooser = false; showRemotePicker = true },
                onClear = { settingsVm.setBgImagePath(""); showBackgroundChooser = false },
                onDismiss = { showBackgroundChooser = false },
            )
        }
    }
    if (showRemotePicker) {
        val context = LocalContext.current
        val remoteState by settingsVm.remoteState.collectAsStateWithLifecycle()
        com.boxtv.ui.components.RemoteBackgroundDialog(
            state = remoteState,
            images = settingsVm.remoteImages,
            onStart = settingsVm::startRemoteImageListener,
            onStop = settingsVm::stopRemoteListener,
            onImageReceived = { file ->
                val destDir = File(context.filesDir, "backgrounds")
                ingestScope.launch {
                    val path = withContext(Dispatchers.IO) {
                        runCatching { ingestBackgroundImage(file, destDir) }.getOrNull()
                            .also { runCatching { file.delete() } }
                    }
                    if (path != null) settingsVm.setBgImagePath(path)
                }
                showRemotePicker = false
            },
            onDismiss = { showRemotePicker = false; showBackgroundChooser = true },
        )
    }
    if (showLocalPicker) {
        val context = LocalContext.current
        StorageBrowser(
            title = stringResource(R.string.settings_pick_background_title),
            mode = BrowseMode.FILE,
            fileExtensions = setOf("png", "jpg", "jpeg", "webp", "bmp"),
            onPick = { file ->
                val destDir = File(context.filesDir, "backgrounds")
                ingestScope.launch {
                    val path = withContext(Dispatchers.IO) {
                        runCatching { ingestBackgroundImage(file, destDir) }.getOrNull()
                    }
                    if (path != null) settingsVm.setBgImagePath(path)
                }
                showLocalPicker = false
            },
            onDismiss = { showLocalPicker = false; showBackgroundChooser = true },
        )
    }
}

@Composable
private fun GlassEffectDesignedScreen(
    glassOn: Boolean,
    preset: GlassPreset,
    alphaPercent: Int,
    blurPercent: Int,
    highlightPercent: Int,
    allowFullTransparency: Boolean,
    depthEffects: Boolean,
    bgOn: Boolean,
    scope: Set<GlassSurface>,
    onToggleGlass: () -> Unit,
    onSetPreset: (GlassPreset) -> Unit,
    onSetAlpha: (Int) -> Unit,
    onSetBlur: (Int) -> Unit,
    onSetHighlight: (Int) -> Unit,
    onSetAllowFullTransparency: (Boolean) -> Unit,
    onSetDepthEffects: (Boolean) -> Unit,
    onSetScope: (Int) -> Unit,
    onOpenBackground: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OwnTVTheme.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler { onBack() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .roundedPanel()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        com.boxtv.features.settings.Header(
            title = stringResource(R.string.settings_glass_effect_title),
            onBack = onBack,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.settings_glass_screen_description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 56.dp),
        )
        Spacer(Modifier.height(14.dp))
        GlassEffectPreview()
        Spacer(Modifier.height(14.dp))
        com.boxtv.features.settings.Row2(
            icon = OwnTVIcon.SPARKLE,
            title = stringResource(R.string.settings_glass_effect),
            desc = stringResource(R.string.settings_glass_master_description),
            chip = stringResource(if (glassOn) R.string.common_on else R.string.common_off),
            primaryChip = glassOn,
            modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            onClick = onToggleGlass,
        )

        if (glassOn) {
            Spacer(Modifier.height(12.dp))
            GlassSettingsSection(stringResource(R.string.settings_glass_section_appearance)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 650.dp
                    val background: @Composable (Modifier) -> Unit = { itemModifier ->
                        GlassActionTile(
                            title = stringResource(R.string.settings_glass_background_image),
                            description = stringResource(R.string.settings_glass_background_action_description),
                            selected = bgOn,
                            modifier = itemModifier,
                            onClick = onOpenBackground,
                        )
                    }
                    val presets: @Composable (Modifier) -> Unit = { itemModifier ->
                        Column(itemModifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            GlassPreset.entries.chunked(3).forEach { choices ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    choices.forEach { choice ->
                                        OwnTVButton(
                                            label = glassPresetLabel(choice),
                                            onClick = { onSetPreset(choice) },
                                            style = OwnTVButtonStyle.SECONDARY,
                                            selected = preset == choice,
                                            compact = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            background(Modifier.fillMaxWidth())
                            presets(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            background(Modifier.weight(0.75f).height(86.dp))
                            presets(Modifier.weight(1.25f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            GlassSettingsSection(stringResource(R.string.settings_glass_section_fine_tuning)) {
                GlassTuningRow(
                    title = stringResource(R.string.settings_glass_surface_transparency_title),
                    description = stringResource(R.string.settings_glass_transparency_short_description),
                    value = alphaPercent,
                    minimum = 20,
                    maximum = 100,
                    step = 5,
                    onSet = onSetAlpha,
                )
                GlassSectionDivider()
                GlassTuningRow(
                    title = stringResource(R.string.settings_glass_background_blur_title),
                    description = stringResource(R.string.settings_glass_blur_short_description),
                    value = blurPercent,
                    minimum = 0,
                    maximum = 100,
                    step = 10,
                    onSet = onSetBlur,
                )
                GlassSectionDivider()
                GlassTuningRow(
                    title = stringResource(R.string.settings_glass_highlight_title),
                    description = stringResource(R.string.settings_glass_highlight_short_description),
                    value = highlightPercent,
                    minimum = 0,
                    maximum = 100,
                    step = 5,
                    onSet = onSetHighlight,
                )
            }

            Spacer(Modifier.height(10.dp))
            GlassSettingsSection(stringResource(R.string.settings_glass_section_behavior)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 650.dp
                    val fullTransparencyTile: @Composable (Modifier) -> Unit = { itemModifier ->
                        GlassActionTile(
                            title = stringResource(R.string.settings_glass_full_transparency_short),
                            description = stringResource(R.string.settings_glass_full_transparency_short_description),
                            selected = allowFullTransparency,
                            modifier = itemModifier,
                            onClick = { onSetAllowFullTransparency(!allowFullTransparency) },
                        )
                    }
                    val depthTile: @Composable (Modifier) -> Unit = { itemModifier ->
                        GlassActionTile(
                            title = stringResource(R.string.settings_glass_depth_effects_short),
                            description = stringResource(R.string.settings_glass_depth_effects_short_description),
                            selected = depthEffects,
                            modifier = itemModifier,
                            onClick = { onSetDepthEffects(!depthEffects) },
                        )
                    }
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            fullTransparencyTile(Modifier.fillMaxWidth())
                            depthTile(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            fullTransparencyTile(Modifier.weight(1f))
                            depthTile(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            GlassSettingsSection(stringResource(R.string.settings_glass_apply_to)) {
                val allSelected = scope == ALL_GLASS_SURFACES
                val choices = listOf<Pair<String, GlassSurface?>>(stringResource(R.string.settings_glass_surface_all) to null) +
                    ALL_GLASS_SURFACES.map { glassSurfaceLabel(it) to it }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth < 650.dp) 2 else 4
                    Column {
                        choices.chunked(columns).forEachIndexed { rowIndex, rowChoices ->
                            if (rowIndex > 0) Spacer(Modifier.height(7.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                rowChoices.forEach { (label, surface) ->
                                    val selected = if (surface == null) allSelected else surface in scope
                                    OwnTVButton(
                                        label = label,
                                        onClick = {
                                            if (surface == null) {
                                                onSetScope(GlassConfig(ALL_GLASS_SURFACES).toBitmask())
                                            } else {
                                                val next = if (surface in scope) scope - surface else scope + surface
                                                onSetScope(GlassConfig(next).toBitmask())
                                            }
                                        },
                                        style = OwnTVButtonStyle.SECONDARY,
                                        selected = selected,
                                        compact = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(columns - rowChoices.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                OwnTVButton(
                    stringResource(R.string.settings_glass_reset_balanced),
                    onClick = {
                        onSetPreset(GlassPreset.BALANCED)
                        onSetHighlight((GlassConfig.DEFAULT_HIGHLIGHT_STRENGTH * 100).roundToInt())
                        onSetAllowFullTransparency(false)
                        onSetDepthEffects(true)
                        onSetScope(GlassConfig(ALL_GLASS_SURFACES).toBitmask())
                    },
                    style = OwnTVButtonStyle.SECONDARY,
                )
            }
        }
    }
}

@Composable
private fun GlassSettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = OwnTVTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun GlassActionTile(
    title: String,
    description: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = OwnTVTheme.colors
    FocusableSurface(
        onClick = onClick,
        selected = selected,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        surface = GlassSurface.CARDS,
        contentAlignment = Alignment.CenterStart,
    ) { _ ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(
                stringResource(if (selected) R.string.common_on else R.string.common_off),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GlassTuningRow(
    title: String,
    description: String,
    value: Int,
    minimum: Int,
    maximum: Int,
    step: Int,
    onSet: (Int) -> Unit,
) {
    val colors = OwnTVTheme.colors
    val fraction = ((value - minimum).toFloat() / (maximum - minimum).coerceAtLeast(1)).coerceIn(0f, 1f)
    FocusableSurface(
        onClick = { onSet((value + step).let { if (it > maximum) minimum else it }) },
        modifier = Modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onSet((value - step).coerceAtLeast(minimum)); true }
                    Key.DirectionRight -> { onSet((value + step).coerceAtMost(maximum)); true }
                    else -> false
                }
            },
        shape = RoundedCornerShape(11.dp),
        surface = GlassSurface.CARDS,
        contentAlignment = Alignment.CenterStart,
    ) { _ ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Box(
                Modifier.width(210.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(colors.outlineVariant.copy(alpha = 0.55f)),
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).fillMaxHeight()
                        .background(colors.primary, RoundedCornerShape(3.dp)),
                )
            }
            Text(
                stringResource(R.string.settings_surface_transparency, value),
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(58.dp),
            )
        }
    }
}

@Composable
private fun GlassSectionDivider() {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp)
            .background(OwnTVTheme.colors.outlineVariant.copy(alpha = 0.45f)),
    )
}

/** Compact always-visible sample of the same panel/card/top-bar surfaces controlled below. */
@Composable
private fun GlassEffectPreview() {
    val colors = OwnTVTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondaryContainer.copy(alpha = 0.42f))
            .padding(horizontal = 24.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1.5f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).glass(
                    surface = GlassSurface.PANELS,
                    baseFill = colors.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    interaction = GlassInteraction.SELECTED,
                ),
            )
            Box(
                Modifier.weight(0.9f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).glass(
                    surface = GlassSurface.CARDS,
                    baseFill = colors.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    interaction = GlassInteraction.FOCUSED,
                ),
            )
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp)).glass(
                    surface = GlassSurface.TOPBAR,
                    baseFill = colors.surfaceContainerHighest,
                    shape = RoundedCornerShape(17.dp),
                    interaction = GlassInteraction.FOCUSED,
                ),
            )
        }
    }
}

/**
 * Browsing & lists — six per-section toggles, two for each of Live TV / Movies / Series:
 *
 *  - "Remember last category" (on by default): reopening the section lands on the category you left
 *    rather than All. Live TV has always behaved this way; Movies/Series gained it alongside the toggle.
 *  - "Remember last item" (off by default): each category keeps its own scroll position instead of
 *    resetting to the top. The Live TV one additionally gates the last-focused-channel restore.
 *
 * The separate "App startup -> Last channel" setting is independent of all six.
 */
@Composable
internal fun BrowsingListsDialog(
    catLive: Boolean,
    catMovies: Boolean,
    catSeries: Boolean,
    itemLive: Boolean,
    itemMovies: Boolean,
    itemSeries: Boolean,
    onToggleCatLive: () -> Unit,
    onToggleCatMovies: () -> Unit,
    onToggleCatSeries: () -> Unit,
    onToggleItemLive: () -> Unit,
    onToggleItemMovies: () -> Unit,
    onToggleItemSeries: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OwnTVTheme.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler { onDismiss() }
    Box(
        modifier = Modifier.fillMaxSize().modalScrim().trapAllFocusExit().focusGroup(),
        contentAlignment = Alignment.Center,
    ) {
        com.boxtv.ui.theme.PopupFontTheme {
        // Six toggles + two group headers overflow a 720p panel — dialogPanel already scrolls the body
        // (scroll = true by default), so do NOT add another verticalScroll here.
        Column(
            modifier = Modifier.dialogPanel(width = 520.dp, padding = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.settings_browsing_title), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_browsing_description_full),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))

            // SECONDARY chrome on every row (matching GlassSurfacesDialog): with an accent fill on each
            // "On" row the focused row becomes hard to pick out on a TV. State reads from the ": On/Off"
            // text; focus is carried by the button's own highlight.
            BrowsingGroupLabel(stringResource(R.string.settings_browsing_last_category), stringResource(R.string.settings_browsing_last_category_description))
            OwnTVButton(
                stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_live), stringResource(if (catLive) R.string.common_on else R.string.common_off)), onClick = onToggleCatLive,
                style = OwnTVButtonStyle.SECONDARY,
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            )
            Spacer(Modifier.height(8.dp))
            OwnTVButton(stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_movies), stringResource(if (catMovies) R.string.common_on else R.string.common_off)), onClick = onToggleCatMovies,
                style = OwnTVButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OwnTVButton(stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_series), stringResource(if (catSeries) R.string.common_on else R.string.common_off)), onClick = onToggleCatSeries,
                style = OwnTVButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(18.dp))
            BrowsingGroupLabel(
                stringResource(R.string.settings_browsing_last_item),
                stringResource(R.string.settings_browsing_last_item_description),
            )
            OwnTVButton(stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_live), stringResource(if (itemLive) R.string.common_on else R.string.common_off)), onClick = onToggleItemLive,
                style = OwnTVButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OwnTVButton(stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_movies), stringResource(if (itemMovies) R.string.common_on else R.string.common_off)), onClick = onToggleItemMovies,
                style = OwnTVButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OwnTVButton(stringResource(R.string.settings_section_toggle, stringResource(R.string.settings_history_series), stringResource(if (itemSeries) R.string.common_on else R.string.common_off)), onClick = onToggleItemSeries,
                style = OwnTVButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(20.dp))
            OwnTVButton(stringResource(R.string.settings_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
        }
    }
}

@Composable
private fun BrowsingGroupLabel(title: String, desc: String) {
    val colors = OwnTVTheme.colors
    Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
        modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(2.dp))
    Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
}

@Composable
internal fun glassPresetLabel(preset: GlassPreset): String = stringResource(
    when (preset) {
        GlassPreset.ULTRA_CLEAR -> R.string.settings_glass_preset_ultra_clear
        GlassPreset.CLEAR -> R.string.settings_glass_preset_clear
        GlassPreset.BALANCED -> R.string.settings_glass_preset_balanced
        GlassPreset.TINTED -> R.string.settings_glass_preset_tinted
        GlassPreset.OPAQUE -> R.string.settings_glass_preset_opaque
        GlassPreset.AURORA -> R.string.settings_glass_preset_aurora
        GlassPreset.CUSTOM -> R.string.settings_glass_preset_custom
    },
)

@Composable
private fun glassPresetDescription(preset: GlassPreset): String = stringResource(
    when (preset) {
        GlassPreset.ULTRA_CLEAR -> R.string.settings_glass_preset_ultra_clear_description
        GlassPreset.CLEAR -> R.string.settings_glass_preset_clear_description
        GlassPreset.BALANCED -> R.string.settings_glass_preset_balanced_description
        GlassPreset.TINTED -> R.string.settings_glass_preset_tinted_description
        GlassPreset.OPAQUE -> R.string.settings_glass_preset_opaque_description
        GlassPreset.AURORA -> R.string.settings_glass_preset_aurora_description
        GlassPreset.CUSTOM -> R.string.settings_glass_preset_custom_description
    },
)

/** User-facing label for a glassable surface. */
@Composable
private fun glassSurfaceLabel(s: GlassSurface): String = stringResource(
    when (s) {
        GlassSurface.PANELS -> R.string.settings_glass_surface_panels
        GlassSurface.SIDEBAR -> R.string.settings_glass_surface_sidebar
        GlassSurface.PREVIEW -> R.string.settings_glass_surface_preview
        GlassSurface.DIALOGS -> R.string.settings_glass_surface_dialogs
        GlassSurface.TOPBAR -> R.string.settings_glass_surface_topbar
        GlassSurface.CARDS -> R.string.settings_glass_surface_cards
        GlassSurface.MINI_PLAYER -> R.string.settings_glass_surface_miniplayer
        GlassSurface.PLAYER_CONTROLS -> R.string.settings_glass_surface_player_controls
        GlassSurface.TOASTS -> R.string.settings_glass_surface_toasts
    },
)

/**
 * Advanced per-surface glass scope: one On/Off row per [GlassSurface] plus an "All" master.
 * Changes apply live (persisted via the scope bitmask). Unticking every surface is the same as
 * turning glass off — the helper text says so instead of blocking it.
 */
@Composable
private fun GlassSurfacesDialog(
    scope: Set<GlassSurface>,
    onSetScope: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OwnTVTheme.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler { onDismiss() }
    fun toggled(s: GlassSurface): Int = GlassConfig(if (s in scope) scope - s else scope + s).toBitmask()
    Box(
        modifier = Modifier.fillMaxSize().modalScrim().trapAllFocusExit().focusGroup(),
        contentAlignment = Alignment.Center,
    ) {
        com.boxtv.ui.theme.PopupFontTheme {
        Column(
            modifier = Modifier.dialogPanel(width = 440.dp, padding = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.settings_glass_surfaces), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_glass_surfaces_description),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            // All rows use the SECONDARY chrome: with the accent (PRIMARY) fill on every "On" row the
            // focused row was indistinguishable on TV. State lives in the ": On/Off" text; focus in the
            // button's own focus highlight.
            OwnTVButton(
                if (scope == ALL_GLASS_SURFACES) stringResource(R.string.settings_all_surfaces_on) else stringResource(R.string.settings_all_surfaces_off),
                onClick = {
                    onSetScope(if (scope == ALL_GLASS_SURFACES) 0 else GlassConfig(ALL_GLASS_SURFACES).toBitmask())
                },
                style = OwnTVButtonStyle.SECONDARY,
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            )
            Spacer(Modifier.height(12.dp))
            ALL_GLASS_SURFACES.forEach { s ->
                val on = s in scope
                OwnTVButton(
                    stringResource(R.string.settings_surface_toggle, glassSurfaceLabel(s), stringResource(if (on) R.string.common_on else R.string.common_off)),
                    onClick = { onSetScope(toggled(s)) },
                    style = OwnTVButtonStyle.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(12.dp))
            OwnTVButton(stringResource(R.string.settings_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
        }
    }
}
