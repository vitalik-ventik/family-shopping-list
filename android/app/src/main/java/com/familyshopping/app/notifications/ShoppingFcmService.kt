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
        val msgType = data["type"]
        if (msgType != "new_item" && msgType != "new_items_batch") return

        val config = prefs.getFirebaseConfig()
        val configuredGroup = config.groupId.trim().ifBlank { "my-family" }
        val payloadGroup = data["groupId"]?.trim().orEmpty()
        if (payloadGroup.isNotEmpty() && payloadGroup != configuredGroup) {
            return
        }

        val groupKey = if (config.projectId.isNotBlank()) "${config.projectId.trim()}_$configuredGroup" else ""
        val knownIds = if (groupKey.isNotEmpty()) prefs.getKnownItemIds(groupKey) else emptySet()

        if (msgType == "new_items_batch") {
            val rawJson = data["itemsJson"]?.trim().orEmpty()
            if (rawJson.isEmpty()) return
            val batchItems = mutableListOf<ShoppingItem>()
            val newIds = mutableListOf<String>()
            try {
                val array = org.json.JSONArray(rawJson)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val id = obj.optString("id", "").trim()
                    if (id.isNotEmpty()) {
                        if (id in knownIds) continue
                        newIds.add(id)
                    }
                    batchItems.add(
                        ShoppingItem(
                            id = id.ifEmpty { "fcm_${System.currentTimeMillis()}_$i" },
                            title = title,
                            categoryId = obj.optString("categoryId", "").trim(),
                            quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
                            unit = obj.optString("unit", "pcs").ifBlank { "pcs" },
                            note = obj.optString("note", "").trim().takeIf { it.isNotEmpty() },
                            urgent = obj.optBoolean("urgent", false),
                            addedBy = null
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse batch FCM payload", e)
                return
            }

            if (groupKey.isNotEmpty() && newIds.isNotEmpty()) {
                prefs.addKnownItemIds(groupKey, newIds)
            }
            if (batchItems.isNotEmpty()) {
                ShoppingNotifier.showNewItemsNotification(applicationContext, batchItems)
            }
            return
        }

        val itemTitle = data["itemTitle"]?.trim().orEmpty()
        if (itemTitle.isEmpty()) return

        val itemId = data["itemId"]?.trim().orEmpty()

        if (itemId.isNotEmpty() && groupKey.isNotEmpty()) {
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
