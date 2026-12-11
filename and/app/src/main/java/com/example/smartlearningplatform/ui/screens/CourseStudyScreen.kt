package com.example.smartlearningplatform.ui.screens

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.learningplatform.data.model.CourseDto
import com.example.learningplatform.data.model.LessonDto
import com.example.learningplatform.data.model.ProgressRequest
import com.example.learningplatform.data.remote.NetworkClient
import kotlinx.coroutines.delay
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi

@Composable
@OptIn(UnstableApi::class)
fun CourseStudyScreen(
    auth: String,
    course: CourseDto,
    modifier: Modifier = Modifier,
    removedVideo: Long? = null,
    onDeleteVideo: ((LessonDto) -> Unit)? = null
) {
    val context = LocalContext.current

    var lessons by remember { mutableStateOf<List<LessonDto>>(emptyList()) }
    var currentLesson by remember { mutableStateOf<LessonDto?>(null) }
    var statusMsg by remember { mutableStateOf("正在加载课时…") }

    val player = remember { ExoPlayer.Builder(context).build() }

    LaunchedEffect(course.id) {
        try {
            val res = NetworkClient.api.getLessons(auth, course.id)
            val list = res.data.orEmpty().filter { it.video_url.isNotBlank() }
            lessons = list
            currentLesson = list.firstOrNull()
            statusMsg = if (list.isEmpty()) "暂无课时" else ""
        } catch (e: Exception) {
            statusMsg = "加载课时失败：${e.message}"
        }
    }

    LaunchedEffect(removedVideo) {
        if (removedVideo == null) return@LaunchedEffect
        lessons = lessons.filterNot { it.id == removedVideo }
        if (currentLesson?.id == removedVideo) {
            player.stop()
            player.clearMediaItems()
            currentLesson = lessons.firstOrNull()
            statusMsg = "视频已删除"
        }
    }

    // 切换课时时播放视频
    LaunchedEffect(currentLesson?.id, currentLesson?.video_url) {
        val lesson = currentLesson ?: return@LaunchedEffect
        if (lesson.video_url.isBlank()) {
            player.clearMediaItems()
            statusMsg = "该课时还没有可播放的视频"
            return@LaunchedEffect
        }
        statusMsg = ""
        if (lesson.video_url.startsWith("http://") || lesson.video_url.startsWith("https://")) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(lesson.video_url)))
        } else {
            val dataSource = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(mapOf("Authorization" to auth))
            val item = MediaItem.fromUri(NetworkClient.BASE_URL + "api/lessons/${lesson.id}/video")
            player.setMediaSource(ProgressiveMediaSource.Factory(dataSource).createMediaSource(item))
        }
        player.prepare()
        player.playWhenReady = true
    }

    // 每 5 秒上报一次播放进度
    LaunchedEffect(currentLesson?.id, currentLesson?.video_url) {
        val lesson = currentLesson ?: return@LaunchedEffect
        if (lesson.video_url.isBlank()) return@LaunchedEffect
        while (true) {
            delay(5000L)
            val watchedSec = (player.currentPosition / 1000L).toInt().coerceAtLeast(0)
            val durMs = player.duration
            val completed = if (durMs > 0 && player.currentPosition >= (durMs * 0.9).toLong()) 1 else 0
            if (watchedSec > 0) {
                try {
                    NetworkClient.api.reportProgress(
                        auth,
                        ProgressRequest(
                            course_id = course.id,
                            lesson_id = lesson.id,
                            watched_sec = watchedSec,
                            is_completed = completed
                        )
                    )
                    statusMsg = "已同步进度：${watchedSec}s"
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    statusMsg = "进度同步失败"
                }
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.e("CoursePlayback", "Video playback failed", error)
                statusMsg = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                        "当前设备无法解码此视频。请上传 H.264 编码的 MP4（${error.errorCodeName}）"
                    else -> "播放失败：${error.errorCodeName}"
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    ScrollablePage(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(course.title, style = MaterialTheme.typography.titleLarge)
        Text(statusMsg, style = MaterialTheme.typography.bodySmall)

        // 播放器区域
        if (currentLesson != null) AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier.fillMaxWidth().height(210.dp)
        )

        currentLesson?.let { lesson ->
            Text("当前课时：${lesson.module_name} - ${lesson.title}", style = MaterialTheme.typography.titleMedium)
            if (onDeleteVideo != null && lesson.video_url.isNotBlank()) {
                OutlinedButton(onClick = { onDeleteVideo(lesson) }) { Text("删除当前视频") }
            }
        }

        if (lessons.isNotEmpty()) Text("课时目录（点击切换）", style = MaterialTheme.typography.labelLarge)
        lessons.forEach { lesson ->
            val selected = currentLesson?.id == lesson.id
            Card(
                modifier = Modifier.fillMaxWidth().clickable { currentLesson = lesson },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(lesson.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        lesson.module_name,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

