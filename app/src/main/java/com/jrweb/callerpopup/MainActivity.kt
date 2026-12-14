package com.jrweb.callerpopup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jrweb.callerpopup.data.*
import com.jrweb.callerpopup.service.FloatingPopupService
import kotlinx.coroutines.launch

val NavyPurple = Color(0xFF2A1454)
val PrimaryPurple = Color(0xFF5E2B97)
val AccentOrange = Color(0xFFFF6F00)
val LightBg = Color(0xFFF7F5FA)

data class PastelPaletteOption(val name: String, val bgHex: String, val borderHex: String)

val PastelOptions = listOf(
    PastelPaletteOption("نارنجی پاستیلی", "#FFF3E0", "#FFB74D"),
    PastelPaletteOption("بنفش پاستیلی", "#F3E5F5", "#BA68C8"),
    PastelPaletteOption("قرمز پاستیلی", "#FFEBEE", "#E57373"),
    PastelPaletteOption("آبی پاستیلی", "#E3F2FD", "#64B5F6"),
    PastelPaletteOption("سبز پاستیلی", "#E8F5E9", "#81C784"),
    PastelPaletteOption("فیروزه‌ای پاستیلی", "#E0F2F1", "#4DB6AC"),
    PastelPaletteOption("صورتی پاستیلی", "#FCE4EC", "#F06292")
)

