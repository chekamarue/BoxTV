package com.boxtv.features.update

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.boxtv.R
import com.boxtv.features.update.BoxTVUpdateManager

@Composable
internal fun updateFailureText(failure: BoxTVUpdateManager.Failure): String = when (failure) {
    is BoxTVUpdateManager.Failure.CheckHttp -> stringResource(R.string.update_failed_check_http, failure.code.toString())
    BoxTVUpdateManager.Failure.NoCompatibleApk -> stringResource(R.string.update_no_compatible_apk)
    BoxTVUpdateManager.Failure.InvalidReleaseResponse -> stringResource(R.string.update_invalid_release_response)
    BoxTVUpdateManager.Failure.CheckNetwork -> stringResource(R.string.update_failed_check)
    is BoxTVUpdateManager.Failure.DownloadHttp -> stringResource(R.string.update_failed_download_http, failure.code.toString())
    BoxTVUpdateManager.Failure.EmptyDownload -> stringResource(R.string.update_empty_download)
    BoxTVUpdateManager.Failure.DownloadNetwork -> stringResource(R.string.update_failed_download)
    BoxTVUpdateManager.Failure.Install -> stringResource(R.string.update_install_failed)
    is BoxTVUpdateManager.Failure.NotEnoughSpace -> stringResource(
        R.string.update_not_enough_space,
        Formatter.formatShortFileSize(LocalContext.current, failure.requiredBytes),
    )
    BoxTVUpdateManager.Failure.DamagedDownload -> stringResource(R.string.update_damaged_download)
    BoxTVUpdateManager.Failure.SignatureMismatch -> stringResource(R.string.update_signature_mismatch)
    // The installer's own wording names the real cause when it gives one; fall back when it doesn't.
    is BoxTVUpdateManager.Failure.InstallRejected -> failure.message
        ?.let { stringResource(R.string.update_install_rejected, it) }
        ?: stringResource(R.string.update_install_failed)
}
