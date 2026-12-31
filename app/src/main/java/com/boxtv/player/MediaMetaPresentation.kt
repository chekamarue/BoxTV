package com.boxtv.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.boxtv.R
import com.boxtv.ui.format.formatSystemTime
import tv.own.owntv.player.MediaMeta

/** Formats semantic metadata at the current Compose/resource boundary. */
@Composable
internal fun MediaMeta.localizedSubtitle(): String? {
    val rewind = rewindStartMs
    return if (rewind != null) {
        stringResource(R.string.content_rewind_at, formatSystemTime(LocalContext.current, rewind))
    } else {
        subtitle
    }
}
