package com.orqen.harness.ui

import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.orqen.harness.R
import com.orqen.harness.runtime.isOfficialAntigravityOAuthUrl

internal fun launchAntigravityBrowser(context: Context, url: String): Int? {
    if (!isOfficialAntigravityOAuthUrl(url)) return R.string.agy_browser_invalid
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (_: ActivityNotFoundException) {
        R.string.agy_browser_missing
    } catch (_: SecurityException) {
        R.string.agy_browser_restricted
    } catch (_: RuntimeException) {
        R.string.vm_browser_open_failed_signin
    }
}

@Composable
internal fun AntigravityOpenBrowserButton(url: String) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            launchAntigravityBrowser(context, url)?.let { error ->
                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.agy_reopen_google_browser)) }
}

@Composable
internal fun AntigravityCancelLoginButton(onCancel: () -> Unit) {
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.agy_cancel_login))
    }
}
