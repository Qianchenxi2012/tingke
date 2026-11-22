package com.tingke.demo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tingke.demo.data.Capture
import com.tingke.demo.data.CaptureStore
import com.tingke.demo.data.CoverStore
import com.tingke.demo.media.NoSessionAccessException
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.media.NowPlayingReader
import com.tingke.demo.media.PlayerSnapshot
import com.tingke.demo.ui.card.clearCoverMemoryCache
import com.tingke.demo.ui.theme.TingkePrefs
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.widget.TingkeWidgetProvider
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
    val themeId: TingkeThemeId = TingkeThemeId.MACARON,
    val devUnlocked: Boolean = false,
    val devPreviewWidthDp: Int = 320,
    val savedTick: Int = 0
) {
    val current: PlayerSnapshot?
        get() = sessions.firstOrNull { it.packageName == selectedPackage } ?: sessions.firstOrNull()

    /** 只在同一个 App 的同一个会话上，才把起点和当前位置组成片段 */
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
    private val prefs = TingkePrefs(application)
    private val coverStore = CoverStore(application)
    private val store = CaptureStore(application, coverStore)

    private val _state: MutableStateFlow<UiState>
    val state: StateFlow<UiState>

    private var pollJob: Job? = null

    init {
        val cached = store.load()
        // 封面与记录双向对齐：删掉没人引用的图，再按 20MB 上限做一次 LRU
        runCatching {
            coverStore.prune(store.referencedCovers())
            coverStore.trimToSize()
        }
        _state = MutableStateFlow(
            UiState(
                permissionGranted = NotificationAccess.isGranted(application),
                captures = cached,
                themeId = prefs.themeId,
                devUnlocked = prefs.devUnlocked,
                devPreviewWidthDp = prefs.devPreviewWidthDp
            )
        )
        state = _state.asStateFlow()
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
     * 每秒读一次。MediaSessionManager 没有跨进程的元数据回调，
     * position 本身是快照，只能定时读 + 按倍速外推。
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

    // ---------------------------------------------------------------- 设置

    fun setTheme(id: TingkeThemeId) {
        prefs.themeId = id
        _state.update { it.copy(themeId = id) }
    }

    fun unlockDeveloper() {
        prefs.devUnlocked = true
        _state.update { it.copy(devUnlocked = true) }
    }

    fun relockDeveloper() {
        prefs.devUnlocked = false
        _state.update { it.copy(devUnlocked = false) }
    }

    fun setDevPreviewWidth(dp: Int) {
        prefs.devPreviewWidthDp = dp
        _state.update { it.copy(devPreviewWidthDp = dp) }
    }

    // ---------------------------------------------------------------- 交互

    fun selectSession(packageName: String) {
        _state.update { it.copy(selectedPackage = packageName, segmentStartMs = null, segmentPackage = null) }
    }

    fun updateNote(text: String) {
        _state.update { it.copy(note = text.take(60)) }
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
        val coverFile = snapshot.cover?.let { runCatching { coverStore.save(it) }.getOrNull() }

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
            trackTotal = snapshot.trackTotal,
            coverFile = coverFile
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
        syncWidget()
    }

    fun clearCaptures() {
        val cleared = store.clear()
        clearCoverMemoryCache()
        _state.update { it.copy(captures = cleared) }
        syncWidget()
    }

    /** 编辑单条：只允许改标题与感受，其余字段保持采集时的原样 */
    fun updateCapture(id: String, title: String, note: String) {
        val current = _state.value.captures.firstOrNull { it.id == id } ?: return
        val updated = current.copy(
            title = title.trim().ifBlank { current.title },
            note = note.trim()
        )
        _state.update { it.copy(captures = store.update(updated)) }
        syncWidget()
    }

    fun deleteCapture(id: String) {
        val remaining = store.delete(id)
        _state.update { it.copy(captures = remaining) }
        syncWidget()
    }

    /** 把最近一条同步到桌面小组件 */
    private fun syncWidget() {
        val latest = _state.value.captures.firstOrNull()
        TingkeWidgetProvider.remember(
            context = getApplication(),
            title = latest?.title.orEmpty(),
            note = latest?.note.orEmpty()
        )
    }
}
