package com.mrgamer.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    products: List<ProductEntity>,
    expenses: List<ExpenseEntity>,
    shiftDate: String,
    repository: AppRepository
) {
    var activeTab by remember { mutableStateOf("inventory") }
    var showAddProductDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }

    val filteredExpenses = remember(expenses, shiftDate) {
        expenses.filter { it.date == shiftDate }
    }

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
                Icon(Icons.Filled.Inventory, contentDescription = null, tint = Color(0xFF4F46E5))
                Spacer(modifier = Modifier.width(8.dp))
                Text("المخزن والمصروفات", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = activeTab == "inventory",
                onClick = { activeTab = "inventory" },
                label = { Text("المخزن والمبيعات") }
            )
            FilterChip(
                selected = activeTab == "expenses",
                onClick = { activeTab = "expenses" },
                label = { Text("المصروفات") }
            )
        }

        when (activeTab) {
            "inventory" -> InventoryTab(
                products = products,
                onAddProduct = { showAddProductDialog = true },
                onEditProduct = { /* TODO */ },
                onDeleteProduct = { id ->
                    // TODO: Delete product
                },
                onRestock = { /* TODO */ },
                onDirectSale = { /* TODO */ }
            )
            "expenses" -> ExpensesTab(
                expenses = filteredExpenses,
                onAddExpense = { showAddExpenseDialog = true }
            )
        }
    }

    // Add Product Dialog
    if (showAddProductDialog) {
        AddProductDialog(
            onDismiss = { showAddProductDialog = false },
            onAdd = { name, buyPrice, sellPrice, stock, minStock ->
                // TODO: Add product to database
                showAddProductDialog = false
            }
        )
    }

    // Add Expense Dialog
    if (showAddExpenseDialog) {
        AddExpenseDialog(
            shiftDate = shiftDate,
            onDismiss = { showAddExpenseDialog = false },
            onAdd = { desc, amount, category ->
                // TODO: Add expense to database
                showAddExpenseDialog = false
            }
        )
    }
}

@Composable
fun InventoryTab(
    products: List<ProductEntity>,
    onAddProduct: () -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onRestock: (ProductEntity) -> Unit,
    onDirectSale: (ProductEntity) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Add product button
        Button(
            onClick = onAddProduct,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827))
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("إضافة منتج جديد للمستودع")
        }

        if (products.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Inventory, contentDescription = null, tint = Color(0xFFD1D5DB), modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا توجد منتجات بعد", color = Color(0xFF9CA3AF))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(products) { product ->
                    ProductCard(
                        product = product,
                        onEdit = { onEditProduct(product) },
                        onDelete = { onDeleteProduct(product.id) },
                        onRestock = { onRestock(product) },
                        onDirectSale = { onDirectSale(product) }
                    )
                }
            }
        }
    }
}

