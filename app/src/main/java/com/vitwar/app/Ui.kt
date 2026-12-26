package com.vitwar.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import coil.compose.AsyncImage

val Maroon = Color(0xFF6E0F2A)
val MaroonDeep = Color(0xFF4A0A1C)
val Cream = Color(0xFFFFF7EE)
val Gold = Color(0xFFF0B75E)
val Ink = Color(0xFF2A1114)
val Muted = Color(0xFF8A6F72)

fun egp(n: Int): String = "$n ج.م"

class AppState {
    val cart = mutableStateListOf<Line>()
    var name by mutableStateOf("")
    var phone by mutableStateOf("")
    var address by mutableStateOf("")
    var note by mutableStateOf("")
    var orderId by mutableStateOf<String?>(null)
    var orderNum by mutableStateOf(0L)
    val cartCount: Int get() = cart.sumOf { it.qty }
    val cartTotal: Int get() = cart.sumOf { it.total }
    fun add(l: Line) {
        val i = cart.indexOfFirst { it.itemId == l.itemId && it.size == l.size && it.extras.map { e -> e.n } == l.extras.map { e -> e.n } }
        if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + l.qty) else cart.add(l)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val st = remember { AppState() }
    val cats by Repo.cats().collectAsStateWithLifecycle(emptyList())
    val items by Repo.items().collectAsStateWithLifecycle(emptyList())
    val branches by Repo.branches().collectAsStateWithLifecycle(emptyList())
    val settings by Repo.settings().collectAsStateWithLifecycle(Settings())

    var screen by remember { mutableStateOf("home") }
    var activeCat by remember { mutableStateOf<String?>(null) }
    var sheetItem by remember { mutableStateOf<Item?>(null) }
    var cartOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { runCatching { Repo.signIn() } }

    Scaffold(
        containerColor = Cream,
        topBar = {
            TopBar(
                title = when (screen) {
                    "checkout" -> "إتمام الطلب"
                    "track" -> "طلبك"
                    else -> null
                },
                cartCount = st.cartCount,
                onBack = { screen = "home" },
                onCart = { cartOpen = true }
            )
        },
        bottomBar = {
            if (screen == "home" && st.cartCount > 0) CartBar(st.cartCount, st.cartTotal) { cartOpen = true }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (screen) {
                "checkout" -> CheckoutScreen(
                    st, branches, settings,
                    onDone = { id, num ->
                        st.orderId = id; st.orderNum = num; st.cart.clear(); screen = "track"
                    }
                )
                "track" -> TrackScreen(st)
                else -> HomeScreen(
                    cats, items, activeCat,
                    onCat = { activeCat = it },
                    onItem = { sheetItem = it }
                )
            }
        }
    }

    sheetItem?.let { item ->
        ItemSheet(item, settings, onDismiss = { sheetItem = null }) { line ->
            st.add(line); sheetItem = null
        }
    }

    if (cartOpen) {
        CartSheet(
            st,
            onDismiss = { cartOpen = false },
            onCheckout = { cartOpen = false; screen = "checkout" }
        )
    }
}

