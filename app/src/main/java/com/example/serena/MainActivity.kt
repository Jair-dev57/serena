package com.example.serena

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.serena.data.AppDatabase
import com.example.serena.data.Difficulty
import com.example.serena.data.ExerciseCategory
import com.example.serena.data.ExerciseEntity
import com.example.serena.data.PracticeSessionEntity
import com.example.serena.data.DailySession
import com.example.serena.data.DailySessionRepository
import com.example.serena.data.SessionSource
import com.example.serena.data.ProgressCalculator
import com.example.serena.data.SessionManager
import com.example.serena.data.UserEntity
import com.example.serena.ui.screens.MissionFlowScreen
import com.example.serena.ui.screens.SeriPlantScreen
import com.example.serena.ui.screens.ChangePasswordScreen
import com.example.serena.ui.screens.EditProfileScreen
import com.example.serena.ui.screens.LoginScreen
import com.example.serena.ui.screens.RegisterScreen
import com.example.serena.ui.screens.BlockJournalScreen
import com.example.serena.ui.screens.BreathingScreen
import com.example.serena.ui.screens.ExercisesScreen
import com.example.serena.ui.screens.HomeScreen
import com.example.serena.ui.screens.ProfileScreen
import com.example.serena.ui.screens.ProgressScreen
import com.example.serena.ui.screens.ReadingScreen
import com.example.serena.ui.screens.SituationsScreen
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.filled.Forum
import com.example.serena.ui.screens.SelfAssessment
import com.example.serena.ui.screens.CelebrationScreen
import com.example.serena.ui.components.LocalSeriDays
import com.example.serena.ui.components.LocalSeriStage
import com.example.serena.ui.components.SeriStage
import com.example.serena.ui.components.SeriMood
import com.example.serena.ui.components.LocalSeriMood
import com.example.serena.ui.components.LocalSeriDaysSince
import com.example.serena.ui.screens.PacerMode
import com.example.serena.ui.screens.PacerScreen
import com.example.serena.ui.screens.SoftSpeechScreen
import com.example.serena.ui.screens.ThinkScreen
import com.example.serena.ui.screens.SelfAssessmentScreen
import com.example.serena.ui.screens.TalkScreen
import com.example.serena.ui.screens.PullOutScreen
import com.example.serena.ui.screens.VideoScanScreen
import com.example.serena.ui.theme.BgCard
import com.example.serena.ui.theme.BgPage
import com.example.serena.ui.theme.BgCardIcon
import com.example.serena.ui.theme.TextPrimary
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.ui.theme.BlueAccent
import com.example.serena.ui.theme.SerenaTheme
import com.example.serena.ui.theme.applyTheme
import com.example.serena.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Book
import com.example.serena.ui.screens.WarmupScreen
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val db = AppDatabase.getInstance(applicationContext)
        val session = SessionManager(applicationContext)

        setContent {
            var exercises by remember { mutableStateOf(listOf<ExerciseEntity>()) }
            var selectedTab by remember { mutableStateOf(0) }
            // Situacion que se esta ensayando: al terminar, tu nota va al diario
            var situationInProgress by remember { mutableStateOf<String?>(null) }
            // Pantallas abiertas encima de las pestanas; la ultima es la que se ve
            val backStack = remember { mutableStateListOf<Screen>() }
            var currentUser by remember { mutableStateOf<UserEntity?>(null) }
            var sessionChecked by remember { mutableStateOf(false) }
            var showRegister by remember { mutableStateOf(false) }
            // Bienvenida de Seri: se ve una sola vez
            var welcomeSeen by remember { mutableStateOf(com.example.serena.ui.screens.Welcome.seen(applicationContext)) }
            val scope = rememberCoroutineScope()
            val dao = db.exerciseDao()

            // Cómo está Seri: días de práctica (crece), días sin practicar (se debilita) y si murió
            var seriGrowth by remember { mutableStateOf<ProgressCalculator.SeriGrowth?>(null) }

            suspend fun reload() {
                if (dao.countExercises() == 0) {
                    dao.insertAll(seedExercises())
                }
                // Lista nueva: esconde repetidos, renombra y agrega Alargar, Contacto suave y Pensar distinto
                com.example.serena.data.ExerciseCatalog.sync(dao)
                // "Hecho" significa hecho HOY: se calcula con las practicas de hoy,
                // asi cada manana todos los ejercicios vuelven a estar pendientes.
                val doneToday = db.practiceSessionDao()
                    .exerciseIdsPracticedSince(ProgressCalculator.startOfDay())
                    .toSet()
                // Los semanales (Mirate) cuentan como hechos durante 7 dias
                val doneThisWeek = db.practiceSessionDao()
                    .exerciseIdsPracticedSince(ProgressCalculator.startOfDay() - 6L * 24 * 60 * 60 * 1000)
                    .toSet()
                val growth = ProgressCalculator.seriGrowth(db.practiceSessionDao().getAll())
                seriGrowth = growth
                exercises = com.example.serena.data.ExerciseCatalog.visible(dao.getAllExercises()).map {
                    val done = if (it.shortName in com.example.serena.data.ExerciseCatalog.weekly) it.id in doneThisWeek else it.id in doneToday
                    it.copy(completed = done)
                }
            }

            // Al terminar un ejercicio (finished != null) se pasa a la autoevaluacion;
            // si el usuario salio antes (null) se vuelve al inicio sin guardar nada.
            fun open(screen: Screen) {
                backStack.add(screen)
            }

            fun goBack() {
                backStack.removeLastOrNull()
            }

            // Sesion de hoy en curso: ejercicios que faltan y los ya hechos
            val dailyRepo = remember { DailySessionRepository(applicationContext) }
            var serverUrl by remember { mutableStateOf(dailyRepo.serverUrl) }
            var dailySession by remember { mutableStateOf<Pair<DailySession, SessionSource>?>(null) }
            var dailyQueue by remember { mutableStateOf<List<Screen.Exercise>>(emptyList()) }
            val dailyDone = remember { mutableStateListOf<ExerciseEntity>() }
            var inDailySession by remember { mutableStateOf(false) }
            // La sesion que se esta haciendo, para mandar la autoevaluacion al servidor al final
            var dailyInProgress by remember { mutableStateOf<DailySession?>(null) }
            // Mensaje del servidor sobre tus niveles, para la pantalla de fiesta
            var celebrationMessage by remember { mutableStateOf<String?>(null) }

            // Fuego: al terminar el primer ejercicio del día, Seri enciende el fuego y suben los días (de, a)
            var fireScene by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            suspend fun isFirstPracticeToday(): Boolean =
                db.practiceSessionDao().exerciseIdsPracticedSince(ProgressCalculator.startOfDay()).isEmpty()
            fun showFireIfNew(first: Boolean, before: Int) {
                val after = seriGrowth?.days ?: before
                if (first) fireScene = before to after
            }

            // Guarda practicas sin autoevaluacion (ejercicios intermedios de la sesion)
            fun savePractices(list: List<ExerciseEntity>) {
                if (list.isEmpty()) return
                scope.launch {
                    val first = isFirstPracticeToday()
                    val before = seriGrowth?.days ?: 0
                    list.forEach { ex ->
                        db.practiceSessionDao().insert(
                            PracticeSessionEntity(
                                exerciseId = ex.id,
                                completedAt = System.currentTimeMillis(),
                                durationMinutes = ex.durationMinutes
                            )
                        )
                    }
                    reload()
                    showFireIfNew(first, before)
                }
            }

            fun startDailySession(steps: List<Screen.Exercise>) {
                if (steps.isEmpty()) return
                dailyDone.clear()
                inDailySession = true
                dailyQueue = steps.drop(1)
                open(steps.first())
            }

            // Cuando empezo el ejercicio abierto: sirve para no contar los que se saltan con "Siguiente"
            var exerciseStartMs by remember { mutableStateOf(0L) }
            val hapticView = androidx.compose.ui.platform.LocalView.current

            val onExerciseFinish: (ExerciseEntity?) -> Unit = { reported ->
                val finished = reported
                if (finished == null) situationInProgress = null
                goBack()
                if (!inDailySession) {
                    if (finished != null) open(Screen.Assessment(finished))
                } else if (finished == null) {
                    // Sali a mitad de la sesion: lo ya hecho cuenta, sin autoevaluacion
                    savePractices(dailyDone.toList())
                    dailyDone.clear()
                    dailyQueue = emptyList()
                    inDailySession = false
                } else if (dailyQueue.isNotEmpty()) {
                    // Cuenta ya: al terminar un ejercicio sube tu día, aunque cierres después
                    savePractices(listOf(finished))
                    val next = dailyQueue.first()
                    dailyQueue = dailyQueue.drop(1)
                    open(next)
                } else {
                    // Ultimo ejercicio: una sola autoevaluacion para toda la sesion
                    open(Screen.Assessment(finished))
                }
            }

            // Guarda la practica terminada, con o sin autoevaluacion.
            fun saveFinishedExercise(finished: ExerciseEntity, answer: SelfAssessment?) {
                goBack()
                if (inDailySession) {
                    // Los ejercicios anteriores de la sesion se guardan sin autoevaluacion;
                    // la respuesta queda en el ultimo.
                    savePractices(dailyDone.toList())
                    dailyDone.clear()
                    inDailySession = false
                    // El servidor recibe la autoevaluacion y ajusta tus niveles
                    val doneSession = dailyInProgress
                    // Seri celebra que terminaste la sesión
                    celebrationMessage = null
                    open(Screen.Celebration)
                    if (doneSession != null && answer != null) {
                        scope.launch {
                            val message = dailyRepo.sendResult(doneSession, answer.severity, answer.anxiety, answer.note)
                            celebrationMessage = message ?: "Sin conexión al servidor: tu resultado se enviará después"
                        }
                    }
                }
                val situationTitle = situationInProgress
                situationInProgress = null
                scope.launch {
                    val firstToday = isFirstPracticeToday()
                    val daysBefore = seriGrowth?.days ?: 0
                    // Ensayo de una situacion: queda una nota en el diario con como te sentiste
                    if (situationTitle != null && answer != null) {
                        db.blockEntryDao().insert(
                            com.example.serena.data.BlockEntryEntity(
                                word = "",
                                situation = situationTitle,
                                intensity = when {
                                    answer.severity >= 7 -> com.example.serena.data.BlockIntensity.FUERTE
                                    answer.severity >= 4 -> com.example.serena.data.BlockIntensity.MEDIO
                                    else -> com.example.serena.data.BlockIntensity.LEVE
                                },
                                createdAt = System.currentTimeMillis(),
                                note = answer.note?.takeIf { it.isNotBlank() }
                                    ?: "Ensayé esta situación. Tartamudez ${answer.severity} de 9, ansiedad ${answer.anxiety} de 10."
                            )
                        )
                    }
                    db.practiceSessionDao().insert(
                        PracticeSessionEntity(
                            exerciseId = finished.id,
                            completedAt = System.currentTimeMillis(),
                            durationMinutes = finished.durationMinutes,
                            severity = answer?.severity,
                            anxiety = answer?.anxiety,
                            note = answer?.note
                        )
                    )
                    val prefs = db.userPreferencesDao().get()
                    if (prefs?.remindersEnabled == true) {
                        ReminderScheduler.scheduleNext(applicationContext)
                    }
                    reload()
                    showFireIfNew(firstToday, daysBefore)
                }
            }

            // Los recordatorios y el consejo del dia son automaticos: se pide el permiso de avisos una vez
            val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
            ) { }
            LaunchedEffect(currentUser?.id) {
                if (currentUser != null && android.os.Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        applicationContext, android.Manifest.permission.POST_NOTIFICATIONS
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }

            LaunchedEffect(Unit) {
                reload()
                val prefs = db.userPreferencesDao().get()
                applyTheme(prefs?.darkModeEnabled ?: true)
                com.example.serena.AlarmHelper.rescheduleAll(applicationContext)
                currentUser = session.currentUserId()?.let { db.userDao().getById(it) }
                if (currentUser == null) session.logout()
                sessionChecked = true
            }

            fun onAuthenticated(user: UserEntity) {
                session.login(user.id)
                currentUser = user
                showRegister = false
                selectedTab = 0
                backStack.clear()
            }

            SerenaTheme {
                CompositionLocalProvider(
                    LocalSeriStage provides SeriStage.forDays(seriGrowth?.days ?: 0),
                    LocalSeriMood provides SeriMood.from(seriGrowth?.missed ?: 0, seriGrowth?.dead == true),
                    LocalSeriDays provides (seriGrowth?.days ?: 0),
                    LocalSeriDaysSince provides seriGrowth?.daysSinceLast,
                    com.example.serena.ui.components.LocalSeriMissed provides (seriGrowth?.missed ?: 0),
                    com.example.serena.ui.components.LocalSeriLoaded provides (seriGrowth != null)
                ) {
                val user = currentUser

                // Boton Atras del telefono: cierra la pantalla de arriba o vuelve a Inicio.
                // Las pantallas con su propio BackHandler (formularios, autoevaluacion) lo atienden antes.
                BackHandler(enabled = user != null && (backStack.isNotEmpty() || selectedTab != 0)) {
                    if (backStack.isNotEmpty()) goBack() else selectedTab = 0
                }
                if (!sessionChecked) {
                    Box(modifier = Modifier.fillMaxSize().background(BgPage))
                } else if (user == null) {
                    if (showRegister) {
                        RegisterScreen(
                            onRegistered = { onAuthenticated(it) },
                            onGoToLogin = { showRegister = false }
                        )
                    } else {
                        LoginScreen(
                            onLoggedIn = { onAuthenticated(it) },
                            onGoToRegister = { showRegister = true }
                        )
                    }
                } else if (!welcomeSeen) {
                    // Primer uso: Seri te conoce, arma tu plan y firmas tu acuerdo (una sola vez)
                    com.example.serena.ui.screens.OnboardingFlow(
                        userName = user.firstName,
                        onDone = { welcomeSeen = true }
                    )
                } else if (backStack.isNotEmpty()) {
                    when (val screen = backStack.last()) {
                        Screen.EditProfile -> EditProfileScreen(
                            user = user,
                            onBack = { goBack() },
                            onSaved = { updated ->
                                currentUser = updated
                                goBack()
                            }
                        )
                        Screen.ChangePassword -> ChangePasswordScreen(
                            user = user,
                            onBack = { goBack() },
                            onChanged = { updated -> currentUser = updated }
                        )
                        Screen.Situations -> Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) {
                            Column {
                                Text(
                                    "< Volver", color = TextSecondary, fontSize = 13.sp,
                                    modifier = Modifier.clickable { goBack() }.padding(start = 20.dp, top = 12.dp)
                                )
                                SituationsScreen(
                                    onOpenJournal = { open(Screen.Journal) },
                                    onStart = { situation ->
                                        situationInProgress = situation.title
                                        exercises.firstOrNull { it.shortName == "Charla" }?.let {
                                            open(Screen.Exercise(it, situation.lines, script = true))
                                        }
                                    }
                                )
                            }
                        }
                        Screen.Journal -> Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) { BlockJournalScreen(onBack = { goBack() }) }
                        Screen.Profile -> Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) { ProfileScreen(
                            user = user,
                            onEditProfile = { open(Screen.EditProfile) },
                            onChangePassword = { open(Screen.ChangePassword) },
                            onUserUpdated = { updated -> currentUser = updated },
                            onLogout = {
                                session.logout()
                                currentUser = null
                                backStack.clear()
                                selectedTab = 0
                            },
                            onBack = { goBack() }
                        ) }
                        Screen.MissionFlow -> MissionFlowScreen(onClose = { goBack() }, onOpenPlant = { goBack(); open(Screen.SeriPlant) })
                        Screen.SeriPlant -> SeriPlantScreen(onBack = { goBack() })
                        Screen.Warmup -> Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) { WarmupScreen(onFinish = { goBack() }) }
                        Screen.Celebration -> Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) { CelebrationScreen(serverMessage = celebrationMessage, onDone = { goBack() }) }
                        is Screen.Assessment -> SelfAssessmentScreen(
                            exercise = screen.exercise,
                            onSave = { answer -> saveFinishedExercise(screen.exercise, answer) },
                            onSkip = { saveFinishedExercise(screen.exercise, null) }
                        )
                        // key: si dos ejercicios de la sesion usan la misma pantalla, empieza de cero
                        is Screen.Exercise -> key(screen, dailyQueue.size) {
                            // Primero Seri explica el ejercicio; el tiempo para la racha empieza al pulsar Empezar
                            var started by remember { mutableStateOf(!com.example.serena.ui.screens.hasIntro(screen.exercise.shortName)) }
                            LaunchedEffect(screen, dailyQueue.size, started) {
                                if (started) exerciseStartMs = System.currentTimeMillis()
                            }
                            Box(Modifier.fillMaxSize().background(BgPage).systemBarsPadding()) {
                                if (!started) {
                                    com.example.serena.ui.screens.ExerciseIntro(
                                        exercise = screen.exercise,
                                        onStart = { started = true },
                                        onClose = { onExerciseFinish(null) }
                                    )
                                } else {
                                    // Presión opcional (Configuración): ruido de fondo y/o reloj con prisa mientras dura el ejercicio
                                    DisposableEffect(screen.exercise.shortName) {
                                        if (com.example.serena.audio.PressureSound.appliesTo(screen.exercise.shortName)) {
                                            com.example.serena.audio.PressureSound.start(applicationContext)
                                        }
                                        onDispose { com.example.serena.audio.PressureSound.stop() }
                                    }
                                    ExerciseScreen(screen.exercise, screen.content, onExerciseFinish, screen.script)
                                }
                            }
                        }
                    }
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        bottomBar = {
                            NavigationBar(containerColor = BgPage, tonalElevation = 0.dp) {
                                // Pestanas de los mockups: Inicio, Entrenar, Progreso, Ajustes
                                // Iconos de linea fina (minimalistas); al estar seleccionada la pestana se rellena
                                listOf(
                                    listOf("Inicio", Icons.Outlined.Home, Icons.Filled.Home, 0),
                                    listOf("Entrenar", Icons.Outlined.SelfImprovement, Icons.Filled.SelfImprovement, 1),
                                    listOf("Progreso", Icons.Outlined.Insights, Icons.Filled.Insights, 2),
                                    listOf("Ajustes", Icons.Outlined.Settings, Icons.Filled.Settings, 3)
                                ).forEach { item ->
                                    val label = item[0] as String
                                    val index = item[3] as Int
                                    val icon = (if (selectedTab == index) item[2] else item[1]) as androidx.compose.ui.graphics.vector.ImageVector
                                    NavigationBarItem(
                                        selected = selectedTab == index,
                                        onClick = { selectedTab = index },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, maxLines = 1, fontSize = 11.sp) },
                                        alwaysShowLabel = false,
                                        colors = navColors()
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (selectedTab) {
                                0 -> {
                                    var sessions by remember { mutableStateOf(listOf<com.example.serena.data.PracticeSessionEntity>()) }
                                    LaunchedEffect(exercises) {
                                        sessions = db.practiceSessionDao().getAll()
                                    }
                                    // Pide la sesion de hoy al servidor al abrir Inicio
                                    var reloadDaily by remember { mutableStateOf(0) }
                                    LaunchedEffect(reloadDaily) {
                                        dailySession = null
                                        dailySession = dailyRepo.load()
                                    }
                                    HomeScreen(
                                        user = user,
                                        onOpenProfile = { selectedTab = 3 },
                                            exercises = exercises,
                                        streakDays = seriGrowth?.days ?: 0,
                                        dailySession = dailySession?.first,
                                        sessionSource = dailySession?.second,
                                        serverUrl = serverUrl,
                                        onStartDaily = {
                                            val steps = dailySession?.first?.steps.orEmpty().mapNotNull { step ->
                                                val shortName = DailySessionRepository.exerciseShortNameFor(step.type)
                                                exercises.firstOrNull { it.shortName == shortName }
                                                    ?.let { Screen.Exercise(it, step.content, script = step.type == "PENSAMIENTO_TCC") }
                                            }
                                            dailyInProgress = dailySession?.first
                                            startDailySession(steps)
                                        },
                                        onChangeServer = { url ->
                                            dailyRepo.serverUrl = url
                                            serverUrl = dailyRepo.serverUrl
                                            reloadDaily++
                                        },
                                        onStart = { exercise -> open(Screen.Exercise(exercise)) },
                                        onOpenWarmup = { open(Screen.Warmup) },
                                        onOpenMission = { open(Screen.MissionFlow) },
                                        onOpenPlant = { open(Screen.SeriPlant) }
                                    )
                                }
                                1 -> {
                                    // Entrenar: ejercicios y, abajo, Situaciones y Mi diario
                                    LaunchedEffect(Unit) {
                                        if (dailySession == null) dailySession = dailyRepo.load()
                                    }
                                    ExercisesScreen(
                                        exercises = exercises,
                                        onStart = { exercise ->
                                            situationInProgress = null
                                            val fresh = dailySession?.first?.contentForExercise(exercise.shortName).orEmpty()
                                            open(Screen.Exercise(exercise, fresh))
                                        },
                                        onOpenSituations = { open(Screen.Situations) },
                                        onOpenJournal = { open(Screen.Journal) },
                                        onOpenWarmup = { open(Screen.Warmup) }
                                    )
                                }
                                3 -> ProfileScreen(
                                    user = user,
                                    serverUrl = serverUrl,
                                    onChangeServer = { url ->
                                        dailyRepo.serverUrl = url
                                        serverUrl = dailyRepo.serverUrl
                                        dailySession = null
                                    },
                                    onRepeatWelcome = {
                                        com.example.serena.ui.screens.Welcome.reset(applicationContext)
                                        selectedTab = 0
                                        welcomeSeen = false
                                    },
                                    onEditProfile = { open(Screen.EditProfile) },
                                    onChangePassword = { open(Screen.ChangePassword) },
                                    onUserUpdated = { updated -> currentUser = updated },
                                    onLogout = {
                                        session.logout()
                                        currentUser = null
                                        backStack.clear()
                                        selectedTab = 0
                                    }
                                )
                                else -> ProgressScreen(
                                    onOpenJournal = { open(Screen.Journal) },
                                    onStartMonthly = {
                                        // La evaluacion del mes ya no sale en Practicar: se busca en la base de datos
                                        scope.launch {
                                            dao.getAllExercises()
                                                .firstOrNull { it.shortName == com.example.serena.data.ExerciseCatalog.MONTHLY }
                                                ?.let { open(Screen.Exercise(it)) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                // Si Seri no puede hablar, lo que iba a decir sale escrito abajo, encima de cualquier pantalla
                com.example.serena.ui.components.SeriCaption()
                fireScene?.let { (from, to) ->
                    com.example.serena.ui.components.FireScene(from = from, to = to, onDone = { fireScene = null })
                }
            }
            }
        }
    }
}

/** Colores de la barra de pestanas, como en los mockups: pastilla lavanda y texto oscuro. */
@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = TextPrimary,
    selectedTextColor = TextPrimary,
    indicatorColor = BgCardIcon,
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary
)

/** Elige la pantalla que corresponde a cada ejercicio. */
@Composable
private fun ExerciseScreen(exercise: ExerciseEntity, content: List<String>, onFinish: (ExerciseEntity?) -> Unit, script: Boolean = false) {
    // Los ejercicios nuevos tienen su propia pantalla
    when (exercise.shortName) {
        // Conversar: Seri habla, te escucha y responde (si algo falla, la charla de siempre)
        "Charla" -> {
            var fallback by remember { mutableStateOf(script) }
            if (!fallback) {
                com.example.serena.ui.screens.ChatWithSeriScreen(
                    exercise = exercise,
                    topic = "",
                    firstQuestion = content.firstOrNull() ?: "Hola, soy Seri. ¿Cómo ha estado tu día?",
                    questions = content,
                    onFinish = onFinish,
                    onFallback = { fallback = true }
                )
            } else {
                TalkScreen(exercise = exercise, onFinish = onFinish, content = content)
            }
            return
        }
        "Suave" -> { SoftSpeechScreen(exercise = exercise, onFinish = onFinish, content = content); return }
        "Alargar" -> { PacerScreen(exercise = exercise, mode = PacerMode.ALARGAR, onFinish = onFinish, content = content); return }
        "Contacto" -> { PacerScreen(exercise = exercise, mode = PacerMode.CONTACTO, onFinish = onFinish, content = content); return }
        "Voluntario" -> { PacerScreen(exercise = exercise, mode = PacerMode.VOLUNTARIO, onFinish = onFinish, content = content); return }
        "Pensar" -> { ThinkScreen(exercise = exercise, onFinish = onFinish, situation = content.firstOrNull()); return }
    }
    when (exercise.category) {
        ExerciseCategory.RESPIRACION -> BreathingScreen(exercise = exercise, onFinish = onFinish, content = content)
        ExerciseCategory.MOLDEAMIENTO -> when (exercise.shortName) {
            "Lectura", "Metronomo" -> ReadingScreen(exercise = exercise, onFinish = onFinish, content = content)
            else -> TalkScreen(exercise = exercise, onFinish = onFinish, content = content)
        }
        ExerciseCategory.MODIFICACION -> PullOutScreen(exercise = exercise, onFinish = onFinish)
        ExerciseCategory.DESENSIBILIZACION -> TalkScreen(exercise = exercise, onFinish = onFinish, content = content)
        ExerciseCategory.CONCIENCIACION -> VideoScanScreen(exercise = exercise, onFinish = onFinish)
    }
}

fun seedExercises(): List<ExerciseEntity> = listOf(
    ExerciseEntity(name = "Respiracion 4-7-8", shortName = "Sosten", description = "Calma el ritmo antes de hablar", durationMinutes = 5, difficulty = Difficulty.SUAVE, category = ExerciseCategory.RESPIRACION, icon = "air"),
    ExerciseEntity(name = "Lectura pausada", shortName = "Lectura", description = "Practica leyendo con calma", durationMinutes = 8, difficulty = Difficulty.SUAVE, category = ExerciseCategory.MOLDEAMIENTO, icon = "menu_book"),
    ExerciseEntity(name = "Silabas ritmicas", shortName = "Ritmo", description = "Marca el ritmo de las silabas", durationMinutes = 6, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "graphic_eq"),
    ExerciseEntity(name = "Inicio suave de palabra", shortName = "Inicio", description = "Suaviza el comienzo al hablar", durationMinutes = 7, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "mic"),
    ExerciseEntity(name = "Conversacion guiada", shortName = "Charla", description = "Practica en una conversacion real", durationMinutes = 10, difficulty = Difficulty.RETADOR, category = ExerciseCategory.DESENSIBILIZACION, icon = "chat_bubble"),
    ExerciseEntity(name = "Lectura con metronomo", shortName = "Metronomo", description = "Lee siguiendo un ritmo constante", durationMinutes = 8, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "graphic_eq"),
    ExerciseEntity(name = "Pull-out", shortName = "PullOut", description = "Practica soltar la tension y deslizar el sonido en un bloqueo", durationMinutes = 6, difficulty = Difficulty.RETADOR, category = ExerciseCategory.MODIFICACION, icon = "mic"),
    ExerciseEntity(name = "Escaneo de conductas", shortName = "Escaneo", description = "Gravate y observa tus gestos y tension al hablar", durationMinutes = 3, difficulty = Difficulty.SUAVE, category = ExerciseCategory.CONCIENCIACION, icon = "mic")
)