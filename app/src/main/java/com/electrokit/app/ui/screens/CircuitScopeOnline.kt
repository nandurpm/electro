package com.electrokit.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.electrokit.app.R
import com.electrokit.app.update.UpdateNotifications

/** Only fixed HTTPS destinations; the offline tools never load Web content. */
internal object CircuitScopeOnline {
    /** @property path Fixed path on the official HTTPS host. */
    internal enum class Page(val path: String) { HOME("/"), LAB("/electro/"), ASK("/ask/") }

    internal fun open(context: Context, page: Page) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://circuitscope.pages.dev" + page.path)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.circuitscope_browser_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}

/** The user can decline OS or app-level alerts without losing offline functionality. */
@Composable
internal fun ReleaseNotificationControls(automaticChecks: Boolean) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(UpdateNotifications.enabled(context)) }
    var blocked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        enabled = UpdateNotifications.enabled(context)
        blocked = enabled && !UpdateNotifications.hasPermission(context)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        blocked = !it || !UpdateNotifications.hasPermission(context)
        enabled = it
        UpdateNotifications.setEnabled(context, it)
    }
    TextButton(
        onClick = {
            if (enabled) {
                enabled = false
                blocked = false
                UpdateNotifications.setEnabled(context, false)
            } else if (Build.VERSION.SDK_INT >= 33 && !UpdateNotifications.hasPermission(context)) {
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (UpdateNotifications.hasPermission(context)) {
                enabled = true
                blocked = false
                UpdateNotifications.setEnabled(context, true)
            } else {
                blocked = true
            }
        },
        enabled = automaticChecks || enabled,
    ) {
        Text(stringResource(if (enabled) R.string.release_alerts_disable else R.string.release_alerts_enable))
    }
    if (blocked) {
        Text(stringResource(R.string.release_alerts_denied))
        TextButton({
            try {
                val intent =
                    if (Build.VERSION.SDK_INT >= 26)
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    else
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null))
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.release_alerts_denied, Toast.LENGTH_SHORT).show()
            }
        }) {
            Text(stringResource(R.string.release_alerts_system_settings))
        }
    }
}
