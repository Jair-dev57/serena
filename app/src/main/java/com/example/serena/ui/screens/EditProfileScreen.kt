package com.example.serena.ui.screens

import android.database.sqlite.SQLiteConstraintException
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.UserEntity
import com.example.serena.data.UserValidation
import com.example.serena.ui.components.FormMessage
import com.example.serena.ui.components.SerenaField
import com.example.serena.ui.components.SerenaPrimaryButton
import com.example.serena.ui.components.SerenaSecondaryButton
import com.example.serena.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun EditProfileScreen(
    user: UserEntity,
    onBack: () -> Unit,
    onSaved: (UserEntity) -> Unit
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var firstName by remember { mutableStateOf(user.firstName) }
    var lastName by remember { mutableStateOf(user.lastName) }
    var age by remember { mutableStateOf(user.age.toString()) }
    var email by remember { mutableStateOf(user.email) }
    var city by remember { mutableStateOf(user.city) }
    var country by remember { mutableStateOf(user.country) }
    var phone by remember { mutableStateOf(user.phone) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    fun save() {
        if (loading) return
        error = UserValidation.validateProfile(firstName, lastName, age, email, city, country, phone)
        if (error != null) return

        loading = true
        scope.launch {
            val normalizedEmail = UserValidation.normalizeEmail(email)
            val owner = db.userDao().getByEmail(normalizedEmail)
            if (owner != null && owner.id != user.id) {
                error = "Ese correo ya lo usa otra cuenta"
                loading = false
                return@launch
            }
            val updated = user.copy(
                firstName = firstName.trim(),
                lastName = lastName.trim(),
                age = age.trim().toInt(),
                email = normalizedEmail,
                city = city.trim(),
                country = country.trim(),
                phone = phone.trim()
            )
            try {
                db.userDao().update(updated)
                loading = false
                onSaved(updated)
            } catch (e: SQLiteConstraintException) {
                error = "Ese correo ya lo usa otra cuenta"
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
        Text("TU CUENTA", color = BlueAccent, fontSize = 11.sp)
        Text("Datos personales", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField("Nombres", firstName, { firstName = it }, Modifier.weight(1f))
            SerenaField("Apellidos", lastName, { lastName = it }, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField(
                "Edad", age, { new -> age = new.filter { it.isDigit() }.take(3) },
                Modifier.weight(0.35f), keyboardType = KeyboardType.Number
            )
            SerenaField(
                "Telefono", phone, { phone = it },
                Modifier.weight(0.65f), keyboardType = KeyboardType.Phone
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        SerenaField("Correo", email, { email = it }, keyboardType = KeyboardType.Email)
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaField("Ciudad", city, { city = it }, Modifier.weight(1f))
            SerenaField(
                "Pais", country, { country = it }, Modifier.weight(1f),
                imeAction = ImeAction.Done, onImeDone = { save() }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        FormMessage(error)
        Spacer(modifier = Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SerenaSecondaryButton("Cancelar", modifier = Modifier.weight(1f)) { onBack() }
            SerenaPrimaryButton("Guardar cambios", modifier = Modifier.weight(1f), loading = loading) { save() }
        }
    }
}
