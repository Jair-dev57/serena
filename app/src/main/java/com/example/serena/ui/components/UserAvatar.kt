package com.example.serena.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.UserEntity
import com.example.serena.ui.theme.BgPage
import com.example.serena.ui.theme.BlueAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foto de perfil circular; si no hay foto muestra las iniciales. */
@Composable
fun UserAvatar(user: UserEntity, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val path = user.photoPath
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BlueAccent, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "Foto de perfil",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            Text(
                initialsOf(user),
                color = BgPage,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun initialsOf(user: UserEntity): String {
    val first = user.firstName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: ""
    val last = user.lastName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: ""
    return "$first$last".ifEmpty { "?" }
}
