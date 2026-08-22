package com.mrgamer.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(
    logs: List<LoggedSessionEntity>,
    expenses: List<ExpenseEntity>,
    shiftDate: String
) {
    var period by remember { mutableStateOf("today") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLog by remember { mutableStateOf<LoggedSessionEntity?>(null) }

    val filteredLogs = remember(logs, period, searchQuery, shiftDate) {
        logs.filter { log ->
            when (period) {
                "today" -> log.shiftDate == shiftDate
                "week" -> {
                    val logDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(log.shiftDate)
                    val weekAgo = Date(System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000)
                    logDate != null && logDate.after(weekAgo)
                }
                else -> true
            } && (searchQuery.isEmpty() || log.deviceName.contains(searchQuery, true) || log.customerName.contains(searchQuery, true))
        }
    }

    val filteredExpenses = remember(expenses, period, shiftDate) {
        expenses.filter { exp ->
            when (period) {
                "today" -> exp.date == shiftDate
                else -> true
            }
        }
    }

    val totalPlayEarnings = filteredLogs.sumOf { it.playCost }
    val totalProductEarnings = filteredLogs.sumOf { it.productsCost }
    val totalExpensesAmount = filteredExpenses.sumOf { it.amount }
    val netIncome = totalPlayEarnings + totalProductEarnings - totalExpensesAmount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, contentDescription = null, tint = Color(0xFF4F46E5))
                Spacer(modifier = Modifier.width(8.dp))
                Text("سجل العمليات", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Period filters
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("today" to "اليوم", "week" to "الأسبوع", "all" to "الكل").forEach { (id, label) ->
                FilterChip(
                    selected = period == id,
                    onClick = { period = id },
                    label = { Text(label) }
                )
            }
        }

        // KPI Cards
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard("إيراد ألعاب", Calculations.formatCurrency(totalPlayEarnings), Color(0xFF4F46E5), Modifier.weight(1f))
            KpiCard("إيراد منتجات", Calculations.formatCurrency(totalProductEarnings), Color(0xFF059669), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard("المصروفات", Calculations.formatCurrency(totalExpensesAmount), Color(0xFFE11D48), Modifier.weight(1f))
            KpiCard("صافي الدخل", Calculations.formatCurrency(netIncome), Color(0xFFD97706), Modifier.weight(1f))
        }

        // Search
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("بحث...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        // Sessions list
        Text("جلسات اللعب (${filteredLogs.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold)

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = Color(0xFFD1D5DB), modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا توجد جلسات مطابقة", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredLogs) { log ->
                    LogItem(log = log, onClick = { selectedLog = log })
                }
            }
        }
    }

    // Session detail dialog
    if (selectedLog != null) {
        SessionDetailDialog(
            log = selectedLog!!,
            onDismiss = { selectedLog = null }
        )
    }
}

@Composable
fun KpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(color.copy(alpha = 0.1f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.AttachMoney, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(label, fontSize = 9.sp, color = Color(0xFF9CA3AF), fontWeight = FontWeight.Bold)
                Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }
        }
    }
}

@Composable
fun LogItem(log: LoggedSessionEntity, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            if (log.deviceId == "DIRECT_SALE") Color(0xFFD1FAE5) else Color(0xFFE0E7FF),
                            RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (log.deviceId == "DIRECT_SALE") Icons.Filled.ShoppingCart else Icons.Filled.Gamepad,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (log.deviceId == "DIRECT_SALE") Color(0xFF059669) else Color(0xFF4F46E5)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (log.deviceId == "DIRECT_SALE") "بيع مباشر" else log.deviceName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = log.customerName,
                        fontSize = 10.sp,
                        color = Color(0xFF6B7280)
                    )
                }
            }

            Text(
                text = Calculations.formatCurrency(log.grandTotal),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4F46E5)
            )
        }
    }
}

@Composable
fun SessionDetailDialog(
    log: LoggedSessionEntity,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(log.deviceName, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                    }
                }

                // Time info
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoChip("البداية", SimpleDateFormat("HH:mm", Locale.US).format(Date(log.startTime)))
                    InfoChip("النهاية", SimpleDateFormat("HH:mm", Locale.US).format(Date(log.endTime)))
                    InfoChip("المدة", "${log.totalDurationMinutes.toInt()} دقيقة")
                }

                // Financial summary
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("تكلفة اللعب", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                            Text(Calculations.formatCurrency(log.playCost), color = Color.White, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المنتجات", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                            Text(Calculations.formatCurrency(log.productsCost), color = Color.White, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = Color(0xFF374151))
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الإجمالي", color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(Calculations.formatCurrency(log.grandTotal), color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827))
                ) {
                    Text("إغلاق")
                }
            }
        }
    }
}

@Composable
fun InfoChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF3F4F6)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 8.sp, color = Color(0xFF9CA3AF))
            Text(value, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
