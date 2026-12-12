package com.dndapp.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dndapp.core.ArmorCategory
import com.dndapp.core.Attack
import com.dndapp.core.Character
import com.dndapp.core.Coins
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import com.dndapp.core.DiceExpression
import com.dndapp.core.Item
import com.dndapp.core.ItemKind
import com.dndapp.core.MAX_ATTUNED
import com.dndapp.core.WeaponCategory
import com.dndapp.core.addItem
import com.dndapp.core.attacks
import com.dndapp.core.attunedCount
import com.dndapp.core.calculateArmorClass
import com.dndapp.core.changeQuantity
import com.dndapp.core.formatModifier
import com.dndapp.core.isProficientWith
import com.dndapp.core.removeItem
import com.dndapp.core.setAttuned
import com.dndapp.core.setEquipped
import com.dndapp.core.updateItem
import com.dndapp.data.ItemSharing

private const val BUNDLED_PACK_ID = "srd-5.2"

/** Armor Class, attacks, coins and everything the character carries. */
@Composable
fun ItemsTab(
    c: Character,
    compendium: Compendium,
    onUpdate: ((Character) -> Character) -> Unit,
    onImport: (Uri, (String, ContentPack?) -> Unit) -> Unit,
    showMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var browsing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var rolling by remember { mutableStateOf<Attack?>(null) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var imported by remember { mutableStateOf<ContentPack?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri) { msg, pack ->
            if (pack != null && pack.items.isNotEmpty()) imported = pack else showMessage(msg)
        }
    }

    fun add(item: Item) {
        if (item.needsBaseItem) {
            editing = item.newCopy()
            editingIsNew = true
        } else {
            onUpdate { it.addItem(item) }
            showMessage("Added ${item.name}.")
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { ArmorClassCard(c) }

            item { SectionTitle("Attacks") }
            items(c.attacks, key = { "atk" + (it.itemId ?: "unarmed") }) { attack ->
                AttackRow(attack) { rolling = attack }
            }
            if (c.inventory.none { it.kind == ItemKind.WEAPON && it.equipped }) {
                item {
                    Text(
                        "Equip a weapon below to see its attack here.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            item { SectionTitle("Coins") }
            item { CoinsRow(c.coins) { coins -> onUpdate { it.copy(coins = coins) } } }

            item { SectionTitle("Inventory") }
            item {
                Text(
                    "Attuned to ${c.attunedCount} of $MAX_ATTUNED magic items. Tap an item for details.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (c.inventory.isEmpty()) {
                item {
                    Text(
                        "Nothing yet. \"Add item\" has every weapon, armor and SRD magic item, plus anything " +
                            "your DM sent you. \"Import\" opens an item file from your DM.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            val groups = listOf(
                "Weapons" to c.inventory.filter { it.kind == ItemKind.WEAPON },
                "Armor and shields" to c.inventory.filter { it.kind == ItemKind.ARMOR || it.kind == ItemKind.SHIELD },
                "Other items" to c.inventory.filter { it.kind == ItemKind.GEAR },
            ).filter { it.second.isNotEmpty() }
            groups.forEach { (title, list) ->
                item(key = "group$title") {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                }
                items(list.sortedBy { it.name.lowercase() }, key = { it.id }) { item ->
                    ItemRow(
                        c = c,
                        item = item,
                        expanded = expanded == item.id,
                        onToggleExpand = { expanded = if (expanded == item.id) null else item.id },
                        onEquip = { on -> onUpdate { it.setEquipped(item.id, on) } },
                        onAttune = { on ->
                            if (c.setAttuned(item.id, on) == null) {
                                showMessage("You can be attuned to at most $MAX_ATTUNED items. End attunement to another one first.")
                            } else {
                                onUpdate { it.setAttuned(item.id, on) ?: it }
                            }
                        },
                        onQuantity = { delta -> onUpdate { it.changeQuantity(item.id, delta) } },
                        onEdit = { editing = item; editingIsNew = false },
                        onShare = { ItemSharing.share(context, listOf(item), item.name) },
                    )
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                Text("Import")
            }
            ExtendedFloatingActionButton(
                onClick = { browsing = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add item") },
            )
        }
    }

    if (browsing) {
        ItemBrowser(
            compendium = compendium,
            onAdd = { add(it) },
            onCustom = {
                browsing = false
                editing = Item(name = "")
                editingIsNew = true
            },
            onDismiss = { browsing = false },
        )
    }

    imported?.let { pack ->
        PackItemsDialog(
            title = "From ${pack.name}",
            items = pack.items,
            onAdd = { add(it) },
            onDismiss = { imported = null },
        )
    }

    editing?.let { item ->
        ItemEditDialog(
            initial = item,
            isNew = editingIsNew,
            compendium = compendium,
            onSave = { saved ->
                onUpdate { ch -> if (editingIsNew) ch.copy(inventory = ch.inventory + saved) else ch.updateItem(saved) }
                editing = null
            },
            onDelete = if (editingIsNew) null else {
                {
                    onUpdate { it.removeItem(item.id) }
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }

    rolling?.let { AttackRollDialog(c, it, onDismiss = { rolling = null }) }
}

@Composable
private fun ArmorClassCard(c: Character) {
    val ac = c.calculateArmorClass()
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Armor Class", style = MaterialTheme.typography.titleMedium)
                if (c.autoArmorClass) {
                    Text(ac.parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "Typed in on the edit screen. From your gear it would be ${ac.total}; " +
                            "tick \"Work out AC\" there to use that.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                ac.warnings.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Text(
                (if (c.autoArmorClass) ac.total else c.armorClass).toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AttackRow(attack: Attack, onRoll: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onRoll)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(attack.name, style = MaterialTheme.typography.titleMedium)
                val dmg = buildString {
                    append("${attack.damage} ${attack.damageType}".trim())
                    attack.versatileDamage?.let { append(" (two hands $it)") }
                    if (attack.extraDamageText.isNotBlank()) append(" + ${attack.extraDamageText}")
                }
                Text(
                    listOfNotNull(dmg, attack.range.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatModifier(attack.toHit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("to hit", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onRoll) { Text("Roll") }
        }
    }
}

@Composable
private fun CoinsRow(coins: Coins, onChange: (Coins) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CoinField("CP", coins.cp, Modifier.weight(1f)) { onChange(coins.copy(cp = it)) }
        CoinField("SP", coins.sp, Modifier.weight(1f)) { onChange(coins.copy(sp = it)) }
        CoinField("EP", coins.ep, Modifier.weight(1f)) { onChange(coins.copy(ep = it)) }
        CoinField("GP", coins.gp, Modifier.weight(1.3f)) { onChange(coins.copy(gp = it)) }
        CoinField("PP", coins.pp, Modifier.weight(1f)) { onChange(coins.copy(pp = it)) }
    }
}

@Composable
private fun CoinField(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value == 0) "" else value.toString()) }
    NumberField(
        value = text,
        onValueChange = { t ->
            text = t
            onChange(t.toIntOrNull() ?: 0)
        },
        label = label,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemRow(
    c: Character,
    item: Item,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onEquip: (Boolean) -> Unit,
    onAttune: (Boolean) -> Unit,
    onQuantity: (Int) -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggleExpand)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name + if (item.quantity != 1) " ×${item.quantity}" else "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val summary = item.summary()
                    if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall)
                    if (item.kind != ItemKind.GEAR && !c.isProficientWith(item)) {
                        Text("Not trained with this", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Switch(checked = item.equipped, onCheckedChange = onEquip)
                    Text(if (item.equipped) "Equipped" else "Packed", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (item.requiresAttunement) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.attuned, onCheckedChange = onAttune)
                    Text("Attuned", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (expanded) {
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (item.description.isNotBlank()) {
                        Text(item.description.replace("**", ""), style = MaterialTheme.typography.bodyMedium)
                    }
                    val extra = listOfNotNull(
                        item.weight.takeIf { it > 0 }?.let { "Weight: ${formatWeight(it)} lb" },
                        item.cost.takeIf { it.isNotBlank() }?.let { "Cost: $it" },
                    )
                    if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Quantity", modifier = Modifier.weight(1f))
                        Stepper(value = item.quantity, onChange = { onQuantity(it - item.quantity) }, range = 0..9999)
                    }
                    FlowRow {
                        TextButton(onClick = onEdit) { Text("Edit or delete") }
                        TextButton(onClick = onShare) { Text("Send as file") }
                    }
                }
            }
        }
    }
}

private fun formatWeight(w: Double): String = if (w % 1.0 == 0.0) w.toInt().toString() else w.toString()

/** Search the loaded packs for an item. Items from imported packs (the DM's loot) come first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemBrowser(
    compendium: Compendium,
    onAdd: (Item) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<ItemKind?>(null) }
    var magicOnly by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<String?>(null) }
    val results = compendium.searchItems(query, kind, magicOnly)
        .sortedBy { if (compendium.packOf(it)?.id == BUNDLED_PACK_ID) 1 else 0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("Search") }, modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = kind == ItemKind.WEAPON, onClick = { kind = if (kind == ItemKind.WEAPON) null else ItemKind.WEAPON }, label = { Text("Weapons") })
                    FilterChip(selected = kind == ItemKind.ARMOR, onClick = { kind = if (kind == ItemKind.ARMOR) null else ItemKind.ARMOR }, label = { Text("Armor") })
                    FilterChip(selected = kind == ItemKind.SHIELD, onClick = { kind = if (kind == ItemKind.SHIELD) null else ItemKind.SHIELD }, label = { Text("Shields") })
                    FilterChip(selected = magicOnly, onClick = { magicOnly = !magicOnly }, label = { Text("Magic") })
                }
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(results, key = { it.name }) { item ->
                        val pack = compendium.packOf(item)
                        Column(Modifier.fillMaxWidth().clickable { details = if (details == item.name) null else item.name }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyLarge)
                                    val from = pack?.takeIf { it.id != BUNDLED_PACK_ID }?.let { "From ${it.name} · " } ?: ""
                                    Text(from + item.summary(), style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { onAdd(item) }) { Text("Add") }
                            }
                            if (details == item.name && item.description.isNotBlank()) {
                                Text(item.description.replace("**", ""), style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = onCustom) { Text("Make your own") } },
    )
}

/** The items in a file someone sent, each with an Add button. */
@Composable
private fun PackItemsDialog(title: String, items: List<Item>, onAdd: (Item) -> Unit, onDismiss: () -> Unit) {
    var added by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(items) { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            Text(item.summary(), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onAdd(item); added = added + item.name }, enabled = item.name !in added) {
                            Text(if (item.name in added) "Added" else "Add")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/**
 * Shown when a pack file is opened from another app: says what was imported and
 * offers to give its items to one of the characters on this phone.
 */
@Composable
fun ReceivedFileDialog(
    message: String,
    pack: ContentPack?,
    characters: List<Character>,
    onGive: (Character, List<Item>) -> Unit,
    onDismiss: () -> Unit,
) {
    val items = pack?.items.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pack == null) "Couldn't import that file" else "Imported ${pack.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message)
                if (items.isNotEmpty()) {
                    Text(items.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall)
                    if (characters.isEmpty()) {
                        Text("Make a character first, then add the items from its Items tab.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            "Give ${if (items.size == 1) "it" else "all ${items.size}"} to:",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        characters.forEach { ch ->
                            OutlinedButton(onClick = { onGive(ch, items) }, modifier = Modifier.fillMaxWidth()) { Text(ch.name) }
                        }
                        Text(
                            "Or close this and pick items one at a time from a character's Items tab > Add item.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private val WEAPON_PROPERTIES = listOf("Finesse", "Light", "Heavy", "Thrown", "Two-Handed", "Versatile", "Reach", "Ammunition", "Loading")

/** Add or edit an item: any weapon, armor, shield or magic item. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemEditDialog(
    initial: Item,
    isNew: Boolean,
    compendium: Compendium,
    onSave: (Item) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var item by remember { mutableStateOf(initial) }
    var baseAcText by remember { mutableStateOf(initial.baseAc.takeIf { it > 0 }?.toString() ?: "") }
    var strText by remember { mutableStateOf(initial.strengthRequirement.takeIf { it > 0 }?.toString() ?: "") }
    val damageOk = item.kind != ItemKind.WEAPON || item.damage.isBlank() || DiceExpression.parse(item.damage) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New item" else "Edit item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = item.name, onValueChange = { item = item.copy(name = it) },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ItemKind.entries.forEach { k ->
                        FilterChip(selected = item.kind == k, onClick = { item = item.copy(kind = k) }, label = { Text(k.displayName) })
                    }
                }
                if (item.kind == ItemKind.WEAPON || item.kind == ItemKind.ARMOR) {
                    BasePicker(
                        options = compendium.baseItemsFor(item.kind),
                        needed = item.needsBaseItem,
                        onPick = { base ->
                            item = item.withBase(base)
                            baseAcText = item.baseAc.takeIf { it > 0 }?.toString() ?: ""
                            strText = item.strengthRequirement.takeIf { it > 0 }?.toString() ?: ""
                        },
                    )
                }

                when (item.kind) {
                    ItemKind.WEAPON -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WeaponCategory.entries.forEach { w ->
                                FilterChip(selected = item.weaponCategory == w, onClick = { item = item.copy(weaponCategory = w) }, label = { Text(w.displayName) })
                            }
                            FilterChip(selected = item.ranged, onClick = { item = item.copy(ranged = !item.ranged) }, label = { Text("Ranged") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = item.damage, onValueChange = { item = item.copy(damage = it) },
                                label = { Text("Damage") }, singleLine = true, isError = !damageOk, modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = item.damageType, onValueChange = { item = item.copy(damageType = it) },
                                label = { Text("Type") }, singleLine = true, modifier = Modifier.weight(1f),
                            )
                        }
                        Text("Properties", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WEAPON_PROPERTIES.forEach { p ->
                                val on = item.has(p)
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        item = item.copy(
                                            properties = if (on) item.properties.filterNot { it.equals(p, true) } else item.properties + p,
                                        )
                                    },
                                    label = { Text(p) },
                                )
                            }
                        }
                        if (item.has("Versatile")) {
                            OutlinedTextField(
                                value = item.versatileDamage, onValueChange = { item = item.copy(versatileDamage = it) },
                                label = { Text("Two-handed damage") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (item.ranged || item.isThrown) {
                            OutlinedTextField(
                                value = item.range, onValueChange = { item = item.copy(range = it) },
                                label = { Text("Range, e.g. 80/320 ft") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        OutlinedTextField(
                            value = item.extraDamage, onValueChange = { item = item.copy(extraDamage = it) },
                            label = { Text("Extra damage on a hit, e.g. 1d6 Fire") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = item.mastery, onValueChange = { item = item.copy(mastery = it) },
                            label = { Text("Mastery") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    ItemKind.ARMOR -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ArmorCategory.entries.forEach { a ->
                                FilterChip(selected = item.armorCategory == a, onClick = { item = item.copy(armorCategory = a) }, label = { Text(a.displayName) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(baseAcText, { baseAcText = it; item = item.copy(baseAc = it.toIntOrNull() ?: 0) }, "Base AC", Modifier.weight(1f))
                            NumberField(strText, { strText = it; item = item.copy(strengthRequirement = it.toIntOrNull() ?: 0) }, "Str needed", Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = item.stealthDisadvantage, onCheckedChange = { item = item.copy(stealthDisadvantage = it) })
                            Text("Disadvantage on Stealth")
                        }
                    }
                    ItemKind.SHIELD -> {
                        NumberField(baseAcText, { baseAcText = it; item = item.copy(baseAc = it.toIntOrNull() ?: 0) }, "AC bonus (normally 2)", Modifier.fillMaxWidth())
                    }
                    ItemKind.GEAR -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Bonus to AC", modifier = Modifier.weight(1f))
                            Stepper(value = item.acBonus, onChange = { item = item.copy(acBonus = it) }, range = -5..5, display = { formatModifier(it) })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Bonus to saves", modifier = Modifier.weight(1f))
                            Stepper(value = item.saveBonus, onChange = { item = item.copy(saveBonus = it) }, range = -5..5, display = { formatModifier(it) })
                        }
                    }
                }

                if (item.kind != ItemKind.GEAR) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (item.kind == ItemKind.WEAPON) "Magic bonus (attack and damage)" else "Magic bonus (AC)",
                            modifier = Modifier.weight(1f),
                        )
                        Stepper(
                            value = item.magicBonus,
                            onChange = { item = item.copy(magicBonus = it) },
                            range = 0..3,
                            display = { formatModifier(it) },
                        )
                    }
                    Text("Proficiency", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = item.proficient == null, onClick = { item = item.copy(proficient = null) }, label = { Text("From my training") })
                        FilterChip(selected = item.proficient == true, onClick = { item = item.copy(proficient = true) }, label = { Text("Always") })
                        FilterChip(selected = item.proficient == false, onClick = { item = item.copy(proficient = false) }, label = { Text("Never") })
                    }
                }

                OutlinedTextField(
                    value = item.rarity, onValueChange = { item = item.copy(rarity = it) },
                    label = { Text("Rarity (blank for mundane)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.requiresAttunement, onCheckedChange = { item = item.copy(requiresAttunement = it, attuned = it && item.attuned) })
                    Text("Requires attunement")
                }
                OutlinedTextField(
                    value = item.description, onValueChange = { item = item.copy(description = it) },
                    label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete item", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = item.name.isNotBlank() && damageOk,
                onClick = { onSave(item.copy(name = item.name.trim())) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Based on: Longsword" dropdown that copies a mundane weapon's or armor's stats. */
@Composable
private fun BasePicker(options: List<Item>, needed: Boolean, onPick: (Item) -> Unit) {
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Column {
        if (needed) {
            Text(
                "Pick which weapon or armor this is, to fill in its stats.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Copy stats from…", modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { base ->
                    DropdownMenuItem(text = { Text(base.name) }, onClick = { onPick(base); open = false })
                }
            }
        }
    }
}
