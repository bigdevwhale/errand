package app.errand.ui.run

import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.errand.R
import app.errand.container
import app.errand.data.Currency
import app.errand.data.Item
import app.errand.data.Run
import app.errand.data.Weather
import app.errand.domain.Qty
import app.errand.domain.Rules
import app.errand.domain.Shelf
import app.errand.domain.Walk
import app.errand.ui.components.Stamp
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import app.errand.ui.Go
import app.errand.ui.Home
import app.errand.ui.T
import app.errand.ui.art.Art
import app.errand.ui.art.StringBag
import app.errand.ui.components.Chip
import app.errand.ui.components.Field
import app.errand.ui.waybill.ItemSheet
import app.errand.ui.components.FormLine
import app.errand.ui.components.PrimaryButton
import app.errand.ui.components.SectionTitle
import app.errand.ui.components.Sheet
import app.errand.ui.components.SoftButton
import app.errand.ui.components.TextLink
import app.errand.ui.components.TopBar
import app.errand.ui.components.waybill
import app.errand.ui.components.weight
import app.errand.ui.components.worn
import app.errand.ui.ctx
import app.errand.ui.theme.S
import app.errand.ui.theme.SType
import app.errand.ui.theme.Sign
import app.errand.ui.waybill.LineRow
import app.errand.ui.waybill.Tag
import kotlinx.coroutines.launch