class MainActivity : ComponentActivity() {
    private val quickAddPhoneState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(this)
        handleIncomingQuickAdd(intent)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = lightColorScheme(
                        primary = PrimaryPurple,
                        secondary = AccentOrange,
                        background = LightBg
                    )
                ) {
                    MainScreen(
                        db = db,
                        quickAddPhone = quickAddPhoneState.value,
                        onClearQuickAdd = { quickAddPhoneState.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingQuickAdd(intent)
    }

    private fun handleIncomingQuickAdd(intent: Intent?) {
        val phone = intent?.getStringExtra("QUICK_ADD_PHONE")
        if (!phone.isNullOrBlank()) {
            quickAddPhoneState.value = phone
            intent.removeExtra("QUICK_ADD_PHONE")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    db: AppDatabase,
    quickAddPhone: String?,
    onClearQuickAdd: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customers by db.dao().getAllCustomersWithDetails().collectAsState(initial = emptyList())
    val tags by db.dao().getAllTags().collectAsState(initial = emptyList())

    val prefs = remember { context.getSharedPreferences("jrweb_call_prefs", Context.MODE_PRIVATE) }
    var lastUnknownNumber by remember { mutableStateOf(prefs.getString("last_unknown_number", null)) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<CustomerFullDetails?>(null) }
    var prefillPhone by remember { mutableStateOf("") }
    var showCustomerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(quickAddPhone) {
        if (!quickAddPhone.isNullOrBlank()) {
            editingCustomer = null
            prefillPhone = quickAddPhone
            selectedTab = 0
            showCustomerDialog = true
            onClearQuickAdd()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    LaunchedEffect(Unit) {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("یادداشت هوشمند تماس", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("طراحی و توسعه: JRweb.ir", fontSize = 11.sp, color = Color(0xFFFFCC80))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyPurple,
                    titleContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingCustomer = null
                        prefillPhone = ""
                        showCustomerDialog = true
                    },
                    containerColor = AccentOrange,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "افزودن شماره")
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.People, null) },
                    label = { Text("شماره‌ها") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Label, null) },
                    label = { Text("برچسب‌های رنگی") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("مجوزها و راهنما") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize().background(LightBg)) {
            when (selectedTab) {
                0 -> CustomersTab(
                    customers = customers.filter {
                        it.customer.name.contains(searchQuery, true) ||
                                it.customer.rawPhone.contains(searchQuery) ||
                                it.fields.any { f -> f.fieldValue.contains(searchQuery, true) || f.fieldKey.contains(searchQuery, true) }
                    },
                    lastUnknownNumber = lastUnknownNumber?.takeIf { unk ->
                        val norm = AppDatabase.normalizePhone(unk)
                        customers.none { it.customer.phoneNormalized == norm }
                    },
                    onQuickAddUnknown = { unk ->
                        editingCustomer = null
                        prefillPhone = unk
                        showCustomerDialog = true
                    },
                    onDismissUnknown = {
                        prefs.edit().remove("last_unknown_number").apply()
                        lastUnknownNumber = null
                    },
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onEdit = {
                        editingCustomer = it
                        prefillPhone = ""
                        showCustomerDialog = true
                    },
                    onDelete = { scope.launch { db.dao().deleteCustomer(it.customer) } },
                    onTestPopup = { details ->
                        if (!Settings.canDrawOverlays(context)) {
                            Toast.makeText(context, "ابتدا مجوز نمایش روی صفحه را فعال کنید", Toast.LENGTH_LONG).show()
                            selectedTab = 2
                            return@CustomersTab
                        }
                        val keys = ArrayList(details.fields.map { it.fieldKey })
                        val values = ArrayList(details.fields.map { it.fieldValue })
                        val intent = Intent(context, FloatingPopupService::class.java).apply {
                            putExtra("CUSTOMER_NAME", details.customer.name)
                            putExtra("CUSTOMER_PHONE", details.customer.rawPhone)
                            putExtra("TAG_NAME", details.tag?.name ?: "مشتری")
                            putExtra("BG_HEX", details.tag?.bgHex ?: "#F3E5F5")
                            putExtra("BORDER_HEX", details.tag?.borderHex ?: "#BA68C8")
                            putStringArrayListExtra("FIELD_KEYS", keys)
                            putStringArrayListExtra("FIELD_VALUES", values)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(intent)
                        } else {
                            context.startService(intent)
                        }
                    }
                )
                1 -> TagsTab(tags = tags, db = db)
                2 -> PermissionsTab()
            }
        }

        if (showCustomerDialog) {
            CustomerEditorDialog(
                existing = editingCustomer,
                initialPhone = prefillPhone,
                tags = tags,
                onDismiss = {
                    showCustomerDialog = false
                    prefillPhone = ""
                },
                onSave = { rawPhone, name, tagId, fields ->
                    val normalized = AppDatabase.normalizePhone(rawPhone)
                    if (normalized.length < 7) {
                        Toast.makeText(context, "شماره تماس معتبر وارد کنید", Toast.LENGTH_SHORT).show()
                        return@CustomerEditorDialog
                    }
                    scope.launch {
                        val cleanName = name.trim().ifBlank { "مشتری" }
                        val customer = CustomerEntity(normalized, rawPhone.trim(), cleanName, tagId)
                        val fieldEntities = fields.filter { it.first.isNotBlank() || it.second.isNotBlank() }
                            .map {
                                CustomerFieldEntity(
                                    customerPhone = normalized,
                                    fieldKey = it.first.trim().ifBlank { "توضیحات" },
                                    fieldValue = it.second.trim()
                                )
                            }
                        db.dao().saveCustomerComplete(customer, fieldEntities)
                        if (lastUnknownNumber != null && AppDatabase.normalizePhone(lastUnknownNumber!!) == normalized) {
                            prefs.edit().remove("last_unknown_number").apply()
                            lastUnknownNumber = null
                        }
                        showCustomerDialog = false
                        prefillPhone = ""
                    }
                }
            )
        }
    }
}

@Composable
fun CustomersTab(
    customers: List<CustomerFullDetails>,
    lastUnknownNumber: String?,
    onQuickAddUnknown: (String) -> Unit,
    onDismissUnknown: () -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onEdit: (CustomerFullDetails) -> Unit,
    onDelete: (CustomerFullDetails) -> Unit,
    onTestPopup: (CustomerFullDetails) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        if (!lastUnknownNumber.isNullOrBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).border(2.dp, AccentOrange, RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PhoneCallback, contentDescription = null, tint = AccentOrange)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("آخرین تماس ناشناس:", fontSize = 12.sp, color = NavyPurple, fontWeight = FontWeight.Bold)
                        Text(lastUnknownNumber, fontSize = 15.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onQuickAddUnknown(lastUnknownNumber) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("ثبت سریع", fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismissUnknown) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.Gray)
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("جستجوی نام، شماره، شناسه VPN...") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(customers) { item ->
                val bgColor = try {
                    Color(android.graphics.Color.parseColor(item.tag?.bgHex ?: "#F3E5F5"))
                } catch (_: Exception) { Color(0xFFF3E5F5) }
                val borderColor = try {
                    Color(android.graphics.Color.parseColor(item.tag?.borderHex ?: "#BA68C8"))
                } catch (_: Exception) { Color(0xFFBA68C8) }

                Card(
                    modifier = Modifier.fillMaxWidth().border(2.dp, borderColor, RoundedCornerShape(14.dp)),
                    colors = CardDefaults.cardColors(containerColor = bgColor)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .background(Color.White, RoundedCornerShape(8.dp))
                                    .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(item.tag?.name ?: "عمومی", color = NavyPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(item.customer.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = NavyPurple, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onTestPopup(item) }) {
                                Icon(Icons.Default.Visibility, "پیش‌نمایش پاپ‌آپ", tint = AccentOrange)
                            }
                            IconButton(onClick = { onEdit(item) }) {
                                Icon(Icons.Default.Edit, "ویرایش", tint = PrimaryPurple)
                            }
                            IconButton(onClick = { onDelete(item) }) {
                                Icon(Icons.Default.Delete, "حذف", tint = Color(0xFFD32F2F))
                            }
                        }
                        Text("شماره: " + item.customer.rawPhone, color = Color(0xFF212121), fontSize = 14.sp)
                        if (item.fields.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            item.fields.forEach { field ->
                                Surface(
                                    color = Color.White.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                ) {
                                    Text(
                                        text = field.fieldKey + ": " + field.fieldValue,
                                        fontSize = 13.sp,
                                        color = NavyPurple,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerEditorDialog(
    existing: CustomerFullDetails?,
    initialPhone: String = "",
    tags: List<TagEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, Int?, List<Pair<String, String>>) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var phone by remember { mutableStateOf(existing?.customer?.rawPhone ?: initialPhone) }
    var name by remember { mutableStateOf(existing?.customer?.name ?: "") }
    var selectedTagId by remember { mutableStateOf(existing?.customer?.tagId ?: tags.firstOrNull()?.id) }
    val dynamicFields = remember {
        mutableStateListOf<Pair<String, String>>().apply {
            if (existing != null && existing.fields.isNotEmpty()) {
                addAll(existing.fields.map { it.fieldKey to it.fieldValue })
            } else {
                add("توضیحات" to "")
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "ثبت شماره جدید" else "ویرایش اطلاعات", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("شماره تماس") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { phone = it }
                        }) {
                            Icon(Icons.Default.ContentPaste, "چسباندن شماره", tint = AccentOrange)
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("نام یا عنوان مشتری") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                item {
                    Text("انتخاب برچسب رنگی پاستیلی:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(tags) { tag ->
                            val bg = try { Color(android.graphics.Color.parseColor(tag.bgHex)) } catch (_: Exception) { Color(0xFFF3E5F5) }
                            val br = try { Color(android.graphics.Color.parseColor(tag.borderHex)) } catch (_: Exception) { PrimaryPurple }
                            FilterChip(
                                selected = selectedTagId == tag.id,
                                onClick = { selectedTagId = tag.id },
                                label = { Text(tag.name) },
                                leadingIcon = {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(bg).border(2.dp, br, CircleShape))
                                }
                            )
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("اطلاعات و فیلدهای دلخواه:", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { dynamicFields.add("" to "") }) {
                            Icon(Icons.Default.Add, null)
                            Text("فیلد جدید")
                        }
                    }
                }
                items(dynamicFields.size) { index ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = dynamicFields[index].first,
                            onValueChange = { dynamicFields[index] = it to dynamicFields[index].second },
                            label = { Text("عنوان (مثلاً VPN)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = dynamicFields[index].second,
                            onValueChange = { dynamicFields[index] = dynamicFields[index].first to it },
                            label = { Text("مقدار") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        IconButton(onClick = { dynamicFields.removeAt(index) }) {
                            Icon(Icons.Default.RemoveCircleOutline, null, tint = Color.Red)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(phone, name, selectedTagId, dynamicFields.toList()) },
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) { Text("ذخیره") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
fun TagsTab(tags: List<TagEntity>, db: AppDatabase) {
    val scope = rememberCoroutineScope()
    var newTagName by remember { mutableStateOf("") }
    var selectedPalette by remember { mutableStateOf(PastelOptions.first()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("تعریف برچسب با رنگ پاستیلی", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NavyPurple)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = newTagName,
            onValueChange = { newTagName = it },
            label = { Text("نام دسته (مثلاً: مشتری تعمیرات)") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PastelOptions) { option ->
                val bg = Color(android.graphics.Color.parseColor(option.bgHex))
                val br = Color(android.graphics.Color.parseColor(option.borderHex))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .border(if (selectedPalette == option) 4.dp else 2.dp, if (selectedPalette == option) NavyPurple else br, CircleShape)
                        .clickable { selectedPalette = option }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (newTagName.isNotBlank()) {
                    scope.launch {
                        db.dao().insertTag(
                            TagEntity(
                                name = newTagName.trim(),
                                bgHex = selectedPalette.bgHex,
                                borderHex = selectedPalette.borderHex
                            )
                        )
                        newTagName = ""
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
            modifier = Modifier.fillMaxWidth()
        ) { Text("افزودن برچسب") }

        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tags) { tag ->
                val bg = try { Color(android.graphics.Color.parseColor(tag.bgHex)) } catch (_: Exception) { Color(0xFFF3E5F5) }
                val br = try { Color(android.graphics.Color.parseColor(tag.borderHex)) } catch (_: Exception) { PrimaryPurple }
                Card(
                    modifier = Modifier.border(2.dp, br, RoundedCornerShape(12.dp)),
                    colors = CardDefaults.cardColors(containerColor = bg)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White).border(2.dp, br, CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Text(tag.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = NavyPurple)
                        IconButton(onClick = { scope.launch { db.dao().deleteTag(tag) } }) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFFD32F2F))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionsTab() {
    val context = LocalContext.current
    val hasOverlay = Settings.canDrawOverlays(context)
    val hasPhone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("وضعیت مجوزهای ضروری برنامه", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NavyPurple)

        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("۱. مجوز نمایش روی سایر برنامه‌ها (Overlay)", fontWeight = FontWeight.Bold)
                Text(if (hasOverlay) "وضعیت: فعال است" else "وضعیت: غیرفعال (برای نمایش کادر وسط صفحه ضروری است)")
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("فعال‌سازی مجوز نمایش روی صفحه") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("۲. مجوز خواندن وضعیت تماس و گزارش تماس", fontWeight = FontWeight.Bold)
                Text(if (hasPhone) "وضعیت: فعال است" else "وضعیت: نیاز به تایید در تنظیمات برنامه")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("۳. مجوز اعلان‌ها (برای ثبت سریع تماس ناشناس)", fontWeight = FontWeight.Bold)
                Text(if (hasNotif) "وضعیت: فعال است" else "وضعیت: نیاز به تایید در تنظیمات اعلان برنامه")
            }
        }

        Text("طراحی و توسعه اختصاصی JRweb (jrweb.ir)", color = PrimaryPurple, fontSize = 12.sp)
    }
}
