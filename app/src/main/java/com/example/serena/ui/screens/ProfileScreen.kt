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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.material.icons.filled.Person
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

    var sub by remember { mutableStateOf<String?>(null) }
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
        val titles = mapOf("perfil" to "Perfil", "meta" to "Meta diaria", "recordatorios" to "Recordatorios",
            "presion" to "Practicar con presión", "voz" to "Voz de Seri", "apariencia" to "Apariencia", "servidor" to "Servidor")
        androidx.activity.compose.BackHandler(enabled = sub != null) { sub = null }
        if (sub != null) {
            Text(
                "< Configuración",
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.clickable { sub = null }.padding(vertical = 8.dp)
            )
        } else if (onBack != null) {
            Text(
                "< Volver",
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.clickable { onBack() }.padding(bottom = 8.dp)
            )
        }
        Text(titles[sub] ?: "Configuración", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(modifier = Modifier.height(16.dp))

        if (sub == null) {
            SettingsHome(
                user = user,
                goal = prefs.dailyGoal,
                remindersSummary = run {
                    val n = (if (com.example.serena.MissionReminder.enabled(context)) 1 else 0) + (if (prefs.remindersEnabled) 1 else 0)
                    if (n == 0) "Apagados" else if (n == 1) "1 activo" else "$n activos"
                },
                pressureOn = com.example.serena.audio.PressureSound.noiseOn(context) || com.example.serena.audio.PressureSound.rushOn(context),
                dark = prefs.darkModeEnabled,
                serverShown = onChangeServer != null,
                serverOk = serverUrl.isNotBlank(),
                onOpen = { sub = it },
                onLogout = onLogout
            )
        }

        if (sub == "perfil") {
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
        }

        if (sub == "meta") {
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
        }

        if (sub == "recordatorios") {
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
        }

        if (sub == "voz") {
        SectionCard {
            // ElevenLabs: voz natural hecha en internet por el servidor de tu PC (con tope al mes).
            // Ya no hay voz del teléfono: si se acaba la cuota o no hay servidor, Seri muestra escrito lo que diría.
            val kv = com.example.serena.audio.ElevenLabsVoice
            var voiceChoice by remember { mutableStateOf(kv.choice(context)) }
            val sample = remember { com.example.serena.audio.SeriVoice(context, "Probar voces") }
            DisposableEffect(Unit) { onDispose { sample.shutdown() } }

            var eleven by remember { mutableStateOf<com.example.serena.audio.ElevenLabsVoice.ElevenStatus?>(null) }
            var elevenAsked by remember { mutableStateOf(false) }
            var elevenRefresh by remember { mutableStateOf(0) }
            LaunchedEffect(elevenRefresh) {
                eleven = withContext(Dispatchers.IO) { kv.elevenStatus(context) }
                elevenAsked = true
            }

            // Fila de una voz: tocarla la elige (y la saluda); el parlante solo la deja escuchar
            @Composable
            fun VoiceRow(code: String, name: String, selected: Boolean, elevenName: String? = null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .background(if (selected) BlueAccent else BgCardIcon, RoundedCornerShape(12.dp))
                        .clickable {
                            voiceChoice = code
                            kv.setChoice(context, code, elevenName)
                            sample.voiceOverride = null
                            sample.speak("Hola, soy Seri. Así sueno con esta voz.")
                        }
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        name,
                        color = if (selected) BgPage else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        sample.voiceOverride = code
                        sample.speak("Hola, soy Seri. Vamos con calma, paso a paso.")
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Escuchar a $name",
                            tint = if (selected) BgPage else BlueAccent
                        )
                    }
                }
            }

            val st = eleven
            if (!elevenAsked) {
                Text("Cargando voces...", color = TextSecondary, fontSize = 12.sp)
            } else if (st == null || !st.active) {
                // Solo si algo falla: una línea corta
                Text(
                    if (st == null) "Sin conexión con el servidor. Seri no puede hablar: muestra escrito lo que diría." else "Falta la clave de ElevenLabs en el servidor.",
                    color = TextSecondary, fontSize = 12.sp
                )
            } else {
                val fmt = java.text.NumberFormat.getIntegerInstance(java.util.Locale("es", "CO"))
                val fraction = if (st.limit > 0) (st.used.toFloat() / st.limit).coerceIn(0f, 1f) else 0f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f).height(4.dp).background(BgCardIcon, RoundedCornerShape(2.dp))) {
                        Box(modifier = Modifier.fillMaxWidth(fraction).height(4.dp).background(BlueAccent, RoundedCornerShape(2.dp)))
                    }
                    Text(
                        "${fmt.format(st.used)} / ${fmt.format(st.limit)}",
                        color = TextSecondary, fontSize = 11.sp,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                    Icon(
                        Icons.Filled.Replay, contentDescription = "Actualizar",
                        tint = TextSecondary,
                        modifier = Modifier.padding(start = 6.dp).size(18.dp).clickable { elevenAsked = false; elevenRefresh++ }
                    )
                }
                // El aviso solo sale cuando se acabó la cuota
                if (st.used >= st.cap) {
                    val reset = if (st.resetEpochSec > 0)
                        java.text.SimpleDateFormat("d 'de' MMMM", java.util.Locale("es", "CO")).format(java.util.Date(st.resetEpochSec * 1000))
                    else null
                    Text(
                        "Se acabó la cuota del mes. Seri muestra escrito lo que diría" + (if (reset != null) " hasta el $reset." else "."),
                        color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
                // ¿Alcanza la cuota? Hoy vs. lo que toca por día, y hasta cuándo dura a este ritmo
                if (st.budgetToday > 0) {
                    val day = java.text.SimpleDateFormat("d 'de' MMMM", java.util.Locale("es", "CO"))
                    val lasts = if (st.lastsUntilSec > 0) "A este ritmo (${fmt.format(st.dailyAverage)} al día) alcanza hasta el ${day.format(java.util.Date(st.lastsUntilSec * 1000))}."
                    else if (st.resetEpochSec > 0) "A este ritmo alcanza hasta que se reinicie el ${day.format(java.util.Date(st.resetEpochSec * 1000))}."
                    else "A este ritmo alcanza para todo el mes."
                    Text(
                        "Hoy: ${fmt.format(st.spentToday)} de ${fmt.format(st.budgetToday)} que tocan por día. $lasts",
                        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
                // ¿En qué se va la voz? Lo que gastó cada pantalla este mes (lo cuenta el servidor)
                if (st.spending.isNotEmpty()) {
                    Text(
                        "En qué se fue este mes", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                    )
                    val spentTotal = st.spending.sumOf { it.credits }.coerceAtLeast(1L)
                    st.spending.filter { it.credits > 0 }.take(6).forEach { g ->
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(g.screen, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(
                                "${fmt.format(g.credits)} · ${g.credits * 100 / spentTotal} %",
                                color = TextPrimary, fontSize = 12.sp
                            )
                        }
                    }
                    val saved = st.spending.sumOf { it.saved }
                    val repeated = st.spending.sumOf { it.repeated }
                    if (repeated > 0) Text(
                        "$repeated frases repetidas salieron gratis (${fmt.format(saved)} créditos ahorrados).",
                        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (st.model.isNotBlank() && "flash" !in st.model && "turbo" !in st.model) Text(
                        "El servidor usa ${st.model}, que gasta el doble que Flash.",
                        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                }
                // "auto" (sin elegir) cuenta como la primera (Chris)
                val current = if (voiceChoice == kv.AUTO) st.voices.firstOrNull()?.let { kv.EL_PREFIX + it.id } else voiceChoice
                st.voices.forEach { v ->
                    val code = kv.EL_PREFIX + v.id
                    VoiceRow(code, v.name, code == current, v.name)
                }
            }
            // Presentaciones, explicaciones e instrucciones: sin voz por defecto (ya salen escritas y gastan mucho).
            // Seri siempre habla en lo que es el ejercicio: frases de ejemplo, Leer en coro/eco, la charla y la llamada.
            var instr by remember { mutableStateOf(kv.speakInstructions(context)) }
            Spacer(Modifier.height(10.dp))
            ToggleRow(Icons.AutoMirrored.Filled.VolumeUp, "Seri habla las instrucciones", "Gasta más voz. Si está apagado, salen escritas", instr) {
                instr = it; kv.setSpeakInstructions(context, it)
            }
        }
        }

        if (sub == "presion") {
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
        }

        if (sub == "apariencia") {
        SectionCard {
            ToggleRow(Icons.Filled.WbSunny, "Modo claro", "Cambiar la apariencia de la app", !prefs.darkModeEnabled) {
                onDarkModeToggle(!it)
            }
        }
        }

        if (sub == "servidor" && onChangeServer != null) {
            var showServerDialog by remember { mutableStateOf(false) }
            if (showServerDialog) {
                ServerDialog(
                    current = serverUrl,
                    onDismiss = { showServerDialog = false },
                    onSave = { showServerDialog = false; onChangeServer(it) }
                )
            }
            SectionCard {
                ActionRow(
                    Icons.Filled.Edit,
                    "Dirección del servidor",
                    if (serverUrl.isBlank()) "Sin configurar" else serverUrl.removePrefix("http://")
                ) { showServerDialog = true }
            }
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


@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String = "", value: String = "", valueColor: Color = TextSecondary, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp).heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).background(BgCardIcon, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        if (value.isNotBlank()) Text(value, color = valueColor, fontSize = 14.sp, maxLines = 1)
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)), content = content)
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
}