/**
 * The run: a shop at a time, the waybill in the order things lie on its shelves, ticked into the bag.
 * Then home to hand it in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunScreen(home: Home, go: Go, startShop: Long? = null, startDeliver: Boolean = false) {
    val run = home.open
    if (run == null) {
        // Delivered or called off elsewhere.
        LaunchedEffect(Unit) { go.office() }
        return
    }
    val c = ctx()
    val container = c.container
    val shops = remember(run, home.shops) { if (run.shopIds.isNotEmpty()) run.shopIds.mapNotNull(home::shop) else home.shops }
    var shop by rememberSaveable { mutableLongStateOf(startShop ?: shops.firstOrNull()?.id ?: 0L) }
    var pricing by rememberSaveable { mutableLongStateOf(0L) }
    var unordered by rememberSaveable { mutableStateOf(false) }
    var deliver by rememberSaveable { mutableStateOf(startDeliver) }
    var cancel by rememberSaveable { mutableStateOf(false) }
    var lastTaken by rememberSaveable { mutableLongStateOf(0L) }
    // Editing a line mid-run (long press) and a line forgotten at home (#2, #3).
    var editing by rememberSaveable { mutableLongStateOf(0L) }
    var forgot by rememberSaveable { mutableStateOf("") }
    fun addForgot() {
        val t = forgot.trim()
        if (t.isEmpty()) return
        val (name, qty) = app.errand.domain.Qty.split(t, home.ru)
        forgot = ""
        container.write { office.order(name, qty, office.me(c.getString(R.string.me)), shopId = 0) }
    }
    val walk = home.walk(shop)
    val bag = home.bag
    val load = Rules.grams(bag) / (home.settings.carryKg * 1000f)
    val noted = bag.sumOf { it.price }
    // The run as a game: the pay so far, the picks along the route, the pace against the shop's record.
    val coldLast = home.settings.coldLast
    val picks = Walk.picks(shop, bag)
    val streak = Walk.streak(picks, home.aisles.filter { it.shopId == shop }, coldLast)
    val pace = if (picks.size >= 2) (picks.last().takenAt - picks.first().takenAt) / (picks.size - 1) else null
    val best = remember(shop, home.done.size) { if (shop == 0L) null else Walk.best(shop, home.items, home.done) }
    val live = remember(bag, home.due, noted) {
        val (route, record) = Walk.score(run, bag, home.items, home.runs, home.aisles, coldLast)
        Rules.pay(run.copy(route = route, record = record), bag, home.due.count { it.outOn != run.id }, System.currentTimeMillis(), Weather.FAIR, noted).total
    }
    var undo by remember { mutableStateOf(false) }
    // The moment to undo starts once the price sheet, if any, is closed.
    LaunchedEffect(lastTaken, pricing == 0L) { if (lastTaken != 0L && pricing == 0L) { undo = true; kotlinx.coroutines.delay(6000); undo = false } }

    Box(Modifier.fillMaxSize().background(S.c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(stringResource(R.string.run_n, run.number), go::office) {
                Text(T.duration(c, home.now - run.startedAt), style = SType.Typed.copy(color = S.c.muted), modifier = Modifier.padding(end = 4.dp))
                IconButton(onClick = { cancel = true }) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel_run), tint = S.c.muted) }
            }
            if (shops.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shops.forEach { s -> Chip(s.name + countIn(home, s.id), shop == s.id) { shop = s.id } }
                if (run.shopIds.isEmpty()) Chip(stringResource(R.string.other_shop), shop == 0L) { shop = 0 }
            }

            // The bag and the money.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val jolt = remember { Animatable(1f) }
                LaunchedEffect(bag.size) { if (bag.isNotEmpty() && !Art.still) { jolt.snapTo(1.12f); jolt.animateTo(1f, tween(260)) } }
                StringBag(bag.map { Shelf.of(it.shelf) }, load, Modifier.size(78.dp, 96.dp).scale(jolt.value))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.bag_weight, weight(Rules.grams(bag), home.ru), home.settings.carryKg), style = SType.Strong.copy(color = if (load > 1f) S.c.stamp else S.c.ink))
                    Text(stringResource(R.string.bag_count, bag.count { !it.offList }, bag.count { !it.offList } + home.due.size), style = SType.Muted)
                    if (run.budget > 0) Text(
                        stringResource(R.string.budget_noted, home.money(run.budget), home.money(noted)),
                        style = SType.Muted.copy(color = if (noted > run.budget) S.c.stamp else S.c.muted),
                    ) else if (noted > 0) Text(stringResource(R.string.noted, home.money(noted)), style = SType.Muted)
                    if (load > 1f) Text(stringResource(R.string.bag_heavy), style = SType.Small.copy(color = S.c.stamp))
                }
                Earned(live)
            }
            // Along the route, and the pace against the shop's record.
            // Always there in a shop, so the list never jumps under the finger.
            if (shop != 0L) Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (streak >= 2) Stamp(stringResource(R.string.run_streak, streak), S.c.enamel, angle = -4f, size = 13.sp)
                else if (picks.size >= 2) Text(stringResource(R.string.run_off_route), style = SType.Small.copy(color = S.c.muted))
                else Text(stringResource(R.string.run_route_hint, Rules.ROUTE), style = SType.Small.copy(color = S.c.muted), modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    if (pace != null) Text(stringResource(R.string.run_pace, T.pace(pace)), style = SType.TypedSmall.copy(color = if (best != null && pace < best) S.c.enamel else S.c.ink))
                    if (best != null) Text(stringResource(R.string.run_pace_best, T.pace(best)), style = SType.Small)
                    else if (pace != null) Text(stringResource(R.string.run_pace_first), style = SType.Small)
                }
            }

            val list = rememberLazyListState()
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 12.dp).clip(S.RXs).waybill(S.c.paper, S.c.rule, S.c.stamp, 0.dp),
                state = list,
                contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            ) {
                item {
                    Text(stringResource(if (home.aisles.any { it.shopId == shop && shop != 0L }) R.string.walk_learned else R.string.walk_plain), style = SType.Small, modifier = Modifier.padding(bottom = 6.dp, end = 8.dp))
                }
                if (walk.isEmpty()) item {
                    Text(stringResource(if (home.due.isEmpty()) R.string.walk_done else R.string.walk_done_here), style = SType.Sub, modifier = Modifier.padding(vertical = 18.dp))
                }
                itemsIndexed(walk, key = { _, it -> "d" + it.id }) { i, item ->
                    val out = item.outOn == run.id
                    LineRow(
                        i + 1, item, home, struck = out, showShop = false,
                        onLongClick = { editing = item.id },
                        onClick = {
                            if (!out) {
                                lastTaken = item.id
                                container.write { office.take(item, run, shop) }
                                if (home.settings.notePrices) pricing = item.id
                            }
                        },
                    ) {
                        if (out) Tag(stringResource(R.string.shelf_empty), S.c.faint)
                        IconButton(onClick = { container.write { office.out(item, run, !out) } }) {
                            Icon(if (out) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.RemoveShoppingCart, stringResource(if (out) R.string.shelf_back else R.string.shelf_empty), tint = S.c.faint, modifier = Modifier.size(20.dp))
                        }
                        Box(Modifier.size(26.dp).border(1.5.dp, S.c.muted, S.RXs))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(S.c.rule))
                }
                item(key = "forgot") {
                    Column(Modifier.padding(top = 10.dp, end = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Field(
                                forgot, { forgot = it.take(80) }, stringResource(R.string.run_add_line), Modifier.weight(1f),
                                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                                actions = KeyboardActions(onDone = { addForgot() }),
                            )
                            IconButton(onClick = ::addForgot, enabled = forgot.isNotBlank()) {
                                Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.add), tint = if (forgot.isNotBlank()) S.c.enamel else S.c.faint)
                            }
                        }
                        Text(stringResource(R.string.run_edit_hint), style = SType.Small, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (bag.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.in_the_bag)) }
                    itemsIndexed(bag, key = { _, it -> "b" + it.id }) { i, item ->
                        LineRow(i + 1, item, home, struck = true, showShop = false, onClick = { pricing = item.id }, onLongClick = { editing = item.id }) {
                            if (item.price > 0) Text(home.money(item.price), style = SType.TypedSmall.copy(color = S.c.ink))
                            if (item.offList) Tag(stringResource(if (bag.firstOrNull { it.offList }?.id == item.id) R.string.treat else R.string.unordered_short), S.c.violet, Modifier.padding(start = 6.dp))
                            Spacer(Modifier.width(6.dp))
                            Tick(item.id == lastTaken)
                        }
                    }
                }
            }

            // Just taken: a moment to put it back, if the finger slipped.
            val just = home.item(lastTaken)
            androidx.compose.animation.AnimatedVisibility(undo && just != null && just.runId == run.id && just.lineOf == app.errand.data.Line.TAKEN) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp).clip(S.RMd).background(S.c.ink).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.run_taken, just?.name.orEmpty()), style = SType.Muted.copy(color = S.c.paper), maxLines = 1, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = {
                        undo = false
                        just?.let { container.write { office.putBack(it) } }
                    }) { Text(stringResource(R.string.run_untake), style = SType.Strong.copy(color = S.c.brass)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.unordered), { unordered = true }, Modifier.weight(0.9f), icon = Icons.Rounded.Add)
                PrimaryButton(stringResource(R.string.home_deliver), { deliver = true }, Modifier.weight(1.1f), enabled = bag.isNotEmpty())
            }
        }

        val edited = home.item(editing)
        Sheet(edited != null, { editing = 0 }) { if (edited != null) ItemSheet(edited, home) { editing = 0 } }
        val priced = home.item(pricing)
        Sheet(priced != null, { pricing = 0 }) { if (priced != null) PriceSheet(priced, home) { pricing = 0 } }
        Sheet(unordered, { unordered = false }) { UnorderedSheet(home, run, shop) { unordered = false } }
        Sheet(deliver, { deliver = false }) { DeliverSheet(home, run, go) { deliver = false } }
        Sheet(cancel, { cancel = false }) {
            Text(stringResource(R.string.cancel_run_title), style = SType.Title)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.cancel_run_text), style = SType.Sub)
            Spacer(Modifier.height(18.dp))
            PrimaryButton(stringResource(R.string.keep_going), { cancel = false }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            TextLink(stringResource(R.string.cancel_run), {
                cancel = false
                container.write { office.cancel(run.id) }
                go.office()
            }, Modifier.align(Alignment.CenterHorizontally), color = S.c.stamp)
        }
    }
}

/** The pay so far, in brass tokens; each rise pops up as «+N». */
@Composable
private fun Earned(n: Int) {
    val shown by androidx.compose.animation.core.animateIntAsState(n, tween(if (Art.still) 0 else 500), label = "earned")
    var prev by remember { mutableStateOf(n) }
    val pop = remember { Animatable(0f) }
    var gain by remember { mutableStateOf(0) }
    LaunchedEffect(n) {
        if (n > prev && !Art.still) { gain = n - prev; pop.snapTo(1f); pop.animateTo(0f, tween(1100)) }
        prev = n
    }
    Box(contentAlignment = Alignment.TopEnd) {
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 14.dp)) {
            Text(stringResource(R.string.run_earned), style = SType.Small)
            Row(verticalAlignment = Alignment.CenterVertically) {
                app.errand.ui.office.Token(18.dp)
                Spacer(Modifier.width(6.dp))
                Text(shown.toString(), style = SType.Title.copy(fontSize = 24.sp))
            }
        }
        if (pop.value > 0f) Text(
            "+$gain", style = SType.Strong.copy(color = S.c.enamel),
            modifier = Modifier.offset(y = (-14 * (1 - pop.value)).dp).alpha(pop.value),
        )
    }
}

