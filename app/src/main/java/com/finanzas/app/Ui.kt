package com.finanzas.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Inicio", Icons.Filled.Home),
    Tab("Movimientos", Icons.Filled.Menu),
    Tab("Mi plan", Icons.Filled.Star),
    Tab("Análisis", Icons.Filled.Info),
    Tab("Perfil", Icons.Filled.Person)
)

// ---------- Helpers reutilizables ----------
@Composable
fun NumField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.filter(Char::isDigit)) }, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = modifier)
}

@Composable
fun TextF(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Graphite), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun AmountDialog(title: String, max: Long, initial: Long = 0, onDismiss: () -> Unit, onOk: (Long) -> Unit) {
    var t by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val v = t.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                NumField("Valor (COP)", t) { t = it }
                Text("Máximo: ${money(max)}", color = Silver, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(enabled = v in 1L..max, onClick = { onOk(v) }) { Text("Aceptar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ---------- Estructura principal ----------
@Composable
fun FinanzasApp(vm: FinanzasViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    var addType by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    var dist by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val accounts by vm.accounts.collectAsState()
    val txs by vm.txs.collectAsState()
    val pockets by vm.pockets.collectAsState()
    val debts by vm.debts.collectAsState()
    val goals by vm.goals.collectAsState()
    val recurrings by vm.recurrings.collectAsState()
    val receivables by vm.receivables.collectAsState()
    val s = remember(accounts, txs, pockets, goals, Payday.freqState) { summary(accounts, txs, pockets, goals, Payday.daysLeft(Payday.freqState)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Graphite) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 10.sp, maxLines = 1) }
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { addType = "EXPENSE" }, containerColor = Blue, contentColor = Color.White) {
                Icon(Icons.Filled.Add, contentDescription = "Registrar")
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> Dashboard(s, accounts, txs, pockets, debts, recurrings, onGo = { tab = it },
                    onDistribute = { dist = "Reparte tu dinero libre" to maxOf(s.free, 0L) }) { addType = it }
                1 -> Movements(txs, accounts, pockets, vm)
                2 -> PlanScreen(vm, s, txs, pockets, debts, goals, accounts, recurrings, receivables)
                3 -> AnalysisScreen(s, txs, pockets, debts, goals, accounts, recurrings, receivables)
                else -> ProfileScreen(vm, accounts, txs)
            }
        }
    }

    addType?.let { initial ->
        AddDialog(accounts, pockets, initial, onDismiss = { addType = null }) { type, amount, cat, acc, desc ->
            vm.addTx(type, amount, cat, acc, desc)
            addType = null
            if (type == "INCOME" && (pockets.isNotEmpty() || goals.isNotEmpty())) dist = "Reparte tu ingreso" to amount
        }
    }
    dist?.let { (title, amt) ->
        AllocateSheet(title, amt, pockets, goals, Payday.freq(ctx),
            onApply = { lines -> vm.applyPlan(lines); dist = null; Toast.makeText(ctx, "Dinero repartido", Toast.LENGTH_SHORT).show() },
            onSkip = { dist = null })
    }
}

