package com.tingke.demo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tingke.demo.data.Capture
import com.tingke.demo.data.CaptureStore
import com.tingke.demo.media.NoSessionAccessException
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.media.NowPlayingReader
import com.tingke.demo.media.PlayerSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class UiState(
    val permissionGranted: Boolean = false,
    val sessions: List<PlayerSnapshot> = emptyList(),
    val selectedPackage: String? = null,
    val error: String? = null,
    val note: String = "",
    val segmentStartMs: Long? = null,
    val segmentPackage: String? = null,
    val captures: List<Capture> = emptyList(),
    /** 预览容器宽度，用来模拟华为侧边面板 / 服务卡片的窄容器 */
    val containerWidthDp: Float = 320f,
    val cardDark: Boolean = true,
    val showDebug: Boolean = false,
    val savedTick: Int = 0
) {
    val current: PlayerSnapshot?
        get() = sessions.firstOrNull { it.packageName == selectedPackage } ?: sessions.firstOrNull()

    /** 只在「同一个 App 的同一个会话」上才把起点和当前位置组成片段 */
    val segment: Pair<Long, Long>?
        get() {
            val start = segmentStartMs ?: return null
            val snapshot = current ?: return null
            if (segmentPackage != null && segmentPackage != snapshot.packageName) return null
            return start to snapshot.positionMs
        }
}

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val reader = NowPlayingReader(application)
    private val store = CaptureStore(application)

    private val _state = MutableStateFlow(
        UiState(
            permissionGranted = NotificationAccess.isGranted(application),
            captures = store.load()
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var pollJob: Job? = null

    init {
        if (_state.value.permissionGranted) startPolling()
    }

    /** 从系统设置页返回时调用 */
    fun onResumeCheck() {
        val granted = NotificationAccess.isGranted(getApplication())
        if (granted != _state.value.permissionGranted) {
            _state.update { it.copy(permissionGranted = granted) }
        }
        if (granted && pollJob?.isActive != true) startPolling()
    }

    fun refreshNow() {
        viewModelScope.launch { pollOnce() }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                pollOnce()
                delay(1_000L)
            }
        }
    }

    /**
     * 每秒读一次。
     * 之所以要轮询而不是订阅：MediaSessionManager 没有跨进程的元数据回调，
     * 而 position 本身是快照，只能靠定时读 + speed 外推。
     */
    private fun pollOnce() {
        val result = runCatching { reader.readAll() }
        result.onSuccess { list ->
            _state.update { it.copy(sessions = list, error = null) }
        }.onFailure { error ->
            val lost = error is NoSessionAccessException
            _state.update { s ->
                s.copy(
                    sessions = emptyList(),
                    permissionGranted = if (lost) false else s.permissionGranted,
                    error = if (lost) null else (error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }

    // ---------------------------------------------------------------- 交互

    fun selectSession(packageName: String) {
        _state.update { it.copy(selectedPackage = packageName, segmentStartMs = null, segmentPackage = null) }
    }

    fun updateNote(text: String) {
        _state.update { it.copy(note = text.take(60)) }
    }

    fun setContainerWidth(dp: Float) {
        _state.update { it.copy(containerWidthDp = dp) }
    }

    fun toggleCardTheme() {
        _state.update { it.copy(cardDark = !it.cardDark) }
    }

    fun toggleDebug() {
        _state.update { it.copy(showDebug = !it.showDebug) }
    }

    fun markSegmentStart() {
        val snapshot = _state.value.current ?: return
        _state.update {
            it.copy(segmentStartMs = snapshot.positionMs, segmentPackage = snapshot.packageName)
        }
    }

    fun clearSegment() {
        _state.update { it.copy(segmentStartMs = null, segmentPackage = null) }
    }

    fun save() {
        val s = _state.value
        val snapshot = s.current ?: return
        val start = s.segmentStartMs
        val capture = Capture(
            id = UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
            title = snapshot.title,
            creator = snapshot.creator,
            platformLabel = snapshot.platform.label,
            packageName = snapshot.packageName,
            positionMs = snapshot.positionMs,
            durationMs = snapshot.durationMs,
            segmentStartMs = start,
            segmentEndMs = if (start != null) snapshot.positionMs else null,
            note = s.note.trim(),
            trackIndex = snapshot.trackIndex,
            trackTotal = snapshot.trackTotal
        )
        val merged = store.add(capture)
        _state.update {
            it.copy(
                captures = merged,
                note = "",
                segmentStartMs = null,
                segmentPackage = null,
                savedTick = it.savedTick + 1
            )
        }
    }

    fun clearCaptures() {
        _state.update { it.copy(captures = store.clear()) }
    }
}
