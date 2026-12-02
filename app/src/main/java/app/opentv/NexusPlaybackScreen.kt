package app.opentv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Fit the original video inside the available bounds; fullscreen is always a user action. */
@Composable
fun NexusPlaybackScreen(session: NexusAuth.Session, item: NexusCatalog.Item, authorizedUrl: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val history = remember(session.userId) { NexusWatchHistory(context, session.userId) }
    val cloud = remember { NexusSupabase.cloudHistory() }
    val live = item.type.lowercase() in setOf("live", "channel", "tv")
    val replay = item.type == "replay"
    var position by remember(item.id, session.userId) { mutableStateOf<Long?>(if (live || replay) 0L else null) }
    var lastUpload by remember(item.id, session.userId) { mutableLongStateOf(0L) }
    val handler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(session, item.id) {
        if (live || replay) return@DisposableEffect onDispose { }
        val local = history.recent().firstOrNull { it.id == item.id }
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val call = cloud.load(session, item.id) { result ->
            handler.post {
                if (alive.get()) {
                    val remote = result.getOrNull()
                    position = if (remote != null && remote.updatedAt > (local?.updatedAt ?: 0L)) remote.millis else local?.positionMs ?: 0L
                    if (local != null && (remote == null || local.updatedAt > remote.updatedAt)) {
                        cloud.save(session, item.id, NexusCloudHistory.Position(local.positionMs, local.updatedAt))
                    }
                }
            }
        }
        onDispose { alive.set(false); call.cancel() }
    }
    val inPip by app.opentv.core.PipState.inPip.collectAsState()
    var expanded by remember(item.id) { mutableStateOf(false) }
    val activity = remember(context) {
        var owner = context
        while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
        owner as? android.app.Activity
    }
    DisposableEffect(activity, expanded) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousBehavior = controller?.systemBarsBehavior
        val previousInsets = window?.decorView?.let { androidx.core.view.ViewCompat.getRootWindowInsets(it) }
        if (expanded) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (expanded && controller != null) {
                if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
                for (type in listOf(WindowInsetsCompat.Type.statusBars(), WindowInsetsCompat.Type.navigationBars())) {
                    if (previousInsets?.isVisible(type) != false) controller.show(type) else controller.hide(type)
                }
            }
        }
    }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black).then(if (expanded || inPip) Modifier else Modifier.safeDrawingPadding())) {
        if (position == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
        else NexusPlayer(
            authorizedUrl = authorizedUrl, modifier = Modifier.fillMaxSize(), resumePositionMs = position ?: 0L,
            isLive = live,
            onProgress = { progress ->
                if (!replay && progress > 0) {
                    val now = System.currentTimeMillis()
                    history.record(item.id, item.title, progress, now)
                    if (now - lastUpload >= 10_000L) {
                        lastUpload = now
                        cloud.save(session, item.id, NexusCloudHistory.Position(progress, now))
                    }
                }
            },
            title = item.title, onBack = onClose, fullscreen = expanded,
            onToggleFullscreen = { expanded = !expanded },
            onPlaybackEnded = { progress ->
                if (!live && !replay && progress > 0) {
                    val now = System.currentTimeMillis()
                    history.record(item.id, item.title, progress, now)
                    cloud.save(session, item.id, NexusCloudHistory.Position(progress, now))
                }
            }
        )
    }
}
