package com.electrokit.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.electrokit.app.R

/** Present the immutable, validated URL. Dismissal never opens or copies anything. */
@Composable
internal fun CircuitScopeReferenceDialog(reference: String, onOpen: () -> Unit, onCopy: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.circuit_external_title)) },
        text = {
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.circuit_external_message))
                Text(reference, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
            }
        },
        confirmButton = { TextButton(onClick = onOpen) { Text(stringResource(R.string.circuit_external_open)) } },
        dismissButton = {
            Column {
                TextButton(onClick = onCopy) { Text(stringResource(R.string.circuit_external_copy)) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.circuit_external_cancel)) }
            }
        },
    )
}

/** Build a fresh HTTPS VIEW intent, never parse a URL into an arbitrary intent. */
internal fun circuitScopeReferenceIntent(reference: String): Intent? {
    val url = externalCircuitScopeReference(reference) ?: return null
    return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
}

/** Send only the URL to an OS-selected handler after native confirmation. */
internal fun openCircuitScopeReference(context: Context, reference: String): Boolean {
    val intent = circuitScopeReferenceIntent(reference) ?: return false
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.circuit_external_open_failed, Toast.LENGTH_SHORT).show()
        false
    } catch (_: SecurityException) {
        Toast.makeText(context, R.string.circuit_external_open_failed, Toast.LENGTH_SHORT).show()
        false
    }
}

/** Copy plain text, not an Intent or a URI grant. Do not read or log the clipboard. */
internal fun circuitScopeReferenceClip(reference: String): ClipData? {
    val url = externalCircuitScopeReference(reference) ?: return null
    return ClipData.newPlainText("CircuitScope reference", url).apply {
        description.extras = PersistableBundle().apply {
            // Android 13+ hides the clipboard preview when this flag is set.
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
}

/** Clipboard write is opt-in; keep the prompt available if the write fails. */
internal fun copyCircuitScopeReference(context: Context, reference: String): Boolean {
    val clip = circuitScopeReferenceClip(reference) ?: return false
    return try {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            Toast.makeText(context, R.string.circuit_external_copy_failed, Toast.LENGTH_SHORT).show()
            false
        } else {
            clipboard.setPrimaryClip(clip)
            if (Build.VERSION.SDK_INT < 33) {
                Toast.makeText(context, R.string.circuit_external_copied, Toast.LENGTH_SHORT).show()
            }
            true
        }
    } catch (_: SecurityException) {
        Toast.makeText(context, R.string.circuit_external_copy_failed, Toast.LENGTH_SHORT).show()
        false
    }
}
