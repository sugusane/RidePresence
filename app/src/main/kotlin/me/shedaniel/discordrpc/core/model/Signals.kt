package me.shedaniel.discordrpc.core.model

import android.graphics.Bitmap
import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind { MUSIC, VIDEO, PODCAST, AUDIOBOOK, UNKNOWN }

@Serializable
enum class SignalOrigin { MEDIA_SESSION, SPOTIFY_CONNECT, FOREGROUND_APP, MANUAL }

class Artwork(
    val url: String?,
    val bitmap: Bitmap?,
    val key: String,
) {
    override fun equals(other: Any?) = other is Artwork && other.key == key
    override fun hashCode() = key.hashCode()
    override fun toString() = "Artwork(key=$key, url=$url, bitmap=${bitmap != null})"
}

sealed interface Signal {
    val id: String
    val origin: SignalOrigin
    val packageName: String?
    val appLabel: String
    val since: Long
}

data class MediaSignal(
    override val id: String,
    override val origin: SignalOrigin,
    override val packageName: String?,
    override val appLabel: String,
    override val since: Long,
    val title: String,
    val artist: String?,
    val album: String?,
    val artwork: Artwork?,
    val durationMs: Long?,
    val positionMs: Long?,
    val positionAtMs: Long,
    val playbackSpeed: Float = 1f,
    val playing: Boolean,
    val kind: MediaKind,
    val deviceName: String? = null,
    val link: String? = null,
) : Signal {
    fun startedAtMs(): Long? = positionMs?.let { positionAtMs - (it / playbackSpeed.coerceAtLeast(0.01f)).toLong() }

    fun endsAtMs(): Long? {
        val start = startedAtMs() ?: return null
        val d = durationMs?.takeIf { it > 0 } ?: return null
        return start + (d / playbackSpeed.coerceAtLeast(0.01f)).toLong()
    }
}

data class AppSignal(
    override val id: String,
    override val packageName: String,
    override val appLabel: String,
    override val since: Long,
    val isGame: Boolean,
    val presenceDetails: String? = null,
    val presenceState: String? = null,
) : Signal {
    override val origin: SignalOrigin get() = SignalOrigin.FOREGROUND_APP
}
