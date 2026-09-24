package com.example.serena.ui.screens

import android.database.sqlite.SQLiteConstraintException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.PasswordHasher
import com.example.serena.data.UserEntity
import com.example.serena.data.UserValidation
import com.example.serena.ui.components.FormMessage
import com.example.serena.ui.components.SerenaField
import com.example.serena.ui.components.SerenaPrimaryButton
import com.example.serena.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RegisterScreen(
    onRegistered: (UserEntity) -> Unit,
    onGoToLogin: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    BackHandler { onGoToLogin() }

    fun submit() {
        if (loading) return
        error = UserValidation.validateProfile(firstName, lastName, age, email, city, country, phone)
            ?: UserValidation.validateNewPassword(password, confirm)
        if (error != null) return

        loading = true
        scope.launch {
            val normalizedEmail = UserValidation.normalizeEmail(email)
            if (db.userDao().getByEmail(normalizedEmail) != null) {
                error = "Ya existe una cuenta con ese correo"
                loading = false
                return@launch
            }
            val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
            val user = UserEntity(
                firstName = firstName.trim(),
                lastName = lastName.trim(),
                age = age.trim().toInt(),
                email = normalizedEmail,
                city = city.trim(),
                country = country.trim(),
                phone = phone.trim(),
                passwordHash = hash
            )
            try {
                val id = db.userDao().insert(user)
                loading = false
                onRegistered(user.copy(id = id))
            } catch (e: SQLiteConstraintException) {
                error = "Ya existe una cuenta con ese correo"
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("NUEVA CUENTA", color = BlueAccent, fontSize = 11.sp)
        Text("Crea tu perfil", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Tus datos se guardan solo en este telefono", color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField("Nombres", firstName, { firstName = it }, Modifier.weight(1f), placeholder = "Jair")
            SerenaField("Apellidos", lastName, { lastName = it }, Modifier.weight(1f), placeholder = "Tus apellidos")
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField(
                "Edad", age, { new -> age = new.filter { it.isDigit() }.take(3) },
                Modifier.weight(0.35f), placeholder = "25", keyboardType = KeyboardType.Number
            )
            SerenaField(
                "Telefono", phone, { phone = it },
                Modifier.weight(0.65f), placeholder = "300 123 4567", keyboardType = KeyboardType.Phone
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField("Correo", email, { email = it }, placeholder = "tu@correo.com", keyboardType = KeyboardType.Email)
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField("Ciudad", city, { city = it }, Modifier.weight(1f), placeholder = "Bogota")
            SerenaField("Pais", country, { country = it }, Modifier.weight(1f), placeholder = "Colombia")
        }
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField("Contrasena", password, { password = it }, placeholder = "Minimo 8, letras y numeros", isPassword = true)
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField(
            "Confirmar contrasena", confirm, { confirm = it },
            placeholder = "Repite la contrasena", isPassword = true,
            imeAction = ImeAction.Done, onImeDone = { submit() }
        )
        Spacer(modifier = Modifier.height(12.dp))
        FormMessage(error)
        Spacer(modifier = Modifier.height(16.dp))

        SerenaPrimaryButton("Crear cuenta", modifier = Modifier.fillMaxWidth(), loading = loading) { submit() }
        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Text("Ya tienes cuenta? ", color = TextSecondary, fontSize = 13.sp)
            Text(
                "Inicia sesion",
                color = BlueAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onGoToLogin() }
            )
        }
    }
}
