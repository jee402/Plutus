package com.pennywiseai.tracker.presentation.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

private const val CLOUD_APP_NAME = "plutus-personal-cloud"
private var cloudFirestore: FirebaseFirestore? = null

private class CloudSession(context: Context) {
    private val config = context.assets.open("plutus-firebase.json").bufferedReader().use {
        JSONObject(it.readText())
    }
    val serverClientId: String = config.getString("serverClientId")
    private val app = FirebaseApp.getApps(context).firstOrNull { it.name == CLOUD_APP_NAME }
        ?: FirebaseApp.initializeApp(
            context.applicationContext,
            FirebaseOptions.Builder()
                .setApiKey(config.getString("apiKey"))
                .setApplicationId(config.getString("appId"))
                .setProjectId(config.getString("projectId"))
                .build(),
            CLOUD_APP_NAME
        )
    val auth: FirebaseAuth = FirebaseAuth.getInstance(app)

    init {
        app.setDataCollectionDefaultEnabled(false)
    }

    val firestore: FirebaseFirestore by lazy {
        cloudFirestore ?: FirebaseFirestore.getInstance(app).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
            cloudFirestore = this
        }
    }
}

@Composable
internal fun PlutusCloudAccountSection() {
    var open by remember { mutableStateOf(false) }
    SectionHeaderV2(title = stringResource(R.string.plutus_cloud_title))
    SettingsGroup {
        SettingsNavItem(
            icon = Icons.Default.AccountCircle,
            title = stringResource(R.string.plutus_cloud_account),
            subtitle = stringResource(R.string.plutus_cloud_setup_subtitle),
            onClick = { open = true },
            position = ListItemPosition.Single
        )
    }
    if (open) {
        CloudAccountDialog(onClose = { open = false })
    }
}

@Composable
private fun CloudAccountDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Only initialise Firebase when the user opens the account dialog.
    val session = remember(context) { runCatching { CloudSession(context) }.getOrNull() }
    var email by remember { mutableStateOf(session?.auth?.currentUser?.email) }
    var uid by remember { mutableStateOf(session?.auth?.currentUser?.uid) }
    val connected = uid != null
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(session) {
        val auth = session?.auth
        val listener = FirebaseAuth.AuthStateListener {
            uid = it.currentUser?.uid
            email = it.currentUser?.email
        }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(stringResource(R.string.plutus_cloud_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.plutus_cloud_auth_only))
                when {
                    session == null -> Text(stringResource(R.string.plutus_cloud_config_error))
                    connected -> {
                        Text(stringResource(R.string.plutus_cloud_account_ready))
                        email?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        uid?.let { owner ->
                            key(owner) {
                                val store = remember(session) { runCatching { session.firestore }.getOrNull() }
                                if (store == null) {
                                    Text(stringResource(R.string.plutus_cloud_config_error))
                                } else {
                                    CloudBackupControls(owner, session.auth, store, busy, onBusy = { busy = it })
                                }
                            }
                        }
                    }
                    busy -> Text(stringResource(R.string.plutus_cloud_working))
                }
                error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (session != null) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val manager = CredentialManager.create(context)
                                if (connected) {
                                    session.auth.signOut()
                                    try {
                                        manager.clearCredentialState(ClearCredentialStateRequest())
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        error = R.string.plutus_cloud_signout_error
                                    }
                                } else {
                                    val option = GetSignInWithGoogleOption.Builder(session.serverClientId).build()
                                    val result = manager.getCredential(
                                        context = context,
                                        request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                                    )
                                    val credential = result.credential
                                    require(credential is CustomCredential &&
                                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                                    val google = GoogleIdTokenCredential.createFrom(credential.data)
                                    session.auth.signInWithCredential(
                                        GoogleAuthProvider.getCredential(google.idToken, null)
                                    ).await()
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: GetCredentialCancellationException) {
                                // The user dismissed the account chooser.
                            } catch (_: Exception) {
                                error = R.string.plutus_cloud_account_error
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text(stringResource(if (connected) R.string.plutus_cloud_sign_out else R.string.plutus_cloud_sign_in))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !busy) {
                Text(stringResource(R.string.plutus_cloud_close))
            }
        }
    )
}
