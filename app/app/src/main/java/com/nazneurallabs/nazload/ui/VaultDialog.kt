package com.nazneurallabs.nazload.ui

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.nazneurallabs.nazload.data.Library
import java.security.MessageDigest

/**
 * Vault: a PIN + fingerprint locked view of downloaded files.
 * PIN is stored only as a SHA-256 hash. No recovery: forgetting
 * the PIN means clearing app data (files stay in Downloads).
 */
@Composable
fun VaultDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("nazload_vault", Context.MODE_PRIVATE)
    }
    var hasPin by remember { mutableStateOf(prefs.contains("pin_hash")) }
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("nazload-vault-" + value).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun tryFingerprint() {
        val activity = context as? FragmentActivity ?: return
        val can = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            error = "Fingerprint is not set up on this phone."
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    unlocked = true
                    error = null
                }

                override fun onAuthenticationError(
                    errorCode: Int, errString: CharSequence
                ) {
                    error = errString.toString()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Vault")
                .setSubtitle("Use your fingerprint")
                .setNegativeButtonText("Use PIN")
                .build()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vault 🔒", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column {
                if (unlocked) {
                    var refresh by remember { mutableStateOf(0) }
                    var adding by remember { mutableStateOf(false) }
                    val selected = remember {
                        androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
                    }
                    var vaultTab by remember { mutableStateOf("Video") }
                    val all = remember(refresh) { Library.load(context) }
                    val items = all.filter { it.inVault }.filter {
                        when (vaultTab) {
                            "Music" -> it.qualityLabel
                                .startsWith("MP3", true)
                            "Photo" -> it.qualityLabel
                                .startsWith("Image", true)
                            else -> !it.qualityLabel
                                .startsWith("MP3", true) &&
                                !it.qualityLabel
                                    .startsWith("Image", true)
                        }
                    }
                    val outside = all.filter { !it.inVault }
                    Text(
                        "Private folder — files here won't be " +
                            "seen in Play tab.",
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row {
                        listOf("Video", "Music", "Photo")
                            .forEach { t ->
                                TextButton(onClick = { vaultTab = t }) {
                                    Text(
                                        t,
                                        fontWeight = if (vaultTab == t)
                                            androidx.compose.ui.text
                                                .font.FontWeight.Bold
                                        else null,
                                        color = if (vaultTab == t)
                                            NazOrange
                                        else androidx.compose.material3.MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    )
                                }
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row {
                        Button(
                            onClick = { adding = !adding },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NazOrange
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text(if (adding) "Done" else "+ LOCK") }
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        if (items.isNotEmpty()) {
                            TextButton(onClick = {
                                val ids = selected.filterValues { it }.keys
                                val targets = if (ids.isEmpty()) items
                                else items.filter { it.id in ids }
                                targets.forEach {
                                    Library.add(
                                        context, it.copy(inVault = false)
                                    )
                                }
                                selected.clear()
                                refresh++
                            }) {
                                Text(
                                    if (selected.values.any { it })
                                        "Move out selected"
                                    else "Move out all"
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (adding) {
                        if (outside.isEmpty()) Text(
                            "Nothing outside to add.", fontSize = 13.sp
                        )
                        outside.forEach { item ->
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment =
                                    androidx.compose.ui.Alignment
                                        .CenterVertically
                            ) {
                                Text(
                                    item.title, fontSize = 13.sp,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    Library.add(
                                        context, item.copy(inVault = true)
                                    )
                                    refresh++
                                }) { Text("Add") }
                            }
                        }
                    } else {
                        if (items.isEmpty()) Text(
                            "Empty. Tap + Add to bring files in.",
                            fontSize = 13.sp
                        )
                        items.forEach { item ->
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment =
                                    androidx.compose.ui.Alignment
                                        .CenterVertically
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = selected[item.id] == true,
                                    onCheckedChange = {
                                        selected[item.id] = it
                                    }
                                )
                                ThumbImage(
                                    item.thumbnailUrl,
                                    item.qualityLabel
                                        .startsWith("MP3", true)
                                )
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text(
                                    item.title, fontSize = 13.sp,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    val uri = if (item.filePath
                                            .startsWith("content://")
                                    ) android.net.Uri.parse(item.filePath)
                                    else androidx.core.content.FileProvider
                                        .getUriForFile(
                                            context,
                                            context.packageName +
                                                ".fileprovider",
                                            java.io.File(item.filePath)
                                        )
                                    val type = when {
                                        item.qualityLabel
                                            .startsWith("Image", true) ->
                                            "image/*"
                                        item.qualityLabel
                                            .startsWith("MP3", true) ->
                                            "audio/*"
                                        else -> "video/*"
                                    }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent
                                                    .ACTION_VIEW
                                            ).setDataAndType(uri, type)
                                                .addFlags(
                                                    android.content.Intent
                                                        .FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                        )
                                    }
                                }) { Text("View") }
                            }
                        }
                    }
                } else {
                    Text(
                        if (hasPin) "Enter your PIN or use fingerprint."
                        else "Set a 4-digit PIN for the Vault. " +
                            "Fingerprint unlock works after that. " +
                            "There is no PIN recovery.",
                        fontSize = 13.5.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (!hasPin) {
                                if (pin.length < 4) {
                                    error = "PIN must be at least 4 digits."
                                } else {
                                    prefs.edit()
                                        .putString("pin_hash", hash(pin))
                                        .apply()
                                    hasPin = true
                                    unlocked = true
                                    error = null
                                }
                            } else if (hash(pin) ==
                                prefs.getString("pin_hash", "")
                            ) {
                                unlocked = true
                                error = null
                            } else {
                                error = "Wrong PIN."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NazOrange
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (hasPin) "Unlock" else "Set PIN & open",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (hasPin) {
                        TextButton(
                            onClick = { tryFingerprint() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Use fingerprint") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
