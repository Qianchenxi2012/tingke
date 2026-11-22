package com.tingke.demo.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tingke.demo.data.BoardState
import com.tingke.demo.data.BoardStore
import com.tingke.demo.data.Capture
import com.tingke.demo.data.CaptureStore
import com.tingke.demo.data.CoverStore
import com.tingke.demo.data.ItemPlacement
import com.tingke.demo.data.Mark
import com.tingke.demo.data.MarkKind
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
    private val boardStore = BoardStore(application)

    /** 画布布局与用户标记。独立于 UiState，避免拖动时把整页的采集状态一起重组 */
    private val _board = mutableStateOf(boardStore.load())
    val board: State<BoardState> = _board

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
            // 只在会话集合变化时打一条，避免每秒刷屏
            val signature = list.joinToString { "${it.packageName}:${it.title}" }
            if (signature != lastSessionSignature) {
                lastSessionSignature = signature
                Log.i(NowPlayingReader.TAG, "会话集合变化 → ${if (list.isEmpty()) "空" else signature}")
            }
            _state.update { it.copy(sessions = list, error = null) }
        }.onFailure { error ->
            val lost = error is NoSessionAccessException
            if (!lost) Log.w(NowPlayingReader.TAG, "读取失败：${error.javaClass.simpleName} ${error.message}")
            if (lost && lastSessionSignature != "LOST") {
                lastSessionSignature = "LOST"
                Log.w(NowPlayingReader.TAG, "通知使用权丢失")
            }
            _state.update { s ->
                s.copy(
                    sessions = emptyList(),
                    permissionGranted = if (lost) false else s.permissionGranted,
                    error = if (lost) null else (error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }

    /** 上一次打日志时的会话集合签名，用于去重 */
    private var lastSessionSignature: String = ""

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
        Log.i(
            NowPlayingReader.TAG,
            "保存记录 id=${capture.id.take(8)} pkg=${capture.packageName} " +
                "pos=${capture.positionMs}/${capture.durationMs} " +
                "segment=${capture.segmentStartMs}..${capture.segmentEndMs} " +
                "noteLen=${capture.note.length} cover=${coverFile ?: "无"} 库内共 ${merged.size} 条"
        )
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
        boardStore.clear()
        _board.value = BoardState()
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
        // 原来没有感受、现在写了：给它补一张便签的位置
        ensurePlacements()
        syncWidget()
    }

    fun deleteCapture(id: String) {
        val remaining = store.delete(id)
        _board.value = _board.value.without(id)
        boardStore.save(_board.value)
        _state.update { it.copy(captures = remaining) }
        syncWidget()
    }

    // ---------------------------------------------------------------- 画布

    /**
     * 给还没有位置的记录补一个默认摆放位；顺带给有感受的记录补一张便签。
     * 幂等：已经有位置的记录不会被移动。
     */
    fun ensurePlacements() {
        val captures = _state.value.captures
        if (captures.isEmpty()) return
        val current = _board.value
        var cards = current.cards
        var notes = current.notes
        var changed = false

        captures.forEachIndexed { index, capture ->
            val seed = capture.id.hashCode().toLong()
            val card = cards[capture.id]
            if (card == null) {
                val created = BoardStore.defaultCard(index, seed)
                cards = cards + (capture.id to created)
                changed = true
                if (capture.note.isNotBlank() && capture.id !in notes) {
                    notes = notes + (capture.id to BoardStore.defaultNote(created, seed))
                }
            } else if (capture.note.isNotBlank() && capture.id !in notes) {
                notes = notes + (capture.id to BoardStore.defaultNote(card, seed))
                changed = true
            }
        }

        if (changed) {
            _board.value = current.copy(cards = cards, notes = notes)
            boardStore.save(_board.value)
        }
    }

    /** 拖动中只改内存，抬手时再落盘 */
    fun moveCardBy(id: String, dx: Float, dy: Float) {
        val p = _board.value.cards[id] ?: return
        _board.value = _board.value.copy(
            cards = _board.value.cards + (id to p.copy(x = p.x + dx, y = p.y + dy))
        )
    }

    fun moveNoteBy(id: String, dx: Float, dy: Float) {
        val p = _board.value.notes[id] ?: return
        _board.value = _board.value.copy(
            notes = _board.value.notes + (id to p.copy(x = p.x + dx, y = p.y + dy))
        )
    }

    /** 双击微调角度：每次 2.5°，绕一圈回到原点 */
    fun rotateCardBy(id: String, delta: Float) {
        val p = _board.value.cards[id] ?: return
        _board.value = _board.value.copy(
            cards = _board.value.cards + (id to p.copy(rotation = p.rotation + delta))
        )
        boardStore.save(_board.value)
    }

    fun rotateNoteBy(id: String, delta: Float) {
        val p = _board.value.notes[id] ?: return
        _board.value = _board.value.copy(
            notes = _board.value.notes + (id to p.copy(rotation = p.rotation + delta))
        )
        boardStore.save(_board.value)
    }

    fun commitBoard() {
        boardStore.save(_board.value)
    }

    /** 在画布上盖一个标记，(x,y) 是标记中心的世界坐标 */
    fun addMark(kind: MarkKind, x: Float, y: Float, tone: Int = 0) {
        val (w, h) = when (kind) {
            MarkKind.CIRCLE -> 132f to 78f
            MarkKind.UNDERLINE -> 128f to 26f
            MarkKind.ARROW -> 136f to 74f
            MarkKind.STAR -> 46f to 46f
        }
        val tilts = floatArrayOf(-4.5f, 3.2f, -1.6f, 5.1f, 2.2f)
        val mark = Mark(
            id = UUID.randomUUID().toString(),
            kind = kind,
            x = x - w / 2f,
            y = y - h / 2f,
            w = w,
            h = h,
            rotation = tilts[_board.value.marks.size % tilts.size],
            tone = tone,
            seed = System.nanoTime()
        )
        _board.value = _board.value.copy(marks = _board.value.marks + mark)
        boardStore.save(_board.value)
        Log.d(NowPlayingReader.TAG, "盖了一个标记 ${kind.name} 于 ($x, $y)，共 ${_board.value.marks.size} 个")
    }

    fun moveMarkBy(id: String, dx: Float, dy: Float) {
        val marks = _board.value.marks.map {
            if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it
        }
        _board.value = _board.value.copy(marks = marks)
    }

    fun deleteMark(id: String) {
        _board.value = _board.value.copy(marks = _board.value.marks.filterNot { it.id == id })
        boardStore.save(_board.value)
    }

    /** 视图平移/缩放：拖动时高频调用，落盘交给调用方去抖 */
    fun setView(x: Float, y: Float, scale: Float, persist: Boolean = false) {
        _board.value = _board.value.copy(viewX = x, viewY = y, viewScale = scale)
        if (persist) boardStore.save(_board.value)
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
