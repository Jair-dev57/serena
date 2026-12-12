package com.example.serena.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.serena.ReminderScheduler
import com.example.serena.TipScheduler
import com.example.serena.data.AppDatabase
import com.example.serena.data.ProfilePhotoStore
import com.example.serena.data.ProgressCalculator
import com.example.serena.data.UserEntity
import com.example.serena.data.UserPreferencesEntity
import com.example.serena.ui.components.UserAvatar
import com.example.serena.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileScreen(
    user: UserEntity,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onUserUpdated: (UserEntity) -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
    onRepeatWelcome: (() -> Unit)? = null,
    serverUrl: String = "",
    onChangeServer: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    // Se guarda la entidad completa y se modifica con copy(), asi los campos nuevos nunca se pierden.
    var prefs by remember { mutableStateOf(UserPreferencesEntity()) }
    var loaded by remember { mutableStateOf(false) }
    var streakDays by remember { mutableStateOf(0) }
    var totalMinutes by remember { mutableStateOf(0) }
    var totalSessions by remember { mutableStateOf(0) }
    var timePickerFor by remember { mutableStateOf<String?>(null) } // "reminder" | "tip" | "mission"
    var missionTimeTick by remember { mutableStateOf(0) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) afterPermission?.invoke()
        afterPermission = null
    }

    /** Pide permiso de notificaciones (Android 13+) solo si hace falta y luego ejecuta la accion. */
    fun withNotificationPermission(action: () -> Unit) {
        val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            action()
        } else {
            afterPermission = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var photoError by remember { mutableStateOf<String?>(null) }
    var showPhotoMenu by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    runCatching { ProfilePhotoStore.save(context, user.id, uri, user.photoPath) }.getOrNull()
                }
                if (path != null) {
                    db.userDao().updatePhoto(user.id, path)
                    photoError = null
                    onUserUpdated(user.copy(photoPath = path))
                } else {
                    photoError = "No se pudo cargar la imagen"
                }
            }
        }
    }

    fun pickPhoto() {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun removePhoto() {
        scope.launch {
            withContext(Dispatchers.IO) { ProfilePhotoStore.delete(user.photoPath) }
            db.userDao().updatePhoto(user.id, null)
            onUserUpdated(user.copy(photoPath = null))
        }
    }

    LaunchedEffect(Unit) {
        db.userPreferencesDao().get()?.let { prefs = it }
        val sessions = db.practiceSessionDao().getAll()
        streakDays = ProgressCalculator.getStreakDays(sessions)
        totalMinutes = sessions.sumOf { it.durationMinutes }
        totalSessions = sessions.size
        loaded = true
    }

    fun update(change: (UserPreferencesEntity) -> UserPreferencesEntity) {
        if (!loaded) return
        val updated = change(prefs)
        prefs = updated
        scope.launch { db.userPreferencesDao().save(updated) }
    }

    fun onRemindersToggle(enabled: Boolean) {
        update { it.copy(remindersEnabled = enabled) }
        if (enabled) {
            withNotificationPermission {
                scope.launch { ReminderScheduler.scheduleNext(context, prefs.reminderHour, prefs.reminderMinute) }
            }
        } else {
            ReminderScheduler.cancel(context)
        }
    }

    fun onTipsToggle(enabled: Boolean) {
        update { it.copy(dailyTipsEnabled = enabled) }
        if (enabled) {
            withNotificationPermission {
                scope.launch { TipScheduler.scheduleNext(context, prefs.tipHour, prefs.tipMinute) }
            }
        } else {
            TipScheduler.cancel(context)
        }
    }

    fun onReminderTimeChange(hour: Int, minute: Int) {
        update { it.copy(reminderHour = hour, reminderMinute = minute) }
        if (prefs.remindersEnabled) {
            scope.launch { ReminderScheduler.scheduleNext(context, hour, minute) }
        }
    }

    fun onTipTimeChange(hour: Int, minute: Int) {
        update { it.copy(tipHour = hour, tipMinute = minute) }
        if (prefs.dailyTipsEnabled) {
            scope.launch { TipScheduler.scheduleNext(context, hour, minute) }
        }
    }

    fun onDarkModeToggle(enabled: Boolean) {
        applyTheme(enabled)
        update { it.copy(darkModeEnabled = enabled) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        if (onBack != null) {
            Text(
                "< Volver",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable { onBack() }
                    .padding(bottom = 8.dp)
            )
        }
        Text("Perfil", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        // Encabezado: avatar, nombre y estadisticas
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.clickable {
                    // Sin foto abre la galeria; con foto muestra Cambiar / Quitar
                    if (user.photoPath == null) pickPhoto() else showPhotoMenu = true
                }) {
                    UserAvatar(user = user, size = 64.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .background(BgCardIcon, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = "Cambiar foto", tint = BlueAccent, modifier = Modifier.size(13.dp))
                    }
                    DropdownMenu(
                        expanded = showPhotoMenu,
                        onDismissRequest = { showPhotoMenu = false },
                        containerColor = BgCard
                    ) {
                        DropdownMenuItem(
                            text = { Text("Cambiar foto", color = TextPrimary, fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = BlueAccent) },
                            onClick = {
                                showPhotoMenu = false
                                pickPhoto()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Quitar foto", color = RedChallenging, fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = RedChallenging) },
                            onClick = {
                                showPhotoMenu = false
                                removePhoto()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("${user.firstName} ${user.lastName}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Miembro desde ${memberSince(user.createdAt)}", color = TextSecondary, fontSize = 11.sp)
                }
            }
            if (photoError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(photoError ?: "", color = RedChallenging, fontSize = 11.sp)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("$streakDays", "días de racha", OrangeStreak, Modifier.weight(1f))
                StatBox("$totalMinutes", "minutos", BlueAccent, Modifier.weight(1f))
                StatBox("$totalSessions", "sesiones", GreenSuccess, Modifier.weight(1f))
            }
        }

        SectionTitle("Mi práctica")
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Flag, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Meta diaria", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Minutos de práctica", color = TextSecondary, fontSize = 11.sp)
                }
                IconButton(onClick = { update { it.copy(dailyGoal = (it.dailyGoal - 5).coerceAtLeast(5)) } }) {
                    Text("-", color = TextSecondary, fontSize = 18.sp)
                }
                Text("${prefs.dailyGoal} min", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { update { it.copy(dailyGoal = (it.dailyGoal + 5).coerceAtMost(60)) } }) {
                    Text("+", color = TextSecondary, fontSize = 18.sp)
                }
            }
        }

        SectionTitle("Recordatorios")
        // Un solo bloque: aviso de la mañana, aviso de la noche y los días (los mismos para los dos)
        var missionOn by remember { mutableStateOf(com.example.serena.MissionReminder.enabled(context)) }
        val missionTime = remember(missionTimeTick) { com.example.serena.MissionReminder.hour(context) to com.example.serena.MissionReminder.minute(context) }
        var days by remember { mutableStateOf(ReminderScheduler.days(context)) }
        SectionCard {
            ToggleRow(Icons.Filled.WbSunny, "Misión de hoy", "En la mañana, con el consejo del día", missionOn) { on ->
                if (on) withNotificationPermission { missionOn = true; com.example.serena.MissionReminder.setEnabled(context, true) }
                else { missionOn = false; com.example.serena.MissionReminder.setEnabled(context, false) }
            }
            if (missionOn) {
                RowSpacer()
                ActionRow(Icons.Filled.Schedule, "Hora", ReminderScheduler.formatTime(missionTime.first, missionTime.second)) {
                    timePickerFor = "mission"
                }
                TryLink {
                    withNotificationPermission {
                        com.example.serena.MissionReminder.show(context, com.example.serena.data.Missions.current(context)?.text ?: "Así se verá tu misión de cada mañana.")
                    }
                }
            }
            RowSpacer()
            ToggleRow(Icons.Filled.Notifications, "Recordarme practicar", "En la noche, solo si no practicaste", prefs.remindersEnabled) {
                onRemindersToggle(it)
            }
            if (prefs.remindersEnabled) {
                RowSpacer()
                ActionRow(Icons.Filled.Schedule, "Hora", ReminderScheduler.formatTime(prefs.reminderHour, prefs.reminderMinute)) {
                    timePickerFor = "reminder"
                }
                TryLink { withNotificationPermission { com.example.serena.ReminderReceiver.showNow(context) } }
            }
            RowSpacer()
            DaysRow(days) { d ->
                days = d
                ReminderScheduler.setDays(context, d)
                com.example.serena.MissionReminder.setDays(context, d)
                scope.launch { ReminderScheduler.scheduleNext(context) }
            }
        }

        SectionTitle("Voz de Seri")
        SectionCard {
            // Kokoro: voz natural hecha en el servidor de tu PC. Sin servidor, Seri usa la voz del teléfono.
            var voiceChoice by remember { mutableStateOf(com.example.serena.audio.KokoroVoice.choice(context)) }
            val sample = remember { com.example.serena.audio.SeriVoice(context) }
            DisposableEffect(Unit) { onDispose { sample.shutdown() } }
            val options = com.example.serena.audio.KokoroVoice.VOICES.map { it.first to it.second } +
                (com.example.serena.audio.KokoroVoice.PHONE to "Teléfono")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (code, label) ->
                    val on = code == voiceChoice
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (on) BlueAccent else BgCardIcon, RoundedCornerShape(12.dp))
                            .clickable {
                                voiceChoice = code
                                com.example.serena.audio.KokoroVoice.setChoice(context, code)
                                sample.speak("Hola, soy Seri. Así sueno con esta voz.")
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (on) BgPage else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                when {
                    voiceChoice == com.example.serena.audio.KokoroVoice.PHONE -> "La voz que trae tu teléfono. Funciona sin servidor."
                    com.example.serena.audio.KokoroVoice.isEleven(voiceChoice) ->
                        "Voz de ElevenLabs (" + com.example.serena.audio.KokoroVoice.elevenName(context) + "). Cada frase se pide una sola vez y queda guardada. " +
                            "En Conversar y la llamada Seri usa Kokoro (" + (com.example.serena.audio.KokoroVoice.VOICES.firstOrNull { it.first == com.example.serena.audio.KokoroVoice.backup(context) }?.second ?: "Dora") + ") para no gastar la cuota."
                    else -> "Voz natural (Kokoro). Necesita el servidor de tu PC encendido; si no está, Seri usa la voz del teléfono. Las frases ya escuchadas quedan guardadas."
                },
                color = TextSecondary, fontSize = 11.sp
            )

            // ElevenLabs: voces de tu cuenta y cuánto va de la cuota del mes (lo pregunta al servidor)
            var eleven by remember { mutableStateOf<com.example.serena.audio.KokoroVoice.ElevenStatus?>(null) }
            var elevenAsked by remember { mutableStateOf(false) }
            var elevenRefresh by remember { mutableStateOf(0) }
            LaunchedEffect(elevenRefresh) {
                eleven = withContext(Dispatchers.IO) { com.example.serena.audio.KokoroVoice.elevenStatus(context) }
                elevenAsked = true
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("ElevenLabs", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            val st = eleven
            when {
                !elevenAsked -> Text("Preguntando al servidor...", color = TextSecondary, fontSize = 11.sp)
                st == null -> Text("El servidor de tu PC no responde. Enciéndelo para ver las voces de ElevenLabs.", color = TextSecondary, fontSize = 11.sp)
                !st.active -> Text(st.message.ifBlank { "El servidor no tiene la clave de ElevenLabs." }, color = TextSecondary, fontSize = 11.sp)
                else -> {
                    val fmt = java.text.NumberFormat.getIntegerInstance(java.util.Locale("es", "CO"))
                    val fraction = if (st.limit > 0) (st.used.toFloat() / st.limit).coerceIn(0f, 1f) else 0f
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(BgCardIcon, RoundedCornerShape(3.dp))) {
                        Box(modifier = Modifier.fillMaxWidth(fraction).height(6.dp).background(if (st.used >= st.cap) TextSecondary else BlueAccent, RoundedCornerShape(3.dp)))
                    }
                    val reset = if (st.resetEpochSec > 0)
                        " Se reinicia el " + java.text.SimpleDateFormat("d 'de' MMMM", java.util.Locale("es", "CO")).format(java.util.Date(st.resetEpochSec * 1000)) + "."
                    else ""
                    Text(
                        "Cuota del mes: ${fmt.format(st.used)} de ${fmt.format(st.limit)} créditos. Serena para en ${fmt.format(st.cap)} y sigue con Kokoro.$reset " +
                            "${fmt.format(st.savedPhrases.toLong())} frases guardadas (ya no gastan).",
                        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                    if (st.message.isNotBlank()) Text(st.message, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    st.voices.forEach { v ->
                        val code = com.example.serena.audio.KokoroVoice.EL_PREFIX + v.id
                        val on = code == voiceChoice
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .background(if (on) BlueAccent else BgCardIcon, RoundedCornerShape(12.dp))
                                .clickable {
                                    voiceChoice = code
                                    com.example.serena.audio.KokoroVoice.setChoice(context, code, v.name)
                                    sample.speak("Hola, soy Seri. Así sueno con esta voz.")
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(v.name, color = if (on) BgPage else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (v.description.isNotBlank()) Text(v.description, color = if (on) BgPage else TextSecondary, fontSize = 11.sp)
                        }
                    }
                    Text(
                        "Para una voz grave o épica en español latino: entra a elevenlabs.io > Voices > Voice Design, descríbela " +
                            "(por ejemplo \"hombre adulto, voz grave y cálida, acento latinoamericano neutro, habla pausada\") y guárdala. Aparece aquí. " +
                            "El plan gratis tiene 3 espacios para voces diseñadas; las de la biblioteca no funcionan gratis.",
                        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        "Actualizar",
                        color = BlueAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { elevenAsked = false; elevenRefresh++ }.padding(top = 6.dp)
                    )
                }
            }
            Text(
                "Escuchar a Seri",
                color = BlueAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable { sample.speak("Buenos días, Jair. Hoy toca respirar y leer. Vamos con calma.") }
                    .padding(top = 8.dp, bottom = 4.dp)
            )
        }

        SectionTitle("Practicar con presión")
        SectionCard {
            // Opcional: sirve para practicar como en la vida real, donde hay ruido y apuro
            var noise by remember { mutableStateOf(com.example.serena.audio.PressureSound.noiseOn(context)) }
            var rush by remember { mutableStateOf(com.example.serena.audio.PressureSound.rushOn(context)) }
            ToggleRow(Icons.Filled.MusicNote, "Ruido de fondo", "Murmullo como en un café o la calle", noise) {
                noise = it; com.example.serena.audio.PressureSound.setNoise(context, it)
            }
            RowSpacer()
            ToggleRow(Icons.Filled.Schedule, "Prisa", "Un reloj con tic-tac rápido", rush) {
                rush = it; com.example.serena.audio.PressureSound.setRush(context, it)
            }
            if (noise || rush) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Suena en Hablar suave, Leer, Tartamudeo suave y Soltar bloqueo.", color = TextSecondary, fontSize = 11.sp)
            }
        }

        SectionTitle("Apariencia")
        SectionCard {
            ToggleRow(Icons.Filled.WbSunny, "Modo claro", "Cambiar la apariencia de la app", !prefs.darkModeEnabled) {
                onDarkModeToggle(!it)
            }
        }

        if (onChangeServer != null) {
            var showServerDialog by remember { mutableStateOf(false) }
            if (showServerDialog) {
                ServerDialog(
                    current = serverUrl,
                    onDismiss = { showServerDialog = false },
                    onSave = { showServerDialog = false; onChangeServer(it) }
                )
            }
            SectionTitle("Servidor")
            SectionCard {
                ActionRow(
                    Icons.Filled.Edit,
                    "Dirección del servidor",
                    if (serverUrl.isBlank()) "Sin configurar" else serverUrl.removePrefix("http://")
                ) { showServerDialog = true }
            }
        }

        SectionTitle("Cuenta")
        SectionCard {
            ActionRow(Icons.Filled.Edit, "Editar datos personales", "Nombre, edad, correo, ciudad...") { onEditProfile() }
            RowSpacer()
            ActionRow(Icons.Filled.Lock, "Cambiar contraseña", "Actualiza tu clave de acceso") { onChangePassword() }
            if (onRepeatWelcome != null) {
                RowSpacer()
                ActionRow(Icons.Filled.Replay, "Ver la bienvenida otra vez", "Cambia tu meta y rehaz tu plan con Seri") { onRepeatWelcome() }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(18.dp))
                .clickable { onLogout() }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Cerrar sesión", color = RedChallenging, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
    }

    when (timePickerFor) {
        "reminder" -> TimeDialog(
            label = "RECORDATORIO",
            title = "Hora del recordatorio",
            initialHour = prefs.reminderHour,
            initialMinute = prefs.reminderMinute,
            onDismiss = { timePickerFor = null },
            onConfirm = { hour, minute ->
                onReminderTimeChange(hour, minute)
                timePickerFor = null
            }
        )
        "mission" -> TimeDialog(
            label = "MAÑANA",
            title = "Hora de la misión",
            initialHour = com.example.serena.MissionReminder.hour(context),
            initialMinute = com.example.serena.MissionReminder.minute(context),
            onDismiss = { timePickerFor = null },
            onConfirm = { hour, minute ->
                com.example.serena.MissionReminder.setTime(context, hour, minute)
                missionTimeTick++
                timePickerFor = null
            }
        )
        "tip" -> TimeDialog(
            label = "CONSEJO DEL DIA",
            title = "Hora del consejo",
            initialHour = prefs.tipHour,
            initialMinute = prefs.tipMinute,
            onDismiss = { timePickerFor = null },
            onConfirm = { hour, minute ->
                onTipTimeChange(hour, minute)
                timePickerFor = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    label: String,
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = false)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .background(BgCard, shape = RoundedCornerShape(20.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = BlueAccent, fontSize = 11.sp, modifier = Modifier.fillMaxWidth())
            Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = BgCardIcon,
                    clockDialSelectedContentColor = BgPage,
                    clockDialUnselectedContentColor = TextPrimary,
                    selectorColor = BlueAccent,
                    periodSelectorBorderColor = BgCardIcon,
                    periodSelectorSelectedContainerColor = BlueAccent,
                    periodSelectorUnselectedContainerColor = BgCard,
                    periodSelectorSelectedContentColor = BgPage,
                    periodSelectorUnselectedContentColor = TextSecondary,
                    timeSelectorSelectedContainerColor = BlueAccent,
                    timeSelectorUnselectedContainerColor = BgCardIcon,
                    timeSelectorSelectedContentColor = BgPage,
                    timeSelectorUnselectedContentColor = TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(BgCardIcon, shape = RoundedCornerShape(12.dp))
                        .clickable { onDismiss() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancelar", color = TextSecondary, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(BlueAccent, shape = RoundedCornerShape(12.dp))
                        .clickable { onConfirm(state.hour, state.minute) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Guardar", color = BgPage, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(modifier = Modifier.height(18.dp))
    Text(text.uppercase(), color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgCard, shape = RoundedCornerShape(16.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun RowSpacer() {
    Spacer(modifier = Modifier.height(14.dp))
}

@Composable
private fun StatBox(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(BgCardIcon, shape = RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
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
private fun ActionRow(
    icon: ImageVector,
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

private fun memberSince(createdAt: Long): String =
    SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("es")).format(Date(createdAt))

/** "Probar este aviso": te llega ya mismo para ver cómo se ve. */
@Composable
private fun TryLink(onClick: () -> Unit) {
    Text(
        "Probar este aviso",
        color = BlueAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clickable { onClick() }.padding(start = 34.dp, top = 8.dp, bottom = 4.dp)
    )
}

/** Días de la semana (para los dos avisos): toca para quitar o poner (Calendar: lunes=2 ... sábado=7, domingo=1). */
@Composable
private fun DaysRow(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    Text("Días (para los dos avisos)", color = TextSecondary, fontSize = 12.sp)
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(2 to "L", 3 to "M", 4 to "X", 5 to "J", 6 to "V", 7 to "S", 1 to "D").forEach { (day, label) ->
            val on = day in days
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(if (on) BlueAccent else BgCardIcon, CircleShape)
                    .clickable { onChange(if (on) days - day else days + day) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (on) BgPage else TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