private fun countIn(home: Home, shopId: Long): String {
    val n = home.walk(shopId).count { it.outOn != home.open?.id }
    return if (n > 0) " · $n" else ""
}

/** The tick in the box: pressed like a stamp, with a little bounce on the one just taken. */
@Composable
private fun Tick(fresh: Boolean) {
    val k = remember { Animatable(if (fresh && !Art.still) 1.8f else 1f) }
    LaunchedEffect(fresh) { if (fresh && !Art.still) k.animateTo(1f, tween(220)) }
    Box(Modifier.size(26.dp).border(1.5.dp, S.c.muted, S.RXs), contentAlignment = Alignment.Center) {
        Text("✓", fontFamily = Sign, fontSize = 22.sp, color = S.c.stamp, modifier = Modifier.scale(k.value).rotate(-8f).worn(fresh.hashCode() + 3, 0.5f))
    }
}

/** What it cost, for the merchandiser's notebook; or put it back on the shelf. */
@Composable
private fun ColumnScope.PriceSheet(item: Item, home: Home, onClose: () -> Unit) {
    val c = ctx()
    val container = c.container
    var price by remember(item.id) { mutableStateOf(Currency.field(item.price, home.ru)) }
    val focus = remember { FocusRequester() }
    val last = home.notebook.firstOrNull { it.key == item.key }

    Text(item.name + if (item.qty.isNotEmpty()) " — ${item.qty}" else "", style = SType.Title)
    Spacer(Modifier.height(4.dp))
    if (last != null) Text(stringResource(R.string.price_last, home.money(last.last), T.ago(c, last.lastAt)), style = SType.Muted)
    Spacer(Modifier.height(12.dp))
    Field(
        price, { price = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(10) }, stringResource(R.string.price), Modifier.focusRequester(focus),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), suffix = home.currency.symbol,
    )
    LaunchedEffect(item.id) { if (!Art.still) runCatching { focus.requestFocus() } }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(stringResource(R.string.skip), onClose, Modifier.weight(1f))
        PrimaryButton(stringResource(R.string.save), {
            val p = Currency.parse(price) ?: 0
            if (p != item.price) container.write { office.notePrice(item, p) }
            onClose()
        }, Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    TextLink(stringResource(if (item.offList) R.string.remove_line else R.string.put_back), {
        container.write { office.putBack(item) }
        onClose()
    }, Modifier.align(Alignment.CenterHorizontally), color = S.c.stamp)
}