@Composable
private fun RowScope.HeroStat(label: String, value: String) {
    Column(Modifier.weight(1f)) {
        Text(label, color = Color(0xFFBFD0FF), fontSize = 11.sp)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Dashboard(
    s: Summary, accounts: List<Account>, txs: List<Tx>, pockets: List<Pocket>,
    debts: List<Debt>, recurrings: List<Recurring>, onGo: (Int) -> Unit, onDistribute: () -> Unit, onQuick: (String) -> Unit
) {
    val inc = monthSum(txs, "INCOME")
    val exp = monthSum(txs, "EXPENSE")
    val spentToday = txs.filter { it.type == "EXPENSE" && isToday(it.dateMillis) }.sumOf { it.amount }
    val bstat = budgetStat(pockets, txs)
    val next = nextDue(debts, recurrings)
    val tips = mutableListOf<String>()
    if (txs.none { it.type == "INCOME" }) tips += "Empieza registrando tu primer ingreso con el botón «+ Ingreso»."
    val pend = pendingRecurrings(recurrings).size
    if (pend > 0) tips += "Tienes $pend pago(s) recurrente(s) por registrar: Mi plan → Recurrentes."
    if (s.free > 0 && pockets.any { it.monthlyTarget > 0 && it.balance < it.monthlyTarget })
        tips += "Tienes ${money(s.free)} sin asignar. Repártelos en Mi plan → Plan."
    debts.filter { it.remaining > 0 && daysUntil(it.dueDay) <= 5 }.forEach {
        val n = daysUntil(it.dueDay)
        tips += "${it.name} vence " + (if (n == 0) "hoy." else "en $n días.")
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF14337F)), modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Dinero disponible para gastar", color = Color(0xFFBFD0FF), fontSize = 14.sp)
                    Text(money(s.spendable), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("Hoy puedes gastar ${money(s.daily)}  ·  Esta semana ${money(s.weekly)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Quedan ${s.daysLeft} días " + (if (Payday.freqState == "MONTH") "del mes" else "de este período de pago") + ". Se calcula con tu dinero libre y tus bolsillos de gasto.", color = Color(0xFFBFD0FF), fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = Color(0x33FFFFFF))
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroStat("En cuentas", money(s.total))
                        HeroStat("Apartado", money(s.reserved))
                        HeroStat("Libre", money(maxOf(s.free, 0L)))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroStat("Gastado hoy", money(spentToday))
                        HeroStat("Gastado en el mes", money(exp))
                        HeroStat("Presupuesto", if (bstat.target > 0) money(maxOf(bstat.target - bstat.spent, 0L)) + " restante" else "Sin definir")
                    }
                    next?.let { n ->
                        Text("Próximo pago: ${n.name} · ${money(n.amount)} " + dueText(n), color = Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onQuick("EXPENSE") }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("− Gasto") }
                Button(onClick = { onQuick("INCOME") }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Green)) { Text("+ Ingreso") }
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            OutlinedButton(onClick = { ctx.startActivity(android.content.Intent(ctx, ScanActivity::class.java)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Escanear factura (foto o archivo)")
            }
        }
        if (txs.isEmpty()) item {
            val ctx2 = androidx.compose.ui.platform.LocalContext.current
            Panel {
                Text("Empieza en 3 pasos", fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { onGo(2) }) { Text("1. Crear mi presupuesto automático") }
                TextButton(onClick = { onQuick("INCOME") }) { Text("2. Registrar mi primer ingreso") }
                TextButton(onClick = { ctx2.startActivity(android.content.Intent(ctx2, ScanActivity::class.java)) }) { Text("3. Escanear una factura") }
            }
        }
        item {
            val b = budgetStat(pockets, txs)
            Panel {
                Text("Presupuesto del mes", fontWeight = FontWeight.SemiBold)
                if (b.target > 0) {
                    val pct = (b.spent * 100 / b.target).toInt()
                    val col = when { pct >= 90 -> Red; pct >= 75 -> Amber; else -> Blue }
                    LinearProgressIndicator(progress = { (b.spent.toFloat() / b.target).coerceIn(0f, 1f) }, color = col, modifier = Modifier.fillMaxWidth())
                    Text("Gastado ${money(b.spent)} de ${money(b.target)} ($pct%). Te quedan ${money(maxOf(b.target - b.spent, 0L))}.", fontSize = 13.sp)
                    pockets.filter { it.kind == "SPEND" && it.monthlyTarget > 0 }.map { p ->
                        p to txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount }
                    }.filter { it.second * 100 / it.first.monthlyTarget >= 75 }.take(3).forEach { (p, sp) ->
                        Text("• ${p.name}: ${sp * 100 / p.monthlyTarget}% usado", color = Amber, fontSize = 12.sp)
                    }
                } else {
                    Text("Aún no defines presupuesto. Ve a Mi plan → Presupuesto y deja que la app lo calcule por ti.", color = Silver, fontSize = 13.sp)
                }
            }
        }
        item {
            val shownPockets = pockets.filter { it.balance != 0L || it.monthlyTarget > 0 }
            if (shownPockets.isNotEmpty()) Panel {
                Text("Tus bolsillos: disponible y gastado", fontWeight = FontWeight.SemiBold)
                shownPockets.forEach { p ->
                    val spent = txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(p.name, fontSize = 13.sp)
                        Text("Disp. ${money(p.balance)} · Gastado ${money(spent)}", color = if (p.balance < 0) Red else Silver, fontSize = 12.sp)
                    }
                }
            }
        }
        if (tips.isNotEmpty()) {
            item {
                Panel {
                    Text("Qué hacer ahora", fontWeight = FontWeight.SemiBold)
                    tips.take(3).forEach { Text("• $it", color = Silver, fontSize = 13.sp) }
                }
            }
        }
        item {
            Panel {
                Text("Tu dinero", fontWeight = FontWeight.SemiBold)
                if (s.free > 0) TextButton(onClick = onDistribute) { Text("Repartir mi dinero libre (${money(s.free)})") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("En tus cuentas"); Text(money(s.total)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Apartado (obligaciones, ahorro, metas)", fontSize = 13.sp); Text(money(s.reserved), color = Silver) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Libre sin asignar"); Text(money(maxOf(s.free, 0L)), color = Blue) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Patrimonio neto (cuentas − deudas)", fontSize = 13.sp); Text(money(s.total - debts.sumOf { it.remaining }), color = Silver) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { Panel { Text("Ingresos del mes", color = Silver, fontSize = 12.sp); Text(money(inc), color = Green, fontWeight = FontWeight.SemiBold) } }
                Box(Modifier.weight(1f)) { Panel { Text("Gastos del mes", color = Silver, fontSize = 12.sp); Text(money(exp), color = Red, fontWeight = FontWeight.SemiBold) } }
            }
        }
        item { Text("Tus cuentas", fontWeight = FontWeight.SemiBold) }
        items(accounts) { a ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(a.name); Text(money(balanceOf(a, txs)), color = Silver)
            }
        }
        item { Text("Últimos movimientos", fontWeight = FontWeight.SemiBold) }
        if (txs.isEmpty()) item { Text("Aún no hay movimientos. Usa los botones de arriba para registrar el primero.", color = Silver) }
        items(txs.take(5)) { TxRow(it) }
    }
}

