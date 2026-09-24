package com.example.serena.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.serena.ReminderScheduler
import com.example.serena.data.AppDatabase
import com.example.serena.data.UserEntity
import com.example.serena.data.UserPreferencesEntity
import com.example.serena.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileScreen(
    user: UserEntity,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var dailyGoal by remember { mutableStateOf(15) }
    var remindersEnabled by remember { mutableStateOf(true) }
    var soundsEnabled by remember { mutableStateOf(true) }
    var shareTherapist by remember { mutableStateOf(false) }
    var darkModeEnabled by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch { ReminderScheduler.scheduleNext(context, hour = 20, minute = 0) }
        }
    }

    LaunchedEffect(Unit) {
        val saved = db.userPreferencesDao().get()
        if (saved != null) {
            dailyGoal = saved.dailyGoal
            remindersEnabled = saved.remindersEnabled
            soundsEnabled = saved.soundsEnabled
            shareTherapist = saved.shareTherapist
            darkModeEnabled = saved.darkModeEnabled
        }
        loaded = true
    }

    fun persist() {
        if (!loaded) return
        scope.launch {
            db.userPreferencesDao().save(
                UserPreferencesEntity(
                    dailyGoal = dailyGoal,
                    remindersEnabled = remindersEnabled,
                    soundsEnabled = soundsEnabled,
                    shareTherapist = shareTherapist,
                    darkModeEnabled = darkModeEnabled
                )
            )
        }
    }

    fun onRemindersToggle(enabled: Boolean) {
        remindersEnabled = enabled
        persist()
        if (enabled) {
            val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            if (hasPermission) {
                scope.launch { ReminderScheduler.scheduleNext(context, hour = 20, minute = 0) }
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            ReminderScheduler.cancel(context)
        }
    }

    fun onDarkModeToggle(enabled: Boolean) {
        darkModeEnabled = enabled
        applyTheme(enabled)
        persist()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("TU CUENTA", color = BlueAccent, fontSize = 11.sp)
        Text("Perfil", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(BlueAccent, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(initialsOf(user), color = BgPage, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("${user.firstName} ${user.lastName}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Miembro desde ${memberSince(user.createdAt)}", color = TextSecondary, fontSize = 11.sp)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Text("Datos personales", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            InfoRow("Edad", "${user.age} años")
            InfoRow("Correo", user.email)
            InfoRow("Telefono", user.phone)
            InfoRow("Ciudad", user.city)
            InfoRow("Pais", user.country)
            Spacer(modifier = Modifier.height(10.dp))
            ActionRow(Icons.Filled.Edit, "Editar datos personales", "Nombre, edad, correo, ciudad...") { onEditProfile() }
            Spacer(modifier = Modifier.height(14.dp))
            ActionRow(Icons.Filled.Lock, "Cambiar contrasena", "Actualiza tu clave de acceso") { onChangePassword() }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Meta diaria", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Minutos de practica", color = TextSecondary, fontSize = 11.sp)
                }
                IconButton(onClick = {
                    dailyGoal = (dailyGoal - 5).coerceAtLeast(5)
                    persist()
                }) {
                    Text("-", color = TextSecondary, fontSize = 18.sp)
                }
                Text("$dailyGoal min", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = {
                    dailyGoal = (dailyGoal + 5).coerceAtMost(60)
                    persist()
                }) {
                    Text("+", color = TextSecondary, fontSize = 18.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(Icons.Filled.Notifications, "Recordatorios diarios", "8:00 p. m.", remindersEnabled) { onRemindersToggle(it) }
            Spacer(modifier = Modifier.height(14.dp))
            ToggleRow(Icons.Filled.MusicNote, "Sonidos suaves", "Guia auditiva en ejercicios", soundsEnabled) {
                soundsEnabled = it
                persist()
            }
            Spacer(modifier = Modifier.height(14.dp))
            ToggleRow(Icons.Filled.Chat, "Compartir con terapeuta", "Enviar resumen semanal", shareTherapist) {
                shareTherapist = it
                persist()
            }
            Spacer(modifier = Modifier.height(14.dp))
            ToggleRow(Icons.Filled.WbSunny, "Modo claro", "Cambiar la apariencia de la app", darkModeEnabled.not()) {
                onDarkModeToggle(!it)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgPage, shape = RoundedCornerShape(14.dp))
                .clickable { onLogout() }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Cerrar sesion", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BgPage,
                checkedTrackColor = BlueAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = BgCardIcon
            )
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(80.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

private fun initialsOf(user: UserEntity): String {
    val first = user.firstName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: ""
    val last = user.lastName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: ""
    return "$first$last".ifEmpty { "?" }
}

private fun memberSince(createdAt: Long): String =
    SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("es")).format(Date(createdAt))
