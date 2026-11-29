package com.familyshopping.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyshopping.app.data.model.Category
import com.familyshopping.app.data.model.NotificationSchedule
import com.familyshopping.app.ui.AppStrings
import com.familyshopping.app.ui.theme.LocalAppExtendedColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScheduleScreen(
    schedules: List<NotificationSchedule>,
    categories: List<Category>,
    lang: String,
    notificationsEnabled: Boolean,
    onChangeNotificationsEnabled: (Boolean) -> Unit,
    onToggleSchedule: (NotificationSchedule) -> Unit,
    onSaveSchedule: (NotificationSchedule) -> Unit,
    onTestScheduleNow: (NotificationSchedule) -> Unit,
    onBack: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val extended = LocalAppExtendedColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.remindersTitle(lang), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = extended.fabContainer,
                contentColor = extended.fabContent
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add schedule")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = extended.cardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = AppStrings.notificationsEnabledLabel(lang),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = extended.titleText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = AppStrings.notificationsEnabledDesc(lang),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = extended.mutedText
                            )
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = onChangeNotificationsEnabled
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = extended.titleText)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = AppStrings.remindersDesc(lang),
                            fontSize = 12.sp,
                            color = extended.mutedText
                        )
                    }
                }
            }

            items(schedules, key = { it.id }) { schedule ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = extended.cardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (extended.isDark) 0.dp else 1.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    schedule.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = extended.titleText
                                )
                                Text(
                                    text = schedule.time,
                                    fontSize = 13.sp,
                                    color = extended.accentSuccess,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = schedule.active,
                                onCheckedChange = { onToggleSchedule(schedule) }
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        val catSummary = if (schedule.categoryIds.isEmpty()) {
                            AppStrings.allCategories(lang)
                        } else {
                            schedule.categoryIds.joinToString(", ") { id ->
                                categories.find { it.id == id }?.let { AppStrings.categoryName(it, lang) } ?: id
                            }
                        }
                        Text(
                            text = catSummary,
                            fontSize = 12.sp,
                            color = extended.subtleText
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onTestScheduleNow(schedule) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AppStrings.checkNowBtn(lang), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateScheduleDialog(
            categories = categories,
            lang = lang,
            onDismiss = { showCreateDialog = false },
            onSave = { title, time, selectedCats ->
                val newSchedule = NotificationSchedule(
                    id = "sched_${System.currentTimeMillis()}",
                    title = title,
                    time = time,
                    categoryIds = selectedCats,
                    active = true
                )
                onSaveSchedule(newSchedule)
                showCreateDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateScheduleDialog(
    categories: List<Category>,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("Shopping Reminder") }
    var time by remember { mutableStateOf("17:30") }
    val selectedCategoryIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppStrings.remindersTitle(lang), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Time (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategoryIds.contains(cat.id)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isSelected) selectedCategoryIds.remove(cat.id)
                                else selectedCategoryIds.add(cat.id)
                            },
                            label = { Text("${cat.icon} ${AppStrings.categoryName(cat, lang)}", fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title.trim(), time.trim().ifBlank { "17:30" }, selectedCategoryIds.toList())
                    }
                }
            ) {
                Text(AppStrings.saveBtn(lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.cancelButton(lang))
            }
        }
    )
}