@Composable
private fun TxRow(t: Tx) {
    val sign = when (t.type) { "INCOME" -> "+"; "EXPENSE" -> "-"; else -> "" }
    val color = when (t.type) { "INCOME" -> Green; "EXPENSE" -> Red; else -> Silver }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.category)
            Text(dateLabel(t.dateMillis) + (if (t.description.isNotBlank()) " · " + t.description else ""), color = Silver, fontSize = 12.sp)
        }
        Text(sign + money(t.amount), color = color)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Movements(txs: List<Tx>, accounts: List<Account>, pockets: List<Pocket>, vm: FinanzasViewModel) {
    var selected by remember { mutableStateOf<Tx?>(null) }
    var editing by remember { mutableStateOf<Tx?>(null) }
    var toDelete by remember { mutableStateOf<Tx?>(null) }
    var filter by remember { mutableStateOf("ALL") }
    var viewing by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var lastDeleted by remember { mutableStateOf<Tx?>(null) }
    val mctx = LocalContext.current
    val ld = lastDeleted
    val base = when (filter) { "ALL" -> txs; "RECEIPT" -> txs.filter { it.attachment != null }; else -> txs.filter { it.type == filter } }
    val q = query.trim().lowercase()
    val qd = q.filter { it.isDigit() }
    val shown = if (q.isEmpty()) base else base.filter {
        it.category.lowercase().contains(q) || it.description.lowercase().contains(q) || (qd.isNotEmpty() && it.amount.toString().contains(qd))
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Movimientos", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter == "ALL", { filter = "ALL" }, label = { Text("Todos") })
                FilterChip(filter == "EXPENSE", { filter = "EXPENSE" }, label = { Text("Gastos") })
                FilterChip(filter == "INCOME", { filter = "INCOME" }, label = { Text("Ingresos") })
                FilterChip(filter == "TRANSFER", { filter = "TRANSFER" }, label = { Text("Transf.") })
                FilterChip(filter == "RECEIPT", { filter = "RECEIPT" }, label = { Text("Facturas") })
            }
        }
        item { TextF("Buscar (texto o valor)", query) { query = it } }
        if (ld != null) item {
            Panel {
                Text("Eliminaste: ${ld.category} ${money(ld.amount)}", fontSize = 13.sp)
                Row {
                    TextButton(onClick = { vm.restoreTx(ld); lastDeleted = null }) { Text("Deshacer") }
                    TextButton(onClick = { vm.purgeFile(ld); lastDeleted = null }) { Text("Cerrar", color = Silver) }
                }
            }
        }
        if (shown.isEmpty()) item { Text("Sin movimientos para mostrar.", color = Silver) }
        items(shown, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth().clickable { selected = t }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(catIcon(t.category), fontSize = 22.sp, modifier = Modifier.padding(end = 12.dp))
                Box(Modifier.weight(1f)) { TxRow(t) }
            }
        }
    }

    selected?.let { t ->
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF101114),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            val editable = t.type != "TRANSFER" && t.debtId == null
            val acc = accounts.firstOrNull { it.id == t.accountId }?.name ?: ""
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(catIcon(t.category) + "  " + t.category, fontSize = 16.sp)
                Text((if (t.type == "INCOME") "+" else if (t.type == "EXPENSE") "-" else "") + money(t.amount), fontSize = 36.sp, fontWeight = FontWeight.Bold,
                    color = when (t.type) { "INCOME" -> Green; "EXPENSE" -> Red; else -> Silver })
                Text(dateLabel(t.dateMillis) + " · " + acc, color = Silver, fontSize = 13.sp)
                if (t.description.isNotBlank()) Text(t.description, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                if (t.attachment != null) OutlinedButton(onClick = { viewing = t.attachment; selected = null }, modifier = Modifier.fillMaxWidth()) { Text("Ver factura") }
                else OutlinedButton(onClick = {
                    mctx.startActivity(android.content.Intent(mctx, ScanActivity::class.java).putExtra("attachTo", t.id)); selected = null
                }, modifier = Modifier.fillMaxWidth()) { Text("Adjuntar factura (foto o archivo)") }
                if (editable) {
                    Button(onClick = { editing = t; selected = null }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Editar") }
                    OutlinedButton(onClick = { vm.addTx(t.type, t.amount, t.category, t.accountId, t.description); selected = null }, modifier = Modifier.fillMaxWidth()) { Text("Duplicar (con fecha de hoy)") }
                }
                OutlinedButton(onClick = { toDelete = t; selected = null }, modifier = Modifier.fillMaxWidth()) { Text("Eliminar", color = Red) }
            }
        }
    }
    editing?.let { t ->
        AddDialog(accounts, pockets, t.type, initialAmount = t.amount, initialCategory = t.category, initialDesc = t.description,
            initialAccount = t.accountId, title = "Editar movimiento", onDismiss = { editing = null }) { type, amount, cat, acc, desc ->
            vm.editTx(t, type, amount, cat, acc, desc); editing = null
        }
    }
    viewing?.let { path ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text("Factura") },
            text = {
                val bmp = remember(path) { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }
                if (bmp != null) androidx.compose.foundation.Image(bmp, "Factura", Modifier.fillMaxWidth().heightIn(max = 480.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                else Text("No se encontró el archivo de la factura.")
            },
            confirmButton = { TextButton(onClick = { viewing = null }) { Text("Cerrar") } }
        )
    }
    toDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("¿Eliminar movimiento?") },
            text = { Text("${t.category}: ${money(t.amount)}. Se actualizarán saldos, bolsillos y deudas relacionados.") },
            confirmButton = { TextButton(onClick = { lastDeleted?.let { vm.purgeFile(it) }; vm.deleteTx(t); lastDeleted = t; toDelete = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
}

// ---------- Bloqueo ----------
@Composable
fun LockScreen(onPin: (String) -> Boolean, onBiometric: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$", fontSize = 56.sp, color = Blue, fontWeight = FontWeight.Bold)
        Text("Finanzas", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(6); error = false },
            label = { Text("PIN") }, singleLine = true, isError = error,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        if (error) Text("PIN incorrecto", color = Red, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { if (!onPin(pin)) { error = true; pin = "" } }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Desbloquear") }
        TextButton(onClick = onBiometric) { Text("Usar huella") }
    }
}

// ---------- Perfil ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileScreen(vm: FinanzasViewModel, accounts: List<Account>, txs: List<Tx>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasPin by remember { mutableStateOf(Security.hasPin(ctx)) }
    var pin by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var initial by remember { mutableStateOf("") }
    var showTransfer by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    var editAcc by remember { mutableStateOf<Account?>(null) }
    var importPick by remember { mutableStateOf(false) }
    var importAccId by remember { mutableLongStateOf(0L) }
    var showHelp by remember { mutableStateOf(false) }
    var lockDelay by remember { mutableLongStateOf(Security.lockDelay(ctx)) }
    val receiptFiles = remember(txs) { java.io.File(ctx.filesDir, "receipts").listFiles() ?: emptyArray() }
    val receiptsText = "Facturas guardadas: ${receiptFiles.size} archivos · " + "%.1f".format(receiptFiles.sumOf { it.length() } / 1_048_576.0) + " MB"
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()
    var notif by remember { mutableStateOf(Reminders.enabled(ctx)) }
    var pdfOffset by remember { mutableIntStateOf(0) }
    var pdfKind by remember { mutableStateOf("MONTH") }
    var showPdf by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { Reminders.set(ctx, true); notif = true } else toast("Sin permiso de notificaciones")
    }
    val exportXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) scope.launch { toast(vm.writeXlsx(uri)) }
    }
    val exportPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch { toast(vm.writePdf(uri, pdfKind, pdfOffset)) }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { toast(vm.writeBackup(uri)) }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch { toast(vm.writeCsv(uri)) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmRestore = uri
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { toast(vm.importCsv(uri, importAccId)) }
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Perfil y ajustes", fontSize = 22.sp, fontWeight = FontWeight.Bold) }

        item { Text("Cuentas", fontWeight = FontWeight.SemiBold) }
        items(accounts) { a ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, Modifier.weight(1f)); Text(money(balanceOf(a, txs)), color = Silver)
                TextButton(onClick = { editAcc = a }) { Text("Editar", fontSize = 12.sp) }
            }
        }
        item { TextF("Nueva cuenta (Nequi, Daviplata, banco...)", name) { name = it } }
        item { NumField("Saldo inicial (COP)", initial) { initial = it } }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.addAccount(name, initial.toLongOrNull() ?: 0L); name = ""; initial = "" },
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Crear cuenta") }
                OutlinedButton(onClick = { showTransfer = true }, enabled = accounts.size >= 2) { Text("Transferir entre cuentas") }
            }
        }

        item { HorizontalDivider() }
        item { Text("Seguridad", fontWeight = FontWeight.SemiBold) }
        if (hasPin) {
            item { Text("Bloqueo con PIN activo (con huella si tu teléfono la tiene).", color = Silver, fontSize = 12.sp) }
            item { Text("Pedir el PIN después de estar en segundo plano:", color = Silver, fontSize = 12.sp) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Al salir", 60_000L to "1 min", 300_000L to "5 min").forEach { (ms, label) ->
                        FilterChip(lockDelay == ms, { lockDelay = ms; Security.setLockDelay(ctx, ms) }, label = { Text(label) })
                    }
                }
            }
            item { OutlinedButton(onClick = { Security.clear(ctx); hasPin = false }) { Text("Quitar PIN") } }
        } else {
            item { NumField("Crear PIN (4 a 6 dígitos)", pin) { pin = it.take(6) } }
            item {
                Button(enabled = pin.length >= 4, onClick = { Security.setPin(ctx, pin); hasPin = true; pin = "" },
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Activar PIN") }
            }
        }

        item { HorizontalDivider() }
        item { Text("Recordatorios", fontWeight = FontWeight.SemiBold) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Avisarme de cuotas por vencer (3 días antes) y pagos recurrentes pendientes", Modifier.weight(1f), fontSize = 13.sp)
                Switch(checked = notif, onCheckedChange = { on ->
                    if (on) {
                        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else { Reminders.set(ctx, true); notif = true }
                    } else { Reminders.set(ctx, false); notif = false }
                })
            }
        }

        item { HorizontalDivider() }
        item { Text("Informes", fontWeight = FontWeight.SemiBold) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showPdf = true }) { Text("Informe PDF por período") }
                OutlinedButton(onClick = { exportXlsx.launch("finanzas-movimientos.xlsx") }) { Text("Excel (.xlsx)") }
            }
        }

        item { HorizontalDivider() }
        item { Text("Respaldo y exportación", fontWeight = FontWeight.SemiBold) }
        item { Text("El respaldo (.json) guarda cuentas, movimientos, bolsillos, deudas y metas. Guárdalo en un lugar seguro: no está cifrado.", color = Silver, fontSize = 12.sp) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportJson.launch("finanzas-respaldo.json") }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Crear respaldo") }
                OutlinedButton(onClick = { restore.launch(arrayOf("*/*")) }) { Text("Restaurar") }
                OutlinedButton(onClick = { exportCsv.launch("finanzas-movimientos.csv") }) { Text("Exportar CSV") }
                OutlinedButton(onClick = { importPick = true }) { Text("Importar extracto (CSV)") }
            }
        }
        item { Text(receiptsText + ". Las imágenes de facturas no entran en el respaldo.", color = Silver, fontSize = 12.sp) }

        item { HorizontalDivider() }
        item { Text("Ayuda", fontWeight = FontWeight.SemiBold) }
        item { OutlinedButton(onClick = { showHelp = true }) { Text("Manual de uso") } }
    }

    if (showHelp) ManualDialog { showHelp = false }
    if (importPick) AccountPickDialog("¿A qué cuenta pertenece el extracto?", accounts, { importPick = false }) { id ->
        importAccId = id; importPick = false; importCsv.launch(arrayOf("*/*"))
    }
    editAcc?.let { a ->
        var n by remember(a.id) { mutableStateOf(a.name) }
        var ini by remember(a.id) { mutableStateOf(a.initialBalance.toString()) }
        AlertDialog(
            onDismissRequest = { editAcc = null },
            title = { Text("Editar cuenta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextF("Nombre", n) { n = it }
                    NumField("Saldo inicial (COP)", ini) { ini = it }
                    Text("El saldo inicial es con el que empezó la cuenta; los movimientos se suman o restan a partir de ahí.", color = Silver, fontSize = 12.sp)
                    TextButton(onClick = { scope.launch { toast(vm.deleteAccount(a)) }; editAcc = null }) { Text("Eliminar cuenta", color = Red) }
                }
            },
            confirmButton = { TextButton(enabled = n.isNotBlank(), onClick = { vm.updateAccount(a.id, n, ini.toLongOrNull() ?: 0L); editAcc = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editAcc = null }) { Text("Cancelar") } }
        )
    }

    if (showPdf) {
        AlertDialog(
            onDismissRequest = { showPdf = false },
            title = { Text("Informe en PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Período", color = Silver, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WEEK" to "Semana", "MONTH" to "Mes", "QUARTER" to "Trimestre", "SEMESTER" to "Semestre", "YEAR" to "Año").forEach { (k, n) ->
                            FilterChip(pdfKind == k, { pdfKind = k }, label = { Text(n) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(pdfOffset == 0, { pdfOffset = 0 }, label = { Text("Actual") })
                        FilterChip(pdfOffset == 1, { pdfOffset = 1 }, label = { Text("Anterior") })
                    }
                    Text(Report.range(pdfKind, pdfOffset).label, color = Silver, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showPdf = false; exportPdf.launch("informe-" + pdfKind.lowercase() + ".pdf") }) { Text("Crear PDF") } },
            dismissButton = { TextButton(onClick = { showPdf = false }) { Text("Cancelar") } }
        )
    }

    if (showTransfer) TransferDialog(accounts, txs, onDismiss = { showTransfer = false }) { f, t, a -> vm.transfer(f, t, a); showTransfer = false }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("¿Restaurar respaldo?") },
            text = { Text("Se reemplazarán TODOS los datos actuales por los del archivo.") },
            confirmButton = { TextButton(onClick = { confirmRestore = null; scope.launch { toast(vm.restore(uri)) } }) { Text("Restaurar") } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferDialog(accounts: List<Account>, txs: List<Tx>, onDismiss: () -> Unit, onOk: (Long, Long, Long) -> Unit) {
    var from by remember { mutableLongStateOf(accounts[0].id) }
    var to by remember { mutableLongStateOf(accounts[1].id) }
    var amount by remember { mutableStateOf("") }
    val max = accounts.firstOrNull { it.id == from }?.let { balanceOf(it, txs) } ?: 0L
    val v = amount.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transferir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Desde", color = Silver, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { accounts.forEach { a -> FilterChip(from == a.id, { from = a.id }, label = { Text(a.name) }) } }
                Text("Hacia", color = Silver, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { accounts.forEach { a -> FilterChip(to == a.id, { to = a.id }, label = { Text(a.name) }) } }
                NumField("Valor (COP)", amount) { amount = it }
                Text("Disponible en la cuenta origen: ${money(max)}. Una transferencia no es ingreso ni gasto.", color = Silver, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(enabled = v in 1L..max && from != to, onClick = { onOk(from, to, v) }) { Text("Transferir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