/** Picked up without an order: the first of a run is the courier's treat; more come off the pay. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnorderedSheet(home: Home, run: Run, shop: Long, onClose: () -> Unit) {
    val c = ctx()
    val container = c.container
    var text by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var client by rememberSaveable { mutableLongStateOf(home.me?.id ?: 0) }
    val first = home.bag.none { it.offList }

    Text(stringResource(R.string.unordered_title), style = SType.Title)
    Spacer(Modifier.height(6.dp))
    Text(stringResource(if (first) R.string.unordered_first else R.string.unordered_more, Rules.UNORDERED), style = SType.Muted)
    Spacer(Modifier.height(12.dp))
    Field(text, { text = it.take(60) }, stringResource(R.string.line_name))
    Spacer(Modifier.height(10.dp))
    Field(
        price, { price = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(10) }, stringResource(R.string.price),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), suffix = home.currency.symbol,
    )
    if (home.clients.size > 1) {
        SectionTitle(stringResource(R.string.line_client))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { home.clients.forEach { cl -> Chip(cl.name, client == cl.id) { client = cl.id } } }
    }
    Spacer(Modifier.height(18.dp))
    PrimaryButton(stringResource(R.string.into_bag), {
        val (name, qty) = Qty.split(text, home.ru)
        if (name.isNotBlank()) container.write { office.unordered(name, qty, run, shop, client, Currency.parse(price) ?: 0) }
        onClose()
    }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
}

/** At the door: the receipt, the weather out there, what stayed behind. Then the pay. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeliverSheet(home: Home, run: Run, go: Go, onClose: () -> Unit) {
    val c = ctx()
    val container = c.container
    val noted = home.bag.sumOf { it.price }
    var spent by rememberSaveable { mutableStateOf(Currency.field(noted, home.ru)) }
    var weather by rememberSaveable { mutableStateOf(Weather.FAIR) }
    val scope = rememberCoroutineScope()
    val forgotten = home.due.count { it.outOn != run.id }
    val out = home.due.size - forgotten
    // Handed in later than the run (forgotten for a day or two): the day can be chosen (#6).
    val zone = java.time.ZoneId.systemDefault()
    val startDay = java.time.Instant.ofEpochMilli(run.startedAt).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    var handDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    /** The moment it is handed in: the chosen day at the present hour, never before the run set out nor after now. */
    fun handedAt(): Long {
        val now = System.currentTimeMillis()
        if (handDay == today.toEpochDay()) return now
        val t = java.time.LocalDate.ofEpochDay(handDay).atTime(java.time.LocalTime.now(zone)).atZone(zone).toInstant().toEpochMilli()
        return t.coerceIn(run.startedAt, now)
    }

    Text(stringResource(R.string.deliver_title, run.number), style = SType.Title)
    Spacer(Modifier.height(10.dp))
    FormLine(stringResource(R.string.f_lines), home.bag.count { !it.offList }.toString())
    FormLine(stringResource(R.string.f_weight), weight(Rules.grams(home.bag), home.ru))
    if (out > 0) FormLine(stringResource(R.string.f_out), out.toString())
    if (forgotten > 0) FormLine(stringResource(R.string.f_forgotten), forgotten.toString(), valueColor = S.c.stamp)
    if (forgotten > 0) Text(stringResource(R.string.forgotten_note), style = SType.Small, modifier = Modifier.padding(top = 4.dp))
    SectionTitle(stringResource(R.string.receipt))
    Field(
        spent, { spent = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(10) }, stringResource(R.string.receipt_hint),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), suffix = home.currency.symbol,
    )
    if (run.budget > 0) Text(stringResource(R.string.budget_was, home.money(run.budget)), style = SType.Small, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    SectionTitle(stringResource(R.string.weather))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Weather.entries.forEach { w -> Chip(T.weather(c, w) + if (w.bonus > 0) " +${w.bonus}%" else "", weather == w) { weather = w } }
    }
    if (startDay.isBefore(today)) {
        val loc = java.util.Locale.getDefault()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM", loc)
        SectionTitle(stringResource(R.string.handed_when))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.handed_now), handDay == today.toEpochDay()) { handDay = today.toEpochDay() }
            Chip(stringResource(R.string.handed_start_day, startDay.format(fmt)), handDay == startDay.toEpochDay()) { handDay = startDay.toEpochDay() }
            val other = handDay != today.toEpochDay() && handDay != startDay.toEpochDay()
            Chip(if (other) java.time.LocalDate.ofEpochDay(handDay).format(fmt) else stringResource(R.string.handed_other), other) { picking = true }
        }
    }
    if (picking) HandDayDialog(startDay, today, handDay, { picking = false }) { handDay = it; picking = false }
    Spacer(Modifier.height(20.dp))
    PrimaryButton(stringResource(R.string.hand_in), {
        val sum = Currency.parse(spent) ?: 0
        scope.launch {
            container.office.deliver(run.id, weather, sum, handedAt())
            onClose()
            go.slip(run.id, fresh = true)
        }
    }, Modifier.fillMaxWidth())
}

/** A calendar from the day the run set out to today, for a waybill handed in late (#6). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HandDayDialog(from: java.time.LocalDate, to: java.time.LocalDate, day: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val utc = java.time.ZoneOffset.UTC
    val lo = from.atStartOfDay(utc).toInstant().toEpochMilli()
    val hi = to.atStartOfDay(utc).toInstant().toEpochMilli()
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = java.time.LocalDate.ofEpochDay(day).atStartOfDay(utc).toInstant().toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in lo..hi
            override fun isSelectableYear(year: Int) = year in from.year..to.year
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toEpochDay()) } ?: onDismiss()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) { androidx.compose.material3.DatePicker(state) }
}
