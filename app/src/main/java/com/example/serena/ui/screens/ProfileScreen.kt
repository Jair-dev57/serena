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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Replay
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
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.serena.data.UserEntity
import com.example.serena.data.UserPreferencesEntity
import com.example.serena.ui.components.*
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
            "presion" to "Practicar con presión", "voz" to "Voz de Seri", "apariencia" to "Apariencia", "servidor" to "Servidor", "datos" to "Mis datos")
        // Una sola frase gris bajo el título, solo donde ayuda
        val hints = mapOf("meta" to "Minutos que quieres practicar cada día", "recordatorios" to "Avisos tranquilos, sin culpa",
            "presion" to "Como en la vida real, con ruido y apuro", "voz" to "Toca una voz para elegirla",
            "servidor" to "El programa de tu PC que crea los ejercicios y la voz", "datos" to "Tus grabaciones se quedan en el celular")
        androidx.activity.compose.BackHandler(enabled = sub != null) { sub = null }
        if (sub != null) BackLink("Configuración") { sub = null }
        else if (onBack != null) BackLink { onBack() }
        ScreenTitle(titles[sub] ?: "Configuración", hints[sub] ?: "")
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
                .background(BgCard, shape = CardShape)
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
                    Text("${user.firstName} ${user.lastName}", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Miembro desde ${memberSince(user.createdAt)}", color = TextSecondary, fontSize = 13.sp)
                }
            }
            if (photoError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(photoError ?: "", color = RedChallenging, fontSize = 11.sp)
            }
        }

        GroupTitle("Cuenta")
        GroupCard {
            NavRow(Icons.Filled.Edit, "Datos personales", "Nombre, edad, correo, ciudad") { onEditProfile() }
            GroupLine()
            NavRow(Icons.Filled.Lock, "Cambiar contraseña") { onChangePassword() }
            if (onRepeatWelcome != null) {
                GroupLine()
                NavRow(Icons.Filled.Replay, "Ver la bienvenida otra vez", "Cambia tu meta y tu plan") { onRepeatWelcome() }
            }
        }
        }

        if (sub == "meta") {
        PaddedCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GoalButton("−", "Menos minutos") { update { it.copy(dailyGoal = (it.dailyGoal - 5).coerceAtLeast(5)) } }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${prefs.dailyGoal}", color = TextPrimary, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold)
                    Text(" min", color = TextSecondary, fontSize = 18.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
                GoalButton("+", "Más minutos") { update { it.copy(dailyGoal = (it.dailyGoal + 5).coerceAtMost(60)) } }
            }
        }
        }

        if (sub == "recordatorios") {
        // Mañana, noche y días (los mismos para los dos avisos), cada uno en su grupo
        var missionOn by remember { mutableStateOf(com.example.serena.MissionReminder.enabled(context)) }
        val missionTime = remember(missionTimeTick) { com.example.serena.MissionReminder.hour(context) to com.example.serena.MissionReminder.minute(context) }
        var days by remember { mutableStateOf(ReminderScheduler.days(context)) }
        GroupTitle("Mañana")
        GroupCard {
            ToggleRow(Icons.Filled.WbSunny, "Misión de hoy", "Con el consejo del día", missionOn) { on ->
                if (on) withNotificationPermission { missionOn = true; com.example.serena.MissionReminder.setEnabled(context, true) }
                else { missionOn = false; com.example.serena.MissionReminder.setEnabled(context, false) }
            }
            if (missionOn) {
                GroupLine()
                NavRow(Icons.Filled.Schedule, "Hora", value = ReminderScheduler.formatTime(missionTime.first, missionTime.second)) {
                    timePickerFor = "mission"
                }
            }
        }
        GroupTitle("Noche")
        GroupCard {
            ToggleRow(Icons.Filled.Notifications, "Recordarme practicar", "Solo si no practicaste", prefs.remindersEnabled) {
                onRemindersToggle(it)
            }
            if (prefs.remindersEnabled) {
                GroupLine()
                NavRow(Icons.Filled.Schedule, "Hora", value = ReminderScheduler.formatTime(prefs.reminderHour, prefs.reminderMinute)) {
                    timePickerFor = "reminder"
                }
            }
        }
        GroupTitle("Días")
        PaddedCard {
            DaysRow(days) { d ->
                days = d
                ReminderScheduler.setDays(context, d)
                com.example.serena.MissionReminder.setDays(context, d)
                scope.launch { ReminderScheduler.scheduleNext(context) }
            }
        }
        // Un solo botón de prueba: te llegan ya mismo los avisos que tengas encendidos
        if (missionOn || prefs.remindersEnabled) TextAction("Probar un aviso") {
            withNotificationPermission {
                if (missionOn) com.example.serena.MissionReminder.show(context, com.example.serena.data.Missions.current(context)?.text ?: "Así se verá tu misión de cada mañana.")
                if (prefs.remindersEnabled) com.example.serena.ReminderReceiver.showNow(context)
            }
        }
        }

        if (sub == "voz") {
        run {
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
                        .clickable {
                            voiceChoice = code
                            kv.setChoice(context, code, elevenName)
                            sample.voiceOverride = null
                            sample.speak("Hola, soy Seri. Así sueno con esta voz.")
                        }
                        .heightIn(min = 58.dp)
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected) RowIcon(Icons.Filled.Check, tint = BgPage, background = BlueAccent)
                    else RowIcon(Icons.Filled.Person)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(name, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (selected) Text("Elegida", color = BlueAccent, fontSize = 14.sp)
                    IconButton(onClick = {
                        sample.voiceOverride = code
                        sample.speak("Hola, soy Seri. Vamos con calma, paso a paso.")
                    }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar a $name", tint = BlueAccent)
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
                // "auto" (sin elegir) cuenta como la primera (Caleb)
                val current = if (voiceChoice == kv.AUTO) st.voices.firstOrNull()?.let { kv.EL_PREFIX + it.id } else voiceChoice
                GroupCard {
                    st.voices.forEachIndexed { i, v ->
                        if (i > 0) GroupLine()
                        val code = kv.EL_PREFIX + v.id
                        VoiceRow(code, v.name, code == current, v.name)
                    }
                }
            }
            // Presentaciones, explicaciones e instrucciones: sin voz por defecto (ya salen escritas y gastan mucho).
            // Seri siempre habla en lo que es el ejercicio: frases de ejemplo, Leer en coro/eco, la charla y la llamada.
            var instr by remember { mutableStateOf(kv.speakInstructions(context)) }
            Spacer(Modifier.height(10.dp))
            GroupCard {
                ToggleRow(Icons.Filled.Chat, "Seri lee las instrucciones", "Gasta más voz", instr) {
                    instr = it; kv.setSpeakInstructions(context, it)
                }
            }
            // La cuota va al final y el detalle plegado
            if (st != null && st.active) {
                var showSpending by remember { mutableStateOf(false) }
                GroupTitle("Voz del mes")
                PaddedCard {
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
                TextAction(if (showSpending) "Ocultar el detalle" else "Ver en qué se gastó") { showSpending = !showSpending }
                if (showSpending) {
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
                }
                }
            }
        }
        }

        if (sub == "presion") {
        // Opcional: sirve para practicar como en la vida real, donde hay ruido y apuro
        var noise by remember { mutableStateOf(com.example.serena.audio.PressureSound.noiseOn(context)) }
        var rush by remember { mutableStateOf(com.example.serena.audio.PressureSound.rushOn(context)) }
        GroupCard {
            ToggleRow(Icons.Filled.MusicNote, "Ruido de fondo", "Murmullo como en un café o la calle", noise) {
                noise = it; com.example.serena.audio.PressureSound.setNoise(context, it)
            }
            GroupLine()
            ToggleRow(Icons.Filled.Schedule, "Prisa", "Un reloj con tic-tac rápido", rush) {
                rush = it; com.example.serena.audio.PressureSound.setRush(context, it)
            }
        }
        if (noise || rush) {
            Text(
                "Suena en Hablar suave, Leer, Tartamudeo suave y Soltar bloqueo.",
                color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp)
            )
        }
        }

        if (sub == "apariencia") {
        GroupCard {
            ToggleRow(Icons.Filled.WbSunny, "Modo claro", "", !prefs.darkModeEnabled) {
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
            GroupCard {
                NavRow(
                    Icons.Filled.Edit, "Dirección",
                    if (serverUrl.isBlank()) "Sin configurar" else serverUrl.removePrefix("http://")
                ) { showServerDialog = true }
            }
        }

        if (sub == "datos") {
            // Exportar junta todas tus grabaciones: se hace fuera del hilo de la pantalla para no congelarla
            var exporting by remember { mutableStateOf(false) }
            var exportResult by remember { mutableStateOf<String?>(null) }
            GroupCard {
                NavRow(
                    Icons.Filled.Download, "Exportar para entrenar",
                    if (exporting) "Guardando…" else "Guarda tus grabaciones en Descargas",
                    arrow = false
                ) {
                    if (!exporting) {
                        exporting = true
                        exportResult = null
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { com.example.serena.data.voice.TrainingExport.export(context) }
                            exportResult = if (file != null) "Guardado en Descargas: $file" else "No pude exportar. Inténtalo otra vez."
                            exporting = false
                        }
                    }
                }
            }
            exportResult?.let {
                Text(it, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    when (timePickerFor) {
        "reminder" -> TimeDialog(
            label = "Recordatorio",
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
            label = "Mañana",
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
            label = "Consejo del día",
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
            Text(label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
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

/** Botón redondo grande de la meta diaria. */
@Composable
private fun GoalButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(52.dp).clip(CircleShape).background(BgCardIcon)
            .clickable(onClickLabel = description) { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = BlueAccent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold) }
}

private fun memberSince(createdAt: Long): String =
    SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("es")).format(Date(createdAt))

/** Días de la semana (para los dos avisos): toca para quitar o poner (Calendar: lunes=2 ... sábado=7, domingo=1). */
@Composable
private fun DaysRow(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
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
        GroupLine()
        NavRow(Icons.Filled.Notifications, "Recordatorios", value = remindersSummary) { onOpen("recordatorios") }
        GroupLine()
        NavRow(Icons.Filled.MusicNote, "Practicar con presión", value = if (pressureOn) "Encendido" else "Apagado") { onOpen("presion") }
    }
    GroupTitle("Seri")
    GroupCard { NavRow(Icons.AutoMirrored.Filled.VolumeUp, "Voz de Seri") { onOpen("voz") } }
    GroupTitle("App")
    GroupCard {
        NavRow(Icons.Filled.WbSunny, "Apariencia", value = if (dark) "Oscuro" else "Claro") { onOpen("apariencia") }
        if (serverShown) {
            GroupLine()
            NavRow(Icons.Filled.Edit, "Servidor", value = if (serverOk) "Configurado" else "Sin configurar") { onOpen("servidor") }
        }
        GroupLine()
        NavRow(Icons.Filled.Download, "Mis datos", "Exportar grabaciones") { onOpen("datos") }
    }
    Spacer(Modifier.height(22.dp))
    Box(
        modifier = Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)).clickable { onLogout() }.padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text("Cerrar sesión", color = RedChallenging, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}
