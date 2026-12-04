package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.InventoryEntry
import com.example.data.model.WhatsAppMessageType
import com.example.services.WhatsAppEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KpiStatCard
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryAndExpensesScreen(
    business: Business,
    customers: List<Customer>,
    expenses: List<Expense>,
    selectedBranchId: String,
    inventoryEntries: List<InventoryEntry> = emptyList(),
    onAdjustInventory: (Long, Long, Long, Long, Long) -> Unit,
    onRemindEmptyJars: (Customer) -> Unit,
    onAddExpense: (String, ExpenseCategory, String, Double, String, String) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAdjustDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var expenseRange by remember { mutableStateOf("MONTHLY") }

    val jarsWithCustomers = customers.sumOf { it.pendingEmptyJars }
    val customersWithPending = customers.filter { it.pendingEmptyJars > 0L }.sortedByDescending { it.pendingEmptyJars }

    val todayKey = MahiRepository.todayDateKey()
    val monthKey = MahiRepository.currentMonthKey()
    val yearKey = todayKey.take(4)

    val filteredExpenses = remember(expenses, expenseRange, selectedBranchId) {
        expenses.filter { e ->
            val branchOk = selectedBranchId == "ALL" || e.branchId == selectedBranchId
            val rangeOk = when (expenseRange) {
                "DAILY" -> e.dateKey == todayKey
                "MONTHLY" -> e.dateKey.startsWith(monthKey)
                else -> e.dateKey.startsWith(yearKey)
            }
            branchOk && rangeOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Empty Jar Stock") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Expenses") })
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiStatCard("Total Jars Owned", business.totalJarsOwned.toString(), Icons.Default.Inventory2, WaterBlue, modifier = Modifier.weight(1f))
                        KpiStatCard("With Customers", jarsWithCustomers.toString(), Icons.Default.People, PendingAmber, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiStatCard("Full Available", business.fullJarsAvailable.toString(), Icons.Default.WaterDrop, PaidEmerald, modifier = Modifier.weight(1f))
                        KpiStatCard("Empty at Plant", business.emptyJarsAvailable.toString(), Icons.Default.Inventory2, AquaCyan, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiStatCard("Damaged Jars", business.damagedJars.toString(), Icons.Default.BrokenImage, DueCoral, modifier = Modifier.weight(1f))
                        KpiStatCard("Lost Jars", business.lostJars.toString(), Icons.Default.BrokenImage, DueCoral, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Button(onClick = { showAdjustDialog = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Adjust Plant Jar Stock / Refill / Damage")
                    }
                }
                item {
                    Text("Customer-Wise Pending Empty Jars (${customersWithPending.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (customersWithPending.isEmpty()) {
                    item { EmptyStateView(Icons.Default.Inventory2, "All jars returned", "No customer currently owes empty jars.") }
                } else {
                    items(customersWithPending, key = { it.id }) { cust ->
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cust.name, fontWeight = FontWeight.Bold)
                                    Text("${cust.area} • ${cust.mobile}", style = MaterialTheme.typography.bodySmall)
                                    Text("${cust.pendingEmptyJars} pending empty jar(s)", color = PendingAmber, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(onClick = { onRemindEmptyJars(cust) }) {
                                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp), tint = PaidEmerald)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Remind")
                                }
                            }
                        }
                    }
                }
                if (inventoryEntries.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Recent Stock & Delivery Ledger (${inventoryEntries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(inventoryEntries.take(20), key = { "inv_${it.id}" }) { entry ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${entry.eventType} • ${entry.dateKey}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Full: ${entry.fullJarsAfter} | Empty: ${entry.emptyJarsAfter}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WaterBlue
                                    )
                                }
                                Text(
                                    "ΔFull: ${entry.deltaFull} | ΔEmpty: ${entry.deltaEmpty} • By ${entry.recordedByName.ifBlank { "System" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (entry.notes.isNotBlank()) {
                                    Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    val totalExp = filteredExpenses.sumOf { it.amount }
                    KpiStatCard(
                        title = "$expenseRange Expenses Total",
                        value = "₹${WhatsAppEngine.formatCurrency(totalExp)}",
                        icon = Icons.Default.TrendingDown,
                        accentColor = DueCoral,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("DAILY" to "Today", "MONTHLY" to "This Month", "YEARLY" to "This Year").forEach { (k, label) ->
                            FilterChip(selected = expenseRange == k, onClick = { expenseRange = k }, label = { Text(label) })
                        }
                    }
                }
                item {
                    Button(onClick = { showAddExpenseDialog = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Record Business Expense")
                    }
                }
                if (filteredExpenses.isEmpty()) {
                    item { EmptyStateView(Icons.Default.TrendingDown, "No expenses in this period", "Tap above to add electricity, salary, fuel, or plant expenses.") }
                } else {
                    items(filteredExpenses, key = { it.id }) { exp ->
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${exp.title} • ₹${WhatsAppEngine.formatCurrency(exp.amount)}", fontWeight = FontWeight.Bold)
                                    Text("${exp.dateKey} • ${exp.categoryEnum().label} • ${exp.paymentMethod}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteExpense(exp.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = DueCoral)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdjustDialog) {
        var total by remember { mutableStateOf(business.totalJarsOwned.toString()) }
        var full by remember { mutableStateOf(business.fullJarsAvailable.toString()) }
        var empty by remember { mutableStateOf(business.emptyJarsAvailable.toString()) }
        var damaged by remember { mutableStateOf(business.damagedJars.toString()) }
        var lost by remember { mutableStateOf(business.lostJars.toString()) }
        AlertDialog(
            onDismissRequest = { showAdjustDialog = false },
            title = { Text("Update Jar Inventory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = total, onValueChange = { total = it }, label = { Text("Total Jars Owned") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = full, onValueChange = { full = it }, label = { Text("Full Jars Available") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = empty, onValueChange = { empty = it }, label = { Text("Empty Jars Available") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = damaged, onValueChange = { damaged = it }, label = { Text("Damaged Jars") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = lost, onValueChange = { lost = it }, label = { Text("Lost Jars") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAdjustInventory(
                        total.toLongOrNull() ?: business.totalJarsOwned,
                        full.toLongOrNull() ?: business.fullJarsAvailable,
                        empty.toLongOrNull() ?: business.emptyJarsAvailable,
                        damaged.toLongOrNull() ?: business.damagedJars,
                        lost.toLongOrNull() ?: business.lostJars
                    )
                    showAdjustDialog = false
                }) { Text("Save Stock") }
            },
            dismissButton = { TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddExpenseDialog) {
        var cat by remember { mutableStateOf(ExpenseCategory.ELECTRICITY) }
        var title by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var dateKey by remember { mutableStateOf(todayKey) }
        var method by remember { mutableStateOf("CASH") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddExpenseDialog = false },
            title = { Text("Add Expense") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpenseCategory.entries.forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dateKey, onValueChange = { dateKey = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Payment Mode") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        onAddExpense(dateKey, cat, title, amt, method, notes)
                        showAddExpenseDialog = false
                    },
                    enabled = title.isNotBlank() && amt > 0.0
                ) { Text("Save Expense") }
            },
            dismissButton = { TextButton(onClick = { showAddExpenseDialog = false }) { Text("Cancel") } }
        )
    }
}
