package com.sztu.life.campuscard

import com.ovolife.app.ui.component.dialog.MiuixDialogGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import com.sztu.life.ui.PageText
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixProgress
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.timetable.ui.DetailPageScaffold
import com.sztu.life.timetable.ui.ConflictNotice
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.rememberPageColors
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun YearMonth.label(): String {
    val locale = Locale.getDefault()
    return format(DateTimeFormatter.ofPattern(if (locale.language == "zh") "yyyy年M月" else "MMM yyyy", locale))
}

@Composable
internal fun WalletPage(ledger: WalletLedger) {
    val navigator = LocalNavigator.current
    val book by ledger.book.collectAsState()
    key(book) {
        val source = book
        if (source == null) {
            DetailPageScaffold(stringResource(R.string.wallet_title), { navigator.pop() }, {}) { modifier, _, _ ->
                Box(modifier, contentAlignment = Alignment.Center) { PageText(stringResource(R.string.wallet_expired)) }
            }
        } else WalletContent(source)
    }
}

@Composable
internal fun WalletContent(book: WalletBook) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val range by book.range.collectAsState()
    val months by book.months.collectAsState()
    val syncing by book.progress.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(book) {
        book.syncResult.collect { ok ->
            Toast.makeText(context, if (ok) R.string.wallet_done else R.string.wallet_sync_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val count = ChronoUnit.MONTHS.between(range.first, range.last).toInt() + 1
    val pager = rememberPagerState { count }
    fun month(index: Int) = range.last.minusMonths(index.toLong().coerceAtMost(count - 1L))
    val current = month(pager.settledPage)
    var picker by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<WalletEntry?>(null) }
    var details by remember { mutableStateOf(false) }
    val modal = picker || details
    SideEffect { navigator.blockDismissal(Route.Wallet, modal) }
    DisposableEffect(navigator) { onDispose { navigator.blockDismissal(Route.Wallet, false) } }
    BackHandler(enabled = modal) { picker = false; details = false }
    LaunchedEffect(current) { book.refresh(current) }
    val colors = rememberPageColors()
    DetailPageScaffold(stringResource(R.string.wallet_title), { navigator.pop() }, {}) { modifier, inner, scroll ->
        HorizontalPager(pager, modifier, reverseLayout = true) { index ->
            val m = month(index)
            val state = months[m] ?: WalletState()
            WalletList(m, state, inner, syncing, { picker = true }, { book.refresh(m, force = true) },
                { selected = it; details = true }, book::stopSync, scroll)
        }
    }
    AppDialog(show = picker, title = stringResource(R.string.wallet_month), onDismissRequest = { picker = false }) {
        val miuix = LocalUiMode.current == UiMode.Miuix
        val monthList = @Composable { modifier: Modifier ->
            LazyColumn(modifier) {
                items(count) { index ->
                    val m = month(index)
                    PageText(m.label(), color = if (m == current) colors.primary else colors.onBackground,
                        fontWeight = if (m == current) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable {
                            picker = false
                            scope.launch { pager.animateScrollToPage(index) }
                        }.padding(horizontal = if (miuix) 16.dp else 0.dp, vertical = 14.dp))
                }
            }
        }
        val listSize = Modifier.weight(1f, fill = false).heightIn(max = 320.dp)
        if (miuix) {
            MiuixDialogGroup(listSize) { monthList(Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(12.dp))
        } else monthList(listSize)
        WalletButton(stringResource(if (syncing == null) R.string.wallet_sync else R.string.wallet_stop)) {
            picker = false
            if (syncing != null) book.stopSync() else book.syncAll()
        }
    }
    selected?.let { row ->
        key(row.id, row.serial) {
            WalletDetail(row, details, { details = false }, { if (!details) selected = null }) { book.detail(row) }
        }
    }
}

@Composable
private fun WalletPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = rememberPageColors()
    if (LocalUiMode.current == UiMode.Miuix) {
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier.fillMaxWidth(), content = content)
    } else {
        Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = colors.surface) {
            Column(content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletList(
    month: YearMonth, state: WalletState, inner: PaddingValues, syncing: Pair<Int, Int>?,
    choose: () -> Unit, refresh: () -> Unit, select: (WalletEntry) -> Unit, stop: () -> Unit,
    scroll: ScrollBehavior? = null,
) {
    val colors = rememberPageColors()
    val data = state.data
    val days = remember(data) { data?.rows.orEmpty().groupBy { it.day } }
    val inset = if (LocalUiMode.current == UiMode.Miuix) 12.dp else 16.dp
    var pulled by remember(month) { mutableStateOf(false) }
    LaunchedEffect(state.loading) { if (!state.loading) pulled = false }
    val onPull = {
        pulled = true
        refresh()
    }
    val list = @Composable {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = inset, end = inset,
            top = inner.calculateTopPadding() + 10.dp, bottom = inner.calculateBottomPadding() + 32.dp)) {
            item("summary") {
                WalletPanel {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Row(
                            Modifier.clip(RoundedCornerShape(if (LocalUiMode.current == UiMode.Miuix) 14.dp else 10.dp))
                                .clickable(role = Role.Button, onClick = choose)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PageText(month.label(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                            val label = stringResource(R.string.wallet_month)
                            if (LocalUiMode.current == UiMode.Miuix) {
                                MiuixIcon(MiuixIcons.Symbol.ChevronForward.toImageVector(), label,
                                    Modifier.size(18.dp).rotate(90f), tint = colors.onSurfaceVariant)
                            } else Icon(Icons.Default.KeyboardArrowDown, label, tint = colors.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            for ((label, value) in listOf(R.string.wallet_expense to data?.expense, R.string.wallet_income to data?.income)) {
                                Column(Modifier.weight(1f)) {
                                    PageText(stringResource(label), fontSize = 13.sp, color = colors.onSurfaceVariant)
                                    AnimatedContent(value, label = "Monthly amount") {
                                        PageText(if (it.isNullOrEmpty()) "—" else "¥ $it", fontSize = 22.sp,
                                            fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(state.loading && data != null && !pulled) {
                            WalletProgress()
                        }
                        if (syncing != null) WalletButton(
                            stringResource(R.string.wallet_stop) + "  ${syncing.first}/${syncing.second}", stop,
                        )
                    }
                }
            }
            if (state.failed) item("failure") {
                Box(Modifier.padding(vertical = 12.dp)) {
                    ConflictNotice(stringResource(if (state.expired) R.string.wallet_expired else R.string.wallet_failed), inset = false)
                }
            }
            if (data == null && state.loading) item("skeleton") { WalletSkeleton() }
            if (data != null && days.isEmpty() && !state.loading && !state.failed) item("empty") {
                PageText(stringResource(R.string.wallet_empty), Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            days.forEach { (date, rows) ->
                item("day:$date") {
                    Column(Modifier.animateItem()) {
                        PageText(date, Modifier.padding(start = 12.dp, top = 20.dp, bottom = 8.dp),
                            fontSize = 13.sp, color = colors.onSurfaceVariant)
                        WalletPanel {
                            rows.forEachIndexed { index, row ->
                                if (index > 0) WalletDivider(Modifier.padding(horizontal = 18.dp),
                                    color = colors.outline.copy(alpha = .14f))
                                Row(Modifier.fillMaxWidth().clickable { select(row) }.padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                        PageText(row.type.ifBlank { row.merchant }.ifBlank { stringResource(R.string.wallet_unknown) },
                                            color = colors.onBackground, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                                        if (row.merchant.isNotBlank() && row.type.isNotBlank()) PageText(row.merchant,
                                            color = colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        PageText(row.signed, color = amountColor(row),
                                            fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                        PageText(row.time.drop(11).take(5), color = colors.onSurfaceVariant, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    CampusPullToRefresh(pulled && state.loading, state.failed, inner, scroll, onPull, content = list)
}

@Composable
private fun amountColor(row: WalletEntry): Color {
    val colors = rememberPageColors()
    val dark = colors.surface.luminance() < .4f
    return when {
        row.signed.startsWith("-") -> if (dark) Color(0xffff8585) else Color(0xffbf272e)
        row.credit -> if (dark) Color(0xff65d7ab) else Color(0xff087950)
        else -> colors.onBackground
    }
}

@Composable
private fun WalletSkeleton() {
    val pulse by rememberInfiniteTransition(label = "Wallet loading").animateFloat(.06f, .14f,
        infiniteRepeatable(tween(740), RepeatMode.Reverse), label = "Placeholder opacity")
    val colors = rememberPageColors()
    WalletPanel(Modifier.padding(top = 20.dp)) {
        repeat(4) {
            Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for (width in listOf(128, 60)) Spacer(Modifier.size(width.dp, 18.dp)
                    .background(colors.onBackground.copy(alpha = pulse), RoundedCornerShape(6.dp)))
            }
        }
    }
}

@Composable
internal fun WalletDetail(
    row: WalletEntry, show: Boolean, close: () -> Unit, finished: () -> Unit,
    fetch: suspend () -> List<Pair<String, String>>,
) {
    val colors = rememberPageColors()
    var extra by remember(row) { mutableStateOf<List<Pair<String, String>>?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(row, retry, show) {
        if (show && extra.isNullOrEmpty()) {
            extra = null
            extra = try { fetch() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        }
    }
    val failed = extra?.isEmpty() == true
    AppDialog(show = show, title = stringResource(R.string.wallet_detail), onDismissRequest = close,
        onDismissFinished = finished) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            PageText(row.merchant.ifBlank { row.type }, color = colors.onBackground, fontSize = 17.sp, textAlign = TextAlign.Center)
            PageText(row.signed, Modifier.padding(vertical = 12.dp), fontSize = 32.sp, fontWeight = FontWeight.Bold,
                color = amountColor(row))
            WalletDivider(color = colors.outline.copy(alpha = .2f))
            AnimatedVisibility(extra == null) { WalletProgress() }
            val fallback = listOf(R.string.wallet_unit to row.unit, R.string.wallet_time to row.time,
                R.string.wallet_order to row.order, R.string.wallet_serial to row.serial,
                R.string.wallet_status to row.status, R.string.wallet_balance to row.balance)
                .filter { it.second.isNotBlank() }.map { stringResource(it.first) to it.second }
            SelectionContainer {
                Column(Modifier.fillMaxWidth().animateContentSize().padding(top = 6.dp)) {
                    (extra?.takeIf { it.isNotEmpty() } ?: fallback).forEach { (name, value) ->
                        val currency = walletCurrencySuffix.find(name)?.value
                        val label = if (currency == null) name else name.removeSuffix(currency) + "\u2060" + currency.trim()
                        val labelWeight = if (currency == null) .4f else .58f
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PageText(label, Modifier.weight(labelWeight), color = colors.onSurfaceVariant, fontSize = 14.sp)
                            PageText(value, Modifier.weight(1f - labelWeight), color = colors.onBackground, fontSize = 14.sp, textAlign = TextAlign.End)
                        }
                    }
                }
            }
            AnimatedVisibility(failed) {
                Box(Modifier.padding(top = 10.dp)) {
                    ConflictNotice(stringResource(R.string.wallet_missing), inset = false)
                }
            }
        }
        AppDialogActions(
            confirmText = stringResource(if (failed) R.string.login_form_retry else R.string.dialog_close),
            onConfirm = { if (failed) retry++ else close() },
        )
    }
}

private val walletCurrencySuffix = Regex("""\s*(?:（元）|\(元\)|\(CNY\))$""")

@Composable
private fun WalletButton(label: String, onClick: () -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixTextButton(text = label, modifier = Modifier.fillMaxWidth(), onClick = onClick,
            colors = MiuixButtonDefaults.textButtonColors(textColor = rememberPageColors().primary))
    } else TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

@Composable
private fun WalletDivider(modifier: Modifier = Modifier, color: Color) {
    if (LocalUiMode.current == UiMode.Miuix) MiuixDivider(modifier, color = color)
    else HorizontalDivider(modifier, color = color)
}

@Composable
private fun WalletProgress() {
    if (LocalUiMode.current == UiMode.Miuix) MiuixProgress(Modifier.fillMaxWidth(), height = 2.dp)
    else LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
}
