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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    logs: List<LoggedSessionEntity>,
    expenses: List<ExpenseEntity>,
    shiftDate: String
) {
    var period by remember { mutableStateOf("today") }

    val filteredLogs = remember(logs, period, shiftDate) {
        logs.filter { log ->
            when (period) {
                "today" -> log.shiftDate == shiftDate
                "month" -> log.shiftDate.startsWith(shiftDate.substring(0, 7))
                "year" -> log.shiftDate.startsWith(shiftDate.substring(0, 4))
                else -> true
            }
        }
    }

    val filteredExpenses = remember(expenses, period, shiftDate) {
        expenses.filter { exp ->
            when (period) {
                "today" -> exp.date == shiftDate
                "month" -> exp.date.startsWith(shiftDate.substring(0, 7))
                "year" -> exp.date.startsWith(shiftDate.substring(0, 4))
                else -> true
            }
        }
    }

    val totalPlayRevenue = filteredLogs.sumOf { it.playCost }
    val totalProductRevenue = filteredLogs.sumOf { it.productsCost }
    val grossRevenue = totalPlayRevenue + totalProductRevenue
    val totalExpensesAmount = filteredExpenses.sumOf { it.amount }
    val netProfit = grossRevenue - totalExpensesAmount
    val totalSessions = filteredLogs.size
    val profitMargin = if (grossRevenue > 0) (netProfit / grossRevenue * 100).toInt() else 0

    // Device stats
    val deviceStats = remember(filteredLogs) {
        filteredLogs.groupBy { it.deviceName }
            .map { (name, sessions) ->
                DeviceStat(
                    name = name,
                    sessions = sessions.size,
                    duration = sessions.sumOf { it.totalDurationMinutes },
                    revenue = sessions.sumOf { it.playCost }
                )
            }
            .sortedByDescending { it.revenue }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.BarChart, contentDescription = null, tint = Color(0xFF4F46E5))
            Spacer(modifier = Modifier.width(8.dp))
            Text("التقارير المالية", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }

        // Period filters
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("today" to "اليوم", "month" to "الشهر", "year" to "السنة", "all" to "الكل").forEach { (id, label) ->
                FilterChip(
                    selected = period == id,
                    onClick = { period = id },
                    label = { Text(label) }
                )
            }
        }

        // KPI Cards
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKpiCard("إجمالي الدخل", Calculations.formatCurrency(grossRevenue), Color(0xFF10B981), Modifier.weight(1f))
            ReportKpiCard("المصروفات", Calculations.formatCurrency(totalExpensesAmount), Color(0xFFE11D48), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKpiCard("صافي الأرباح", Calculations.formatCurrency(netProfit), Color(0xFFD97706), Modifier.weight(1f))
            ReportKpiCard("نسبة الربح", "$profitMargin%", Color(0xFF4F46E5), Modifier.weight(1f))
        }

        // Summary card
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("ملخص الفترة", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("الجلسات", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    Text("$totalSessions جلسة", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("إيراد الألعاب", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    Text(Calculations.formatCurrency(totalPlayRevenue), color = Color.White, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("إيراد المنتجات", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    Text(Calculations.formatCurrency(totalProductRevenue), color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // Device performance
        if (deviceStats.isNotEmpty()) {
            Text("أداء الأجهزة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val maxRevenue = deviceStats.maxOfOrNull { it.revenue } ?: 1.0

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(deviceStats) { stat ->
                    DevicePerformanceItem(stat = stat, maxRevenue = maxRevenue)
                }
            }
        }
    }
}

@Composable
fun ReportKpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(color.copy(alpha = 0.1f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(label, fontSize = 9.sp, color = Color(0xFF9CA3AF))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
}

data class DeviceStat(
    val name: String,
    val sessions: Int,
    val duration: Double,
    val revenue: Double
)

@Composable
fun DevicePerformanceItem(stat: DeviceStat, maxRevenue: Double) {
    val progress = (stat.revenue / maxRevenue).toFloat()

    Card(shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Gamepad,
                contentDescription = null,
                tint = Color(0xFF4F46E5),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(stat.name, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${stat.sessions} جلسة", fontSize = 9.sp, color = Color(0xFF6B7280))
                    Text("${stat.duration.toInt()} دقيقة", fontSize = 9.sp, color = Color(0xFF6B7280))
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color(0xFF4F46E5)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            Text(
                Calculations.formatCurrency(stat.revenue),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF4F46E5)
            )
        }
    }
}
