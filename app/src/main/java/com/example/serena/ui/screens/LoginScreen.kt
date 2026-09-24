package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
fun LoginScreen(
    onLoggedIn: (UserEntity) -> Unit,
    onGoToRegister: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun submit() {
        if (loading) return
        if (email.isBlank() || password.isEmpty()) {
            error = "Escribe tu correo y tu contrasena"
            return
        }
        error = null
        loading = true
        scope.launch {
            val user = db.userDao().getByEmail(UserValidation.normalizeEmail(email))
            val valid = user != null && withContext(Dispatchers.Default) {
                PasswordHasher.verify(password, user.passwordHash)
            }
            loading = false
            if (valid && user != null) onLoggedIn(user) else error = "Correo o contrasena incorrectos"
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
        Spacer(modifier = Modifier.height(40.dp))
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(BlueAccent, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("S", color = BgPage, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text("BIENVENIDO", color = BlueAccent, fontSize = 11.sp)
        Text("Inicia sesion", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Tus datos se guardan solo en este telefono", color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(24.dp))

        SerenaField(
            label = "Correo",
            value = email,
            onValueChange = { email = it },
            placeholder = "tu@correo.com",
            keyboardType = KeyboardType.Email
        )
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField(
            label = "Contrasena",
            value = password,
            onValueChange = { password = it },
            placeholder = "Tu contrasena",
            isPassword = true,
            imeAction = ImeAction.Done,
            onImeDone = { submit() }
        )
        Spacer(modifier = Modifier.height(12.dp))
        FormMessage(error)
        Spacer(modifier = Modifier.height(16.dp))

        SerenaPrimaryButton("Entrar", modifier = Modifier.fillMaxWidth(), loading = loading) { submit() }
        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Text("No tienes cuenta? ", color = TextSecondary, fontSize = 13.sp)
            Text(
                "Registrate",
                color = BlueAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onGoToRegister() }
            )
        }
    }
}
