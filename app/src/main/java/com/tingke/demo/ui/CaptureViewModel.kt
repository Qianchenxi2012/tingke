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
import com.tingke.demo.data.UpdateChecker
import com.tingke.demo.data.UpdateInfo
import com.tingke.demo.data.UpdateInstaller
import com.tingke.demo.data.ItemPlacement
import com.tingke.demo.media.NoSessionAccessException
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.media.NowPlayingReader
import com.tingke.demo.media.PlayerSnapshot
import com.tingke.demo.ui.card.clearCoverMemoryCache
import com.tingke.demo.ui.theme.TingkePrefs
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.widget.TingkeWidgetProvider
import com.tingke.demo.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class UpdatePhase { IDLE, CHECKING, DOWNLOADING, READY, INSTALLING, ERROR }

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
    val savedTick: Int = 0,
    /** 采集页正在编辑的标签 */
    val draftTags: List<String> = emptyList(),
    val tagDraft: String = "",
    /** 刚保存的那条，手账页据此把视图飞过去 */
    val focusId: String? = null,
    val updatePhase: UpdatePhase = UpdatePhase.IDLE,
    val updateProgress: Int = 0,
    val updateInfo: UpdateInfo? = null,
    val updateError: String? = null,
    val updateNeedsPermission: Boolean = false
) {
    /** 最近用过的标签：记录按新到旧，所以直接去重取前几个 */
    val recentTags: List<String>
        get() = captures.asSequence()
            .flatMap { it.tags.asSequence() }
            .distinct()
            .take(10)
            .toList()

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

        // 启动后静默检查一次（一天最多一次），有新版本就直接在后台下好
        viewModelScope.launch {
            delay(3_000)
            autoCheckForUpdate()
        }

        if (_state.value.permissionGranted) startPolling()
    }

    /** 从系统设置页返回时调用 */
    fun onResumeCheck() {
        // 从「安装未知应用」页返回：权限给了就继续装
        if (_state.value.updateNeedsPermission && UpdateInstaller.canInstall(getApplication())) {
            _state.update { it.copy(updateNeedsPermission = false) }
            installUpdate()
        }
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

    fun updateTagDraft(text: String) {
        _state.update { it.copy(tagDraft = text.take(8)) }
    }

    fun toggleTag(tag: String) {
        _state.update { s ->
            s.copy(
                draftTags = if (tag in s.draftTags) s.draftTags - tag
                else (s.draftTags + tag).distinct().take(5)
            )
        }
    }

    fun addTagFromDraft() {
        val tag = _state.value.tagDraft.trim()
        if (tag.isEmpty()) return
        _state.update { s ->
            s.copy(
                draftTags = (s.draftTags + tag).distinct().take(5),
                tagDraft = ""
            )
        }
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
            coverFile = coverFile,
            tags = s.draftTags
        )
        val merged = store.add(capture)
        Log.i(
            NowPlayingReader.TAG,
            "保存记录 id=${capture.id.take(8)} pkg=${capture.packageName} " +
                "pos=${capture.positionMs}/${capture.durationMs} " +
                "segment=${capture.segmentStartMs}..${capture.segmentEndMs} " +
                "noteLen=${capture.note.length} cover=${coverFile ?: "无"} " +
                "tags=${capture.tags} 库内共 ${merged.size} 条"
        )

        // 落位：优先贴着同标签的旧卡片，没有则顺延到已有内容下方
        val board = _board.value
        val anchors = merged.asSequence()
            .filter { it.id != capture.id && it.tags.any { t -> t in capture.tags } }
            .mapNotNull { board.cards[it.id] }
            .toList()
        val seed = capture.id.hashCode().toLong()
        val card = BoardStore.placeNearTag(
            existing = board.cards.values.toList(),
            anchors = anchors,
            index = merged.indexOfFirst { it.id == capture.id },
            seed = seed
        )
        val notes = if (capture.note.isNotBlank()) {
            board.notes + (capture.id to BoardStore.defaultNote(card, seed))
        } else {
            board.notes
        }
        _board.value = board.copy(cards = board.cards + (capture.id to card), notes = notes)
        boardStore.save(_board.value)

        _state.update {
            it.copy(
                captures = merged,
                note = "",
                draftTags = emptyList(),
                tagDraft = "",
                segmentStartMs = null,
                segmentPackage = null,
                savedTick = it.savedTick + 1,
                focusId = capture.id
            )
        }
        syncWidget()
    }

    /** 用户点击或启动时自动触发；自动模式下 24 小时内不重复请求 */
    fun checkUpdate(manual: Boolean = true) {
        val current = _state.value
        if (current.updatePhase == UpdatePhase.CHECKING ||
            current.updatePhase == UpdatePhase.DOWNLOADING
        ) return

        _state.update {
            it.copy(updatePhase = UpdatePhase.CHECKING, updateError = null, updateInfo = null)
        }
        viewModelScope.launch {
            val result = UpdateChecker.check(BuildConfig.VERSION_NAME)
            val info = result.getOrNull()
            when {
                result.isFailure -> _state.update {
                    it.copy(updatePhase = UpdatePhase.ERROR, updateError = result.exceptionOrNull()?.message)
                }
                info == null -> _state.update { it.copy(updatePhase = UpdatePhase.IDLE) }
                info.isNewer -> {
                    _state.update { it.copy(updateInfo = info) }
                    startDownload(info)
                }
                else -> _state.update { it.copy(updatePhase = UpdatePhase.IDLE, updateInfo = info) }
            }
            if (manual) prefs.lastUpdateCheckAt = System.currentTimeMillis()
        }
    }

    private fun autoCheckForUpdate() {
        if (!prefs.updateCheckEnabled) return
        val last = prefs.lastUpdateCheckAt
        if (System.currentTimeMillis() - last < 24 * 60 * 60 * 1000L) return
        prefs.lastUpdateCheckAt = System.currentTimeMillis()
        checkUpdate(manual = false)
    }

    /** 后台静默下载：不需要用户点任何按钮，下完只留一个「安装」入口 */
    private fun startDownload(info: UpdateInfo) {
        _state.update { it.copy(updatePhase = UpdatePhase.DOWNLOADING, updateProgress = 0) }
        viewModelScope.launch {
            val result = UpdateInstaller.download(
                context = getApplication(),
                info = info,
                onProgress = { percent ->
                    _state.update { s -> s.copy(updateProgress = percent) }
                }
            )
            result.onSuccess { file ->
                Log.i(NowPlayingReader.TAG, "更新包已就绪：${file.name}")
                _state.update {
                    it.copy(
                        updatePhase = UpdatePhase.READY,
                        updateProgress = 100,
                        updateNeedsPermission = !UpdateInstaller.canInstall(getApplication())
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        updatePhase = UpdatePhase.ERROR,
                        updateError = error.message ?: "下载失败"
                    )
                }
            }
        }
    }

    /** 调起系统安装器；没有「安装未知应用」权限时先去授权，回来后自动继续 */
    fun installUpdate() {
        val version = _state.value.updateInfo?.version ?: return
        val file = java.io.File(getApplication<android.app.Application>().cacheDir, "update/tingke-$version.apk")
        if (!UpdateInstaller.canInstall(getApplication())) {
            _state.update { it.copy(updateNeedsPermission = true) }
            UpdateInstaller.openInstallPermission(getApplication())
            return
        }
        _state.update { it.copy(updatePhase = UpdatePhase.INSTALLING, updateNeedsPermission = false) }
        UpdateInstaller.install(getApplication(), file).onFailure { error ->
            _state.update {
                it.copy(updatePhase = UpdatePhase.READY, updateError = error.message)
            }
        }
    }

    fun dismissUpdate() {
        _state.update {
            it.copy(updateInfo = null, updateError = null, updateNeedsPermission = false)
        }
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
