package org.alerteqaa.nashie

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.launch

/** A lesson's recording, with how far it was watched kept for the student. */
@OptIn(UnstableApi::class)
@Composable fun VideoRoute(route: Route) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val action = route.native!!
    val player = remember {
        val source = DefaultHttpDataSource.Factory().setDefaultRequestProperties(mapOf("Authorization" to "Bearer ${Api.token}", "X-Nashie-Client" to "app"))
        ExoPlayer.Builder(context).build().apply {
            setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(Api.base + action.s("url"))))
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        val studentId = action.s("studentId"); val lessonId = action.s("lessonId")
        val send = { done: Boolean ->
            val at = (player.currentPosition / 1000).toInt()
            if (studentId != null && lessonId != null) Api.background.launch { runCatching { Api.command("watchLesson", JsonArray().apply { add(lessonId); add(studentId); add(at); add(done) }) } }
            Unit
        }
        val listener = object : Player.Listener { override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) send(true) } }
        player.addListener(listener)
        onDispose { send(player.duration > 0 && player.currentPosition >= player.duration * 0.9); player.removeListener(listener); player.release() }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(route.title ?: "") { nav.pop() }
        AndroidView({ PlayerView(it).apply { this.player = player } }, Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black))
    }
}
