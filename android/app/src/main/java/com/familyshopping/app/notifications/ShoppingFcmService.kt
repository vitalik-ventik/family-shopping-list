package com.familyshopping.app.notifications

import android.util.Log
import com.familyshopping.app.data.local.PreferencesManager
import com.familyshopping.app.data.model.ShoppingItem
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class ShoppingFcmService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "ShoppingFcmService"
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val prefs = PreferencesManager(applicationContext)
        prefs.setFcmToken(token)

        val config = prefs.getFirebaseConfig()
        val apiKey = config.apiKey.trim()
        val projectId = config.projectId.trim()
        val appId = config.appId.trim()
        val groupId = config.groupId.trim().ifBlank { "my-family" }

        if (!config.isConfigured || apiKey.isBlank() || projectId.isBlank() || appId.isBlank()) {
            return
        }

        try {
            val appName = "app_${projectId}_$groupId"
            val app = try {
                FirebaseApp.getInstance(appName)
            } catch (_: IllegalStateException) {
                val senderId = config.messagingSenderId.trim()
                    .ifBlank { appId.split(":").getOrNull(1).orEmpty().trim() }
                val optionsBuilder = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                    .setApplicationId(appId)
                if (config.storageBucket.isNotBlank()) {
                    optionsBuilder.setStorageBucket(config.storageBucket.trim())
                }
                if (senderId.isNotBlank()) {
                    optionsBuilder.setGcmSenderId(senderId)
                }
                FirebaseApp.initializeApp(applicationContext, optionsBuilder.build(), appName)
            }

            val firestore = FirebaseFirestore.getInstance(app)
            val deviceId = prefs.getOrCreateDeviceId()
            firestore.collection("family_groups")
                .document(groupId)
                .collection("devices")
                .document(deviceId)
                .set(
                    mapOf(
                        "token" to token,
                        "enabled" to prefs.getNotificationsEnabled(),
                        "platform" to "android",
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync refreshed FCM token to Firestore", e)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val prefs = PreferencesManager(applicationContext)
        if (!prefs.getNotificationsEnabled()) return

        val data = remoteMessage.data
        if (data["type"] != "new_item") return

        val config = prefs.getFirebaseConfig()
        val configuredGroup = config.groupId.trim().ifBlank { "my-family" }
        val payloadGroup = data["groupId"]?.trim().orEmpty()
        if (payloadGroup.isNotEmpty() && payloadGroup != configuredGroup) {
            return
        }

        val itemTitle = data["itemTitle"]?.trim().orEmpty()
        if (itemTitle.isEmpty()) return

        val itemId = data["itemId"]?.trim().orEmpty()
        val groupKey = if (config.projectId.isNotBlank()) "${config.projectId.trim()}_$configuredGroup" else ""

        if (itemId.isNotEmpty() && groupKey.isNotEmpty()) {
            val knownIds = prefs.getKnownItemIds(groupKey)
            if (itemId in knownIds) {
                return
            }
            prefs.addKnownItemIds(groupKey, listOf(itemId))
        }

        val item = ShoppingItem(
            id = itemId.ifEmpty { "fcm_${System.currentTimeMillis()}" },
            title = itemTitle,
            categoryId = data["categoryId"]?.trim().orEmpty(),
            quantity = data["quantity"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            unit = data["unit"]?.takeIf { it.isNotBlank() } ?: "pcs",
            note = data["note"]?.trim()?.takeIf { it.isNotEmpty() },
            urgent = data["urgent"] == "true",
            addedBy = null
        )

        ShoppingNotifier.showNewItemsNotification(applicationContext, listOf(item))
    }
}