@Composable
fun TopBar(title: String?, cartCount: Int, onBack: () -> Unit, onCart: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Maroon).statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (title != null) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null, tint = Cream) }
            Text(title, color = Cream, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        } else {
            Text("ViTWAR", color = Cream, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
        }
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Gold).clickable { onCart() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.ShoppingCart, null, tint = Maroon, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (cartCount > 0) "$cartCount" else "السلة", color = Maroon, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun HomeScreen(cats: List<Cat>, items: List<Item>, activeCat: String?, onCat: (String) -> Unit, onItem: (Item) -> Unit) {
    val shown = remember(items, activeCat) {
        if (activeCat == null) items else items.filter { it.cat == activeCat }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 90.dp)) {
        item { Hero() }
        item {
            LazyRow(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Chip("الكل", activeCat == null) { onCat("") }
                }
                items(cats) { c ->
                    Chip(c.ar, activeCat == c.id) { onCat(c.id) }
                }
            }
        }
        items(shown) { it -> ItemCard(it) { onItem(it) } }
        if (shown.isEmpty()) item {
            Text("جاري التحميل…", color = Muted, modifier = Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Hero() {
    Box(Modifier.fillMaxWidth().height(300.dp)) {
        AsyncImage(
            model = Repo.ASSETS + "hero.webp",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, MaroonDeep.copy(alpha = 0.92f)))
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text("حلاوة بتتعمل", color = Cream, fontSize = 30.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp)
            Text("قدام عينك", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp)
            Spacer(Modifier.height(8.dp))
            Text("وافل · ميني بان كيك · براونيز · كنافة", color = Cream.copy(alpha = 0.85f), fontSize = 13.sp)
        }
    }
}

@Composable
fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) Maroon else Color.White)
            .border(1.dp, if (active) Maroon else Maroon.copy(alpha = 0.15f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, color = if (active) Cream else Ink, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun ItemCard(item: Item, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = Repo.img(item.img), contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(84.dp).clip(RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.ar, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (item.desc.isNotBlank()) Text(item.desc, color = Muted, fontSize = 12.sp, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            val from = item.sizes.minOfOrNull { it.price } ?: 0
            Text(if (item.sizes.size > 1) "من ${egp(from)}" else egp(from), color = Maroon, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (item.available) Maroon else Muted),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (item.available) Icons.Filled.Add else Icons.Filled.Close, null, tint = Cream, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(item: Item, settings: Settings, onDismiss: () -> Unit, onAdd: (Line) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sizeIdx by remember { mutableStateOf(0) }
    var qty by remember { mutableStateOf(1) }
    val picked = remember { mutableStateListOf<Extra>() }
    val groups = remember(settings.extras) { settings.extras.groupBy { it.g } }
    val size = item.sizes.getOrNull(sizeIdx)
    val unit = (size?.price ?: 0) + picked.sumOf { it.p }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Cream) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            AsyncImage(
                model = Repo.img(item.img), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(200.dp)
            )
            Column(Modifier.padding(16.dp)) {
                Text(item.ar, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
                if (item.desc.isNotBlank()) Text(item.desc, color = Muted, fontSize = 13.sp)
                if (item.sizes.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    Text("الحجم", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.sizes.forEachIndexed { i, s ->
                            Chip("${s.label} · ${s.price}", sizeIdx == i) { sizeIdx = i }
                        }
                    }
                }
                groups.forEach { (g, list) ->
                    Spacer(Modifier.height(14.dp))
                    Text(g, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list) { e ->
                            val on = picked.contains(e)
                            Chip("${e.n} +${e.p}", on) { if (on) picked.remove(e) else picked.add(e) }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White).clickable { if (qty > 1) qty-- },
                        contentAlignment = Alignment.Center) { Icon(Icons.Filled.Remove, null, tint = Maroon) }
                    Text("$qty", Modifier.padding(horizontal = 18.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White).clickable { qty++ },
                        contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, null, tint = Maroon) }
                    Spacer(Modifier.weight(1f))
                    Text(egp(unit * qty), color = Maroon, fontWeight = FontWeight.Black, fontSize = 20.sp)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        onAdd(
                            Line(item.id, item.ar, size?.k ?: "", size?.label ?: "", picked.toList(), qty, unit)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Maroon)
                ) { Text("أضف للسلة · ${egp(unit * qty)}", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartSheet(st: AppState, onDismiss: () -> Unit, onCheckout: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Cream) {
        Column(Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp)) {
            Text("السلة", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
            if (st.cart.isEmpty()) Text("السلة فاضية", color = Muted)
            st.cart.forEachIndexed { i, l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.name, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            (listOf(l.sizeLabel).filter { it.isNotBlank() } + l.extras.map { it.n }).joinToString(" · "),
                            color = Muted, fontSize = 12.sp
                        )
                        Text(egp(l.total), color = Maroon, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    IconButton(onClick = { if (l.qty > 1) st.cart[i] = l.copy(qty = l.qty - 1) else st.cart.removeAt(i) }) {
                        Icon(Icons.Filled.Remove, null, tint = Maroon)
                    }
                    Text("${l.qty}", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { st.cart[i] = l.copy(qty = l.qty + 1) }) {
                        Icon(Icons.Filled.Add, null, tint = Maroon)
                    }
                }
                Divider(color = Maroon.copy(alpha = 0.08f))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("الإجمالي", color = Ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(egp(st.cartTotal), color = Maroon, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onCheckout, enabled = st.cart.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Maroon)
            ) { Text("كمّل الطلب", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun CartBar(count: Int, total: Int, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Maroon).clickable { onClick() }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("السلة ($count)", color = Cream, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(egp(total), color = Gold, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun CheckoutScreen(st: AppState, branches: List<Branch>, settings: Settings, onDone: (String, Long) -> Unit) {
    var branchIdx by remember(branches) { mutableStateOf(0) }
    var type by remember { mutableStateOf("delivery") }
    var payment by remember { mutableStateOf("cash") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 30.dp)) {
        Text("الفرع", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        branches.forEachIndexed { i, b ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color.White).clickable { branchIdx = i }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = branchIdx == i, onClick = { branchIdx = i })
                Column {
                    Text(b.ar, fontWeight = FontWeight.Bold, color = Ink)
                    Text(b.address, color = Muted, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("الاستلام", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("توصيل", type == "delivery") { type = "delivery" }
            Chip("استلام من الفرع", type == "pickup") { type = "pickup" }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedTextField(st.name, { st.name = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            st.phone, { st.phone = it }, label = { Text("الموبايل") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        if (type == "delivery") {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(st.address, { st.address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(st.note, { st.note = it }, label = { Text("ملاحظات (اختياري)") }, modifier = Modifier.fillMaxWidth())

        Spacer(Modifier.height(16.dp))
        Text("الدفع", fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("كاش", payment == "cash") { payment = "cash" }
            Chip("إنستا باي", payment == "instapay") { payment = "instapay" }
        }
        if (payment == "instapay") {
            Spacer(Modifier.height(8.dp))
            Text(
                if (settings.instapay.isBlank()) "هنجيبلك رقم الإنستا باي على واتساب بعد الطلب."
                else "حوّل على ${settings.instapay} وابعت السكرين شوت على واتساب.",
                color = Muted, fontSize = 13.sp
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("الإجمالي", fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.weight(1f))
            Text(egp(st.cartTotal), color = Maroon, fontWeight = FontWeight.Black, fontSize = 20.sp)
        }
        if (err.isNotBlank()) Text(err, color = Color(0xFFB00020), fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                val b = branches.getOrNull(branchIdx) ?: return@Button
                if (st.name.isBlank() || st.phone.length < 8) { err = "اكتب اسمك ورقمك"; return@Button }
                if (type == "delivery" && st.address.isBlank()) { err = "اكتب العنوان"; return@Button }
                busy = true; err = ""
                scope.launch {
                    try {
                        val (id, num) = Repo.placeOrder(
                            b, type, st.name, st.phone, st.address, st.note, st.cart, payment, null
                        )
                        onDone(id, num)
                    } catch (e: Exception) {
                        err = "حصلت مشكلة، جرّب تاني"
                    } finally { busy = false }
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Maroon)
        ) { Text(if (busy) "بنسجّل…" else "أكّد الطلب · ${egp(st.cartTotal)}", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun TrackScreen(st: AppState) {
    val id = st.orderId ?: return
    val order by Repo.orderFlow(id).collectAsStateWithLifecycle(emptyMap())
    val steps = listOf("new" to "طلب جديد", "accepted" to "تم القبول", "preparing" to "بيتحضّر", "delivered" to "تم التسليم")
    val cur = (order["status"] as? String) ?: "new"
    val curIdx = steps.indexOfFirst { it.first == cur }.coerceAtLeast(0)

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("طلب #${order["num"] ?: st.orderNum}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(16.dp))
        steps.forEachIndexed { i, (_, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .background(if (i <= curIdx) Maroon else Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    if (i <= curIdx) Icon(Icons.Filled.Check, null, tint = Cream, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(label, color = if (i <= curIdx) Ink else Muted, fontWeight = if (i == curIdx) FontWeight.Bold else FontWeight.Normal)
            }
        }
        Spacer(Modifier.height(16.dp))
        Divider(color = Maroon.copy(alpha = 0.1f))
        Spacer(Modifier.height(12.dp))
        val items = order["items"] as? List<*>
        items?.forEach { raw ->
            val m = raw as? Map<*, *> ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text("${m["qty"]}× ${m["name"]}", color = Ink)
                Spacer(Modifier.weight(1f))
                Text(egp((m["line"] as? Number)?.toInt() ?: 0), color = Maroon)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("الإجمالي", fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(egp(((order["total"] as? Number)?.toInt()) ?: 0), color = Maroon, fontWeight = FontWeight.Black)
        }
    }
}
