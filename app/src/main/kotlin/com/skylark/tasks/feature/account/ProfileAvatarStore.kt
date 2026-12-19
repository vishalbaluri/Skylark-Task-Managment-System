package com.skylark.tasks.feature.account

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skylark.tasks.core.designsystem.component.AvatarInitials
import com.skylark.tasks.core.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import kotlin.math.min

object ProfileAvatarStore {
    private const val DIR_NAME = "avatars"
    private const val TARGET_SIZE_PX = 256

    private fun avatarFile(context: Context, userId: String): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$userId.jpg")
    }

    private fun urlMarkerFile(context: Context, userId: String): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$userId.url")
    }

    fun hasAvatar(context: Context, userId: String, avatarUrl: String? = null): Boolean =
        avatarFile(context, userId).exists() || !avatarUrl.isNullOrBlank()

    fun loadBitmap(context: Context, userId: String): Bitmap? {
        val file = avatarFile(context, userId)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun encodeAndCacheFromUri(context: Context, userId: String, uri: Uri): ByteArray? = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        val side = min(raw.width, raw.height)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val square = Bitmap.createBitmap(raw, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(square, TARGET_SIZE_PX, TARGET_SIZE_PX, true)

        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        val bytes = baos.toByteArray()

        FileOutputStream(avatarFile(context, userId)).use { out ->
            out.write(bytes)
        }
        if (square !== raw) square.recycle()
        if (scaled !== square) scaled.recycle()
        raw.recycle()
        bytes
    }.getOrNull()

    suspend fun syncFromRemoteUrl(context: Context, userId: String, avatarUrl: String?): Boolean {
        if (avatarUrl.isNullOrBlank()) {
            remove(context, userId)
            return false
        }
        val marker = urlMarkerFile(context, userId)
        val cachedUrl = runCatching { if (marker.exists()) marker.readText() else null }.getOrNull()
        if (cachedUrl == avatarUrl && avatarFile(context, userId).exists()) {
            return false
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = URL(avatarUrl).openStream().use { it.readBytes() }
                if (bytes.isNotEmpty()) {
                    avatarFile(context, userId).writeBytes(bytes)
                    marker.writeText(avatarUrl)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
    }

    fun remove(context: Context, userId: String) {
        val file = avatarFile(context, userId)
        if (file.exists()) file.delete()
        val marker = urlMarkerFile(context, userId)
        if (marker.exists()) marker.delete()
    }
}

@Composable
fun ProfileAvatar(
    user: UserProfile,
    avatarVersion: Int,
    size: Dp = 40.dp,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var remoteSyncTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(user.id, user.avatarUrl) {
        if (ProfileAvatarStore.syncFromRemoteUrl(context, user.id, user.avatarUrl)) {
            remoteSyncTick++
        }
    }

    val bitmap = remember(user.id, avatarVersion, remoteSyncTick) {
        ProfileAvatarStore.loadBitmap(context, user.id)?.asImageBitmap()
    }
    val modifier = Modifier
        .size(size)
        .clip(CircleShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Box(modifier = modifier) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "${user.displayName} profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AvatarInitials(
                initials = user.initials,
                colorHex = user.avatarColorHex,
                size = size,
            )
        }
    }
}
