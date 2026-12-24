package com.sztu.life.campuscard

import com.sztu.life.net.SessionExpiredException
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

internal fun walletToday(): YearMonth = YearMonth.now(ZoneId.of("Asia/Shanghai"))

internal data class WalletState(
    val data: WalletMonth? = null, val loading: Boolean = true,
    val failed: Boolean = false, val expired: Boolean = false,
)
internal data class WalletRange(val first: YearMonth, val last: YearMonth)

// Only splice a cached tail if the overlap, count and last complete reconciliation agree.
internal fun mergeWalletHead(head: WalletMonth, old: WalletMonth?, now: Long): WalletMonth? {
    if (old == null || head.pages < 2 || head.total < 1 || old.rows.size != old.total ||
        now - old.checked !in 0L..86_400_000L) return null
    val offset = head.total - old.total
    if (offset !in 0 until head.rows.size) return null
    val overlap = head.rows.drop(offset)
    if (overlap.map { it.id } != old.rows.take(overlap.size).map { it.id }) return null
    val rows = head.rows + old.rows.drop(overlap.size)
    if (rows.distinctBy { it.id }.size != head.total) return null
    return head.copy(rows = rows, updated = now, checked = old.checked)
}

internal class WalletBook(
    private val sessions: SecureSessionStore, val owner: String, parent: CoroutineScope,
    private val connect: (String) -> WalletSource = ::WalletApi,
) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]) + Dispatchers.IO)
    private val mutex = Mutex()
    private data class MonthRequest(val result: Deferred<Boolean>, var batch: Job?)
    private val active = mutableMapOf<YearMonth, MonthRequest>()
    val months = MutableStateFlow<Map<YearMonth, WalletState>>(emptyMap())
    val range = MutableStateFlow(WalletRange(walletToday(), walletToday()))
    init {
        scope.launch {
            runCatching { sessions.walletRead(owner, "range")?.split(',')?.let {
                val saved = WalletRange(YearMonth.parse(it.first()), maxOf(walletToday(), YearMonth.parse(it.last())))
                range.update { current -> if (current.first == current.last) saved else current }
            } }
        }
    }
    val syncResult = MutableSharedFlow<Boolean>()
    val progress = MutableStateFlow<Pair<Int, Int>?>(null)
    private var bulk: Job? = null
    private var api: WalletSource? = null
    private var apiTime = 0L
    private var balance: String? = null
    private var balanceMonth: YearMonth? = null

    fun close() {
        scope.cancel()
        months.value = emptyMap()
    }

    private fun verify() {
        scope.ensureActive()
        if (owner != sessions.walletOwner()) throw CancellationException()
    }

    private fun client(): WalletSource {
        verify()
        val now = System.currentTimeMillis()
        api?.takeIf { now - apiTime in 0L..300_000L }?.let { return it }
        val cookie = sessions.load(SessionKind.CAMPUS_CARD) ?: throw SessionExpiredException()
        verify()
        val next = connect(cookie)
        val bounds = WalletRange(next.shell.first, next.shell.last)
        verify()
        if (range.value != bounds) {
            range.value = bounds
            runCatching { sessions.walletWrite(owner, "range", "${bounds.first},${bounds.last}") }
        }
        apiTime = now
        api = next
        return next
    }

    fun onBalance(value: String) {
        val previous = balance
        balance = value
        val month = walletToday()
        if (previous == null || balanceMonth != month) {
            balanceMonth = month
            scope.launch {
                if (!refresh(month).await() && range.value.last == month) return@launch
                val last = range.value.last
                if (last != walletToday()) refresh(last).await()
                if (last > range.value.first) refresh(last.minusMonths(1))
            }
        } else if (value != previous) refresh(walletToday(), changed = true)
    }

    private fun publish(month: YearMonth, state: WalletState) {
        verify()
        months.update { it + (month to state) }
    }

    @Synchronized
    fun refresh(month: YearMonth, force: Boolean = false, changed: Boolean = false): Deferred<Boolean> =
        refreshMonth(month, force, changed, batch = null)

    @Synchronized
    private fun refreshMonth(month: YearMonth, force: Boolean, changed: Boolean, batch: Job?): Deferred<Boolean> {
        batch?.ensureActive()
        active[month]?.takeUnless { it.result.isCompleted || it.result.isCancelled }?.let {
            if (batch == null) it.batch = null
            return it.result
        }
        val request = scope.async(start = CoroutineStart.LAZY) {
            var old = months.value[month]?.data ?: runCatching {
                sessions.walletRead(owner, month.toString())?.let { Json.decodeFromString<WalletMonth>(it) }
            }.getOrNull()
            val previous = old
            val now = System.currentTimeMillis()
            val ttl = if (month >= walletToday().minusMonths(1)) 30_000L else 86_400_000L
            if (!force && !changed && old != null && now - old.updated in 0 until ttl) {
                publish(month, WalletState(old, loading = false))
                return@async true
            }
            publish(month, WalletState(old))
            try {
                val result = run {
                    val head = mutex.withLock {
                        val source = client()
                        require(month in source.shell.first..source.shell.last)
                        source.page(month, 1).also { ensureActive() }
                    }
                    val merged = if (force) null else mergeWalletHead(head, old, now)
                    if (merged != null) return@run merged
                    if (old == null && head.pages > 1) {
                        old = head
                        publish(month, WalletState(head))
                    }
                    val rows = head.rows.toMutableList()
                    for (number in 2..head.pages) {
                        delay(180)
                        verify()
                        val page = mutex.withLock {
                            ensureActive()
                            client().page(month, number).also { ensureActive() }
                        }
                        require(page.pages == head.pages)
                        rows.addAll(page.rows)
                        if (old?.updated == 0L && number < head.pages) {
                            old = head.copy(rows = rows.distinctBy { it.id })
                            publish(month, WalletState(old))
                        }
                    }
                    require(rows.distinctBy { it.id }.size == rows.size)
                    require(head.total < 0 || head.total == rows.size)
                    head.copy(rows = rows, updated = now, checked = now)
                }
                synchronized(this@WalletBook) {
                    ensureActive()
                    publish(month, WalletState(result, loading = false))
                    runCatching { sessions.walletWrite(owner, month.toString(), Json.encodeToString(result)) }
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                mutex.withLock { api = null }
                publish(month, WalletState(old, loading = false, failed = true, expired = e is SessionExpiredException))
                false
            } finally {
                if (!isActive) synchronized(this@WalletBook) {
                    if (active[month]?.result === coroutineContext.job && scope.isActive) {
                        months.update { it + (month to WalletState(previous, loading = false)) }
                    }
                }
            }
        }
        active[month] = MonthRequest(request, batch)
        request.start()
        return request
    }

    suspend fun detail(row: WalletEntry) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                client().details(row).also { verify() }
            } catch (e: Exception) {
                api = null
                throw e
            }
        }
    }

    @Synchronized
    fun syncAll() {
        if (bulk?.isActive == true) return
        bulk = scope.launch {
            val bounds = range.value
            val count = java.time.temporal.ChronoUnit.MONTHS.between(bounds.first, bounds.last).toInt() + 1
            try {
                for (index in 0 until count) {
                    progress.value = index + 1 to count
                    if (!refreshMonth(bounds.last.minusMonths(index.toLong()), force = true,
                            changed = false, batch = coroutineContext.job).await()) {
                        syncResult.emit(false)
                        return@launch
                    }
                    delay(500)
                }
                syncResult.emit(true)
            } finally {
                synchronized(this@WalletBook) {
                    if (bulk === coroutineContext.job) progress.value = null
                }
            }
        }
    }

    @Synchronized
    fun stopSync() {
        val batch = bulk ?: return
        batch.cancel()
        active.values.filter { it.batch === batch }.forEach { it.result.cancel() }
    }
}

internal class WalletLedger(
    private val sessions: SecureSessionStore, private val scope: CoroutineScope, card: CampusCardController,
) {
    val book = MutableStateFlow<WalletBook?>(null)
    init {
        scope.launch(Dispatchers.IO) {
            card.state.collect { state ->
                val owner = if (state == CampusCardState.LoggedOut) null else sessions.walletOwner()
                if (book.value?.owner != owner) {
                    book.value?.close()
                    book.value = owner?.let { WalletBook(sessions, it, scope) }
                }
                if (state is CampusCardState.Ready && !state.data.refreshing) book.value?.onBalance(state.data.balance)
            }
        }
    }
}
