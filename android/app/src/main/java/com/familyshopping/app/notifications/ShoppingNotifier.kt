package com.familyshopping.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.familyshopping.app.MainActivity
import com.familyshopping.app.R
import com.familyshopping.app.data.local.PreferencesManager
import com.familyshopping.app.data.model.Category
import com.familyshopping.app.data.model.ShoppingItem
import com.familyshopping.app.ui.AppStrings

object ShoppingNotifier {
    const val CHANNEL_ID = "shopping_updates_channel_v3"
    private const val LEGACY_CHANNEL_ID = "shopping_updates_channel"
    private const val LEGACY_CHANNEL_ID_V2 = "shopping_updates_channel_v2"
    private const val CHANNEL_NAME = "FamilyCart Updates"

    fun showNewItemsNotification(context: Context, newItems: List<ShoppingItem>) {
        if (newItems.isEmpty()) return
        val prefs = PreferencesManager(context)
        if (!prefs.getNotificationsEnabled()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val soundUri = Uri.parse("android.resource://${context.packageName}/${R.raw.familycart_chime}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID_V2)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant notifications when family members add shopping items"
                enableVibration(true)
                setSound(soundUri, audioAttributes)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val lang = prefs.getLanguage()
        val categoryMap = prefs.getCachedCategories().associateBy { it.id }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun formatItemDetails(item: ShoppingItem): String {
            val notePart = item.note?.trim()?.takeIf { it.isNotEmpty() }
            val catName = item.categoryId.trim().takeIf { it.isNotEmpty() }?.let { catId ->
                val cat = categoryMap[catId] ?: Category(id = catId, name = "")
                AppStrings.categoryName(cat, lang).takeIf { it.isNotBlank() && it != catId }
                    ?: categoryMap[catId]?.name?.takeIf { it.isNotBlank() }
            }
            val unitText = AppStrings.unitLabel(item.unit.ifBlank { "pcs" }, lang)
            val qtyPart = if (unitText.isNotBlank()) "${item.quantity} $unitText" else "${item.quantity}"
            return listOfNotNull(notePart, catName, qtyPart).joinToString(" · ")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_shopping)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (newItems.size == 1) {
            val item = newItems.first()
            val title = AppStrings.newItemNotificationTitleSingle(lang, item.title)
            val details = formatItemDetails(item)
            builder
                .setContentTitle(title)
                .setContentText(details)
                .setStyle(NotificationCompat.BigTextStyle().bigText(details))
        } else {
            val title = AppStrings.newItemNotificationTitleMultiple(lang, newItems.size)
            val formattedLines = newItems.map { item ->
                val details = formatItemDetails(item)
                val urgentMark = if (item.urgent) "! " else ""
                if (details.isNotEmpty()) "$urgentMark${item.title} — $details" else "$urgentMark${item.title}"
            }
            val summaryText = formattedLines.take(3).joinToString(", ") +
                if (formattedLines.size > 3) " " + AppStrings.newItemNotificationMore(lang, formattedLines.size - 3) else ""

            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
            formattedLines.take(6).forEach { inbox.addLine("• $it") }
            if (formattedLines.size > 6) {
                inbox.setSummaryText(AppStrings.newItemNotificationMore(lang, formattedLines.size - 6))
            }
            builder
                .setContentTitle(title)
                .setContentText(summaryText)
                .setStyle(inbox)
        }

        val notificationId = 4000 + ((System.currentTimeMillis() % 5000).toInt())
        notificationManager.notify(notificationId, builder.build())
    }
}