@Composable
fun ProductCard(
    product: ProductEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRestock: () -> Unit,
    onDirectSale: () -> Unit
) {
    val isLowStock = product.currentStock <= product.minStockThreshold
    val isOutOfStock = product.currentStock == 0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isOutOfStock -> Color(0xFFFFF1F2)
                isLowStock -> Color(0xFFFEF3C7)
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(product.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when {
                            isOutOfStock -> Color(0xFFFEE2E2)
                            isLowStock -> Color(0xFFFEF3C7)
                            else -> Color(0xFFD1FAE5)
                        }
                    ) {
                        Text(
                            text = when {
                                isOutOfStock -> "نفذ بالكامل"
                                isLowStock -> "مخزون منخفض"
                                else -> "متوفر"
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isOutOfStock -> Color(0xFF881337)
                                isLowStock -> Color(0xFF92400E)
                                else -> Color(0xFF065F46)
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل", modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp), tint = Color(0xFFE11D48))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Stock indicator
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("المخزون:", fontSize = 11.sp, color = Color(0xFF6B7280))
                    Text("${product.currentStock} حبة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { (product.currentStock / 50f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = when {
                        isOutOfStock -> Color(0xFFE11D48)
                        isLowStock -> Color(0xFFF59E0B)
                        else -> Color(0xFF10B981)
                    }
                )
                Text("حد التنبيه: ${product.minStockThreshold}", fontSize = 9.sp, color = Color(0xFF9CA3AF))
            }

            // Price info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF9FAFB)
                ) {
                    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("سعر الشراء", fontSize = 9.sp, color = Color(0xFF9CA3AF))
                        Text(Calculations.formatCurrency(product.buyPrice), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFEEF2FF)
                ) {
                    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("سعر المبيع", fontSize = 9.sp, color = Color(0xFF6366F1))
                        Text(Calculations.formatCurrency(product.sellPrice), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                    }
                }
            }

            // Action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDirectSale,
                    modifier = Modifier.weight(1f),
                    enabled = !isOutOfStock
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("بيع مباشر", fontSize = 10.sp)
                }
                OutlinedButton(
                    onClick = onRestock,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("توريد", fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun ExpensesTab(
    expenses: List<ExpenseEntity>,
    onAddExpense: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onAddExpense,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827))
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("إضافة مصروف")
        }

        if (expenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Receipt, contentDescription = null, tint = Color(0xFFD1D5DB), modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("لا توجد مصروفات", color = Color(0xFF9CA3AF))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expenses) { expense ->
                    ExpenseItem(expense = expense)
                }
            }
        }
    }
}

@Composable
fun ExpenseItem(expense: ExpenseEntity) {
    val categoryLabel = when (expense.category) {
        ExpenseCategory.FAWATEER -> "فواتير"
        ExpenseCategory.PURCHASES -> "مشتريات"
        ExpenseCategory.RENT -> "إيجار"
        ExpenseCategory.MAINTENANCE -> "صيانة"
        ExpenseCategory.OTHER -> "أخرى"
    }

    Card(shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFFFEE2E2)
                    ) {
                        Text(
                            categoryLabel,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF881337),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(expense.description, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Text(expense.date, fontSize = 9.sp, color = Color(0xFF9CA3AF))
            }

            Text(
                Calculations.formatCurrency(expense.amount),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFE11D48)
            )
        }
    }
}

@Composable
fun AddProductDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Double, Double, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var buyPrice by remember { mutableStateOf("") }
    var sellPrice by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    var minStock by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("إضافة منتج جديد", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المنتج") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice,
                        onValueChange = { buyPrice = it },
                        label = { Text("سعر الشراء") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it },
                        label = { Text("سعر المبيع") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stock,
                        onValueChange = { stock = it },
                        label = { Text("الكمية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minStock,
                        onValueChange = { minStock = it },
                        label = { Text("حد التنبيه") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onAdd(
                                    name.trim(),
                                    buyPrice.toDoubleOrNull() ?: 0.0,
                                    sellPrice.toDoubleOrNull() ?: 0.0,
                                    stock.toIntOrNull() ?: 0,
                                    minStock.toIntOrNull() ?: 0
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = name.isNotBlank()
                    ) {
                        Text("إضافة")
                    }
                }
            }
        }
    }
}

@Composable
fun AddExpenseDialog(
    shiftDate: String,
    onDismiss: () -> Unit,
    onAdd: (String, Double, ExpenseCategory) -> Unit
) {
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.FAWATEER) }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("إضافة مصروف", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("الوصف") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("المبلغ (ل.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("التصنيف", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ExpenseCategory.FAWATEER to "فواتير",
                        ExpenseCategory.PURCHASES to "مشتريات",
                        ExpenseCategory.RENT to "إيجار"
                    ).forEach { (cat, label) ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = {
                            if (description.isNotBlank() && amount.isNotBlank()) {
                                onAdd(description.trim(), amount.toDoubleOrNull() ?: 0.0, category)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = description.isNotBlank() && amount.isNotBlank()
                    ) {
                        Text("إضافة")
                    }
                }
            }
        }
    }
}
