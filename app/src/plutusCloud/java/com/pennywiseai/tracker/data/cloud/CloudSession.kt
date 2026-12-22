package com.pennywiseai.tracker.data.cloud

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import dagger.hilt.android.EntryPointAccessors
import org.json.JSONObject

/** Shared by the foreground controls and background worker; never uses a disk Firestore cache. */
internal class CloudSession private constructor(context: Context) {
    private val config = context.assets.open("plutus-firebase.json").bufferedReader().use {
        JSONObject(it.readText())
    }
    val serverClientId: String = config.getString("serverClientId")
    private val app = FirebaseApp.getApps(context).firstOrNull { it.name == APP_NAME }
        ?: FirebaseApp.initializeApp(
            context.applicationContext,
            FirebaseOptions.Builder()
                .setApiKey(config.getString("apiKey"))
                .setApplicationId(config.getString("appId"))
                .setProjectId(config.getString("projectId"))
                .build(),
            APP_NAME
        )
    val auth: FirebaseAuth = FirebaseAuth.getInstance(app)

    init {
        app.setDataCollectionDefaultEnabled(false)
    }

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(app).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
        }
    }

    fun repository(context: Context): CloudBackupRepository {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, CloudBackupEntryPoint::class.java)
        return CloudBackupRepository(auth, firestore, entry.backupExporter())
    }

    companion object {
        private const val APP_NAME = "plutus-personal-cloud"
        private var instance: CloudSession? = null

        @Synchronized
        fun get(context: Context): CloudSession =
            instance ?: CloudSession(context.applicationContext).also { instance = it }
    }
}