/** Pantalla principal de Configuración: filas simples en 3 grupos. Cada fila abre su propia pantalla. */
@Composable
private fun SettingsHome(
    user: UserEntity, goal: Int, remindersSummary: String, pressureOn: Boolean, dark: Boolean,
    serverShown: Boolean, serverOk: Boolean, onOpen: (String) -> Unit, onLogout: () -> Unit
) {
    GroupCard { NavRow(Icons.Filled.Person, "${user.firstName} ${user.lastName}".trim(), "Perfil, foto y contraseña") { onOpen("perfil") } }
    GroupTitle("Mi práctica")
    GroupCard {
        NavRow(Icons.Filled.Flag, "Meta diaria", value = "$goal min") { onOpen("meta") }
        NavRow(Icons.Filled.Notifications, "Recordatorios", value = remindersSummary) { onOpen("recordatorios") }
        NavRow(Icons.Filled.MusicNote, "Practicar con presión", value = if (pressureOn) "Encendido" else "Apagado") { onOpen("presion") }
    }
    GroupTitle("Seri")
    GroupCard { NavRow(Icons.AutoMirrored.Filled.VolumeUp, "Voz de Seri") { onOpen("voz") } }
    GroupTitle("App")
    GroupCard {
        NavRow(Icons.Filled.WbSunny, "Apariencia", value = if (dark) "Oscuro" else "Claro") { onOpen("apariencia") }
        if (serverShown) NavRow(Icons.Filled.Edit, "Servidor", value = if (serverOk) "Configurado" else "Sin configurar") { onOpen("servidor") }
    }
    Spacer(Modifier.height(22.dp))
    Box(
        modifier = Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)).clickable { onLogout() }.padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text("Cerrar sesión", color = RedChallenging, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}
