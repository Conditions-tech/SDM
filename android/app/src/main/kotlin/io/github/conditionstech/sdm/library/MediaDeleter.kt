package io.github.conditionstech.sdm.library

import android.app.RecoverableSecurityException
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** One file to delete for good: its MediaStore uri and the name shown when asking. */
data class DeleteTarget(val uri: String, val name: String)

/**
 * Permanently deletes media files (songs, videos, downloads). On Android 11+ Android itself asks
 * "Allow SDM to delete…?" (MediaStore.createDeleteRequest), which works for any app's files; on
 * Android 10 SDM asks first, then Android may ask again for files other apps made. Only uris that
 * MediaStore gave SDM are deleted, never a path. [onDeleted] runs after a confirmed delete.
 */
@Composable
fun rememberMediaDeleter(onDeleted: (DeleteTarget) -> Unit): (DeleteTarget) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<DeleteTarget?>(null) }
    var asking by remember { mutableStateOf<DeleteTarget?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val target = pending
        pending = null
        if (target == null || result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        // Android 10: the user allowed access; delete now. Android 11+: already deleted.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) runCatching { context.contentResolver.delete(Uri.parse(target.uri), null, null) }
        onDeleted(target)
    }

    fun deleteNow(target: DeleteTarget) {
        val uri = Uri.parse(target.uri)
        if (uri.scheme != "content") return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pending = target
            val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
            launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            return
        }
        try {
            context.contentResolver.delete(uri, null, null)
            onDeleted(target)
        } catch (e: RecoverableSecurityException) {
            pending = target
            launcher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
        } catch (_: SecurityException) {
        }
    }

    asking?.let { target ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Delete permanently?") },
            text = { Text("“${target.name}” will be deleted from your phone. This can't be undone.") },
            confirmButton = { TextButton(onClick = { asking = null; deleteNow(target) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Cancel") } },
        )
    }
    return { target -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) deleteNow(target) else asking = target }
}
