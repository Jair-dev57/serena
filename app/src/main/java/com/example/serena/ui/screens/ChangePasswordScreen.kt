package com.example.serena.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.PasswordHasher
import com.example.serena.data.UserEntity
import com.example.serena.data.UserValidation
import com.example.serena.ui.components.FormMessage
import com.example.serena.ui.components.SerenaField
import com.example.serena.ui.components.SerenaPrimaryButton
import com.example.serena.ui.components.SerenaSecondaryButton
import com.example.serena.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ChangePasswordScreen(
    user: UserEntity,
    onBack: () -> Unit,
    onChanged: (UserEntity) -> Unit
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    fun showError(text: String) {
        message = text
        isError = true
    }

    fun submit() {
        if (loading || done) return
        if (current.isEmpty()) {
            showError("Escribe tu contrasena actual")
            return
        }
        UserValidation.validateNewPassword(newPassword, confirm)?.let {
            showError(it)
            return
        }
        if (newPassword == current) {
            showError("La nueva contrasena debe ser diferente a la actual")
            return
        }

        loading = true
        scope.launch {
            val stored = db.userDao().getById(user.id)
            val currentOk = stored != null && withContext(Dispatchers.Default) {
                PasswordHasher.verify(current, stored.passwordHash)
            }
            if (!currentOk) {
                loading = false
                showError("La contrasena actual no es correcta")
                return@launch
            }
            val newHash = withContext(Dispatchers.Default) { PasswordHasher.hash(newPassword) }
            db.userDao().updatePassword(user.id, newHash)
            loading = false
            done = true
            current = ""
            newPassword = ""
            confirm = ""
            message = "Contrasena actualizada"
            isError = false
            onChanged(user.copy(passwordHash = newHash))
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
        Text("SEGURIDAD", color = BlueAccent, fontSize = 11.sp)
        Text("Cambiar contrasena", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(20.dp))

        SerenaField("Contrasena actual", current, { current = it }, placeholder = "Tu contrasena actual", isPassword = true)
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField("Nueva contrasena", newPassword, { newPassword = it }, placeholder = "Minimo 8, letras y numeros", isPassword = true)
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField(
            "Confirmar nueva contrasena", confirm, { confirm = it },
            placeholder = "Repite la nueva contrasena", isPassword = true,
            imeAction = ImeAction.Done, onImeDone = { submit() }
        )
        Spacer(modifier = Modifier.height(12.dp))
        FormMessage(message, isError = isError)
        Spacer(modifier = Modifier.height(20.dp))

        if (done) {
            SerenaPrimaryButton("Volver al perfil", modifier = Modifier.fillMaxWidth()) { onBack() }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SerenaSecondaryButton("Cancelar", modifier = Modifier.weight(1f)) { onBack() }
                SerenaPrimaryButton("Actualizar", modifier = Modifier.weight(1f), loading = loading) { submit() }
            }
        }
    }
}
