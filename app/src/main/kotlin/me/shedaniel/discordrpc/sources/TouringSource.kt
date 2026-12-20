package me.shedaniel.discordrpc.sources

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import me.shedaniel.discordrpc.core.model.AppSignal
import me.shedaniel.discordrpc.core.model.MediaSignal
import me.shedaniel.discordrpc.core.model.Signal
import me.shedaniel.discordrpc.core.model.TOURING_PACKAGE_NAME
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TouringProgressSnapshot(
    val reachedMeters: Int,
    val remainingMeters: Int,
    val totalMeters: Int,
)

data class TouringSession(
    val destination: String,
    val location: String,
    val reachedMeters: Int,
    val remainingMeters: Int,
    val totalMeters: Int,
    val remainingSeconds: Int,
    val startedAtMs: Long,
)

class TouringSource(
    mediaSignals: StateFlow<List<Signal>>,
    scope: CoroutineScope,
) : SignalSource {
    private val session = MutableStateFlow<TouringSession?>(null)

    override val signals: StateFlow<List<Signal>> = combine(session, mediaSignals) { current, media ->
        if (current == null) {
            emptyList()
        } else {
            val track = media.filterIsInstance<MediaSignal>().firstOrNull { it.playing }
            val km = { meters: Int -> String.format(Locale.US, "%.1f", meters.coerceAtLeast(0) / 1000.0) }
            val eta = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(System.currentTimeMillis() + current.remainingSeconds.coerceAtLeast(0) * 1000L))
            val percent = if (current.totalMeters <= 0) 0 else
                (current.reachedMeters.toDouble() * 100.0 / current.totalMeters).toInt().coerceIn(0, 100)
            val details = "📍 ${current.location} · ${km(current.reachedMeters)}/${km(current.totalMeters)} km (${percent}%)"
            val song = track?.let {
                listOfNotNull(it.title.takeIf(String::isNotBlank), it.artist?.takeIf(String::isNotBlank))
                    .joinToString(" — ")
            }
            val state = buildString {
                append("To ${current.destination} · ${km(current.remainingMeters)} km left · ETA $eta")
                if (!song.isNullOrBlank()) append(" · 🎵 $song")
            }
            listOf(
                AppSignal(
                    id = "touring:${current.startedAtMs}",
                    packageName = TOURING_PACKAGE_NAME,
                    appLabel = "Motorcycle Touring",
                    since = current.startedAtMs,
                    isGame = false,
                    presenceDetails = details.take(128),
                    presenceState = state.take(128),
                ),
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun start() = Unit
    override fun stop() = Unit

    fun begin(destination: String, progress: TouringProgressSnapshot, remainingSeconds: Int, location: String = "Locating…") {
        session.value = TouringSession(
            destination = destination,
            location = location,
            reachedMeters = progress.reachedMeters,
            remainingMeters = progress.remainingMeters,
            totalMeters = progress.totalMeters,
            remainingSeconds = remainingSeconds,
            startedAtMs = System.currentTimeMillis(),
        )
    }

    fun update(progress: TouringProgressSnapshot, remainingSeconds: Int, location: String? = null) {
        val current = session.value ?: return
        session.value = current.copy(
            location = location ?: current.location,
            reachedMeters = progress.reachedMeters,
            remainingMeters = progress.remainingMeters,
            totalMeters = progress.totalMeters,
            remainingSeconds = remainingSeconds,
        )
    }

    fun finish() {
        session.value = null
    }
}
