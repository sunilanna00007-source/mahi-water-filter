package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.AuthSessionPrefs
import com.example.data.firebase.LoginPortal
import com.example.data.firebase.MahiRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.isAdminMobile
import com.example.data.firebase.isBootstrappedAdminAccount
import com.example.data.firebase.signOut
import com.example.data.model.ApkDownloadLog
import com.example.data.model.ApkRelease
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.InventoryEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentType
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.localization.AppLanguage
import com.example.localization.LocalStrings
import com.example.localization.stringsFor
import com.example.services.LocalNotificationHelper
import com.example.services.VoiceIntent
import com.example.services.WhatsAppEngine
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.BillingAndPaymentsScreen
import com.example.ui.admin.BookingsAndStaffScreen
import com.example.ui.admin.CustomersScreen
import com.example.ui.admin.DeliveriesScreen
import com.example.ui.admin.InventoryAndExpensesScreen
import com.example.ui.admin.ReportsAndSettingsScreen
import com.example.ui.admin.WhatsAppCenterScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.WorkspaceOnboardingScreen
import com.example.ui.components.EmptyStateView
import com.example.ui.components.VoiceCommandDialog
import com.example.ui.customer.CustomerPortalScreen
import com.example.ui.delivery.DeliveryBoyScreen
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.MahiWaterTheme
import com.example.ui.website.WebsiteScreen
import com.example.viewmodel.MahiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize Firebase App Check before any Compose/ViewModel/Firebase calls.
        configureAppCheck(this, intent)
        if (!AuthSessionPrefs.coldLaunchHandled) {
            AuthSessionPrefs.coldLaunchHandled = true
            if (!AuthSessionPrefs.isRememberMeEnabled(this) && Firebase.auth.currentUser != null) {
                AuthSessionPrefs.setSelectedPortal(this, null)
                AuthSessionPrefs.setSignUpIntent(this, false)
                Firebase.auth.signOut()
            }
        }
        enableEdgeToEdge()
        setContent {
            MahiWaterAppRoot()
        }
    }
}

@Composable
private fun MahiWaterAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var showPublicBooking by remember { mutableStateOf(false) }
    var intendedPortal by remember { mutableStateOf(AuthSessionPrefs.getSelectedPortal(context)) }

    LaunchedEffect(firebaseUser?.uid) {
        intendedPortal = AuthSessionPrefs.getSelectedPortal(context)
    }

    MahiWaterTheme {
        CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
            val activeUser = firebaseUser
            if (activeUser == null) {
                if (showPublicBooking) {
                    BackHandler { showPublicBooking = false }
                    WebsiteScreen(
                        business = Business(),
                        isAuthenticated = false,
                        onBack = { showPublicBooking = false },
                        onOpenLogin = { showPublicBooking = false }
                    )
                } else {
                    AuthScreen(
                        onAuthSuccess = { portal -> intendedPortal = portal },
                        onOpenPublicBooking = { showPublicBooking = true }
                    )
                }
            } else {
                val uid = activeUser.uid
                val userEmail = activeUser.email.orEmpty()
                val userPhone = activeUser.phoneNumber.orEmpty()
                val userName = activeUser.displayName?.takeIf { it.isNotBlank() }
                    ?: userEmail.takeIf { it.isNotBlank() }
                    ?: userPhone.takeIf { it.isNotBlank() }
                    ?: "Mahi User"
                key(uid) {
                    val repo = remember(context.applicationContext) { MahiRepository(context.applicationContext) }
                    val vm: MahiViewModel = viewModel(
                        key = "mahi_vm_$uid",
                        factory = object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                return MahiViewModel(repo, uid) as T
                            }
                        }
                    )
                    SignedInHost(
                        uid = uid,
                        userEmail = userEmail,
                        userPhone = userPhone,
                        userName = userName,
                        intendedPortal = intendedPortal,
                        onSwitchPortal = { p ->
                            AuthSessionPrefs.setSelectedPortal(context, p)
                            intendedPortal = p
                        },
                        viewModel = vm,
                        onSignOut = {
                            signOut(credentialManager, scope, context) {
                                intendedPortal = null
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SignedInHost(
    uid: String,
    userEmail: String,
    userPhone: String,
    userName: String,
    intendedPortal: LoginPortal?,
    onSwitchPortal: (LoginPortal?) -> Unit,
    viewModel: MahiViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val businessState by viewModel.businessState.collectAsStateWithLifecycle()
    val publicBusinessesState by viewModel.publicBusinessesState.collectAsStateWithLifecycle()
    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val deliveriesState by viewModel.deliveriesState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.paymentsState.collectAsStateWithLifecycle()
    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val expensesState by viewModel.expensesState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val branchesState by viewModel.branchesState.collectAsStateWithLifecycle()
    val whatsappLogsState by viewModel.whatsappLogsState.collectAsStateWithLifecycle()
    val requestsState by viewModel.customerRequestsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val activityLogsState by viewModel.activityLogsState.collectAsStateWithLifecycle()
    val bookingsState by viewModel.bookingsState.collectAsStateWithLifecycle()
    val apkReleasesState by viewModel.apkReleasesState.collectAsStateWithLifecycle()
    val apkDownloadLogsState by viewModel.apkDownloadLogsState.collectAsStateWithLifecycle()
    val inventoryEntriesState by viewModel.inventoryEntriesState.collectAsStateWithLifecycle()
    val voiceUiState by viewModel.voiceUiState.collectAsStateWithLifecycle()
    val selectedBranchId by viewModel.selectedBranchId.collectAsStateWithLifecycle()
    val actionStatus by viewModel.actionStatus.collectAsStateWithLifecycle()
    val authGateFailure by viewModel.authGateFailure.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showWebsiteFull by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var pendingVoiceIntent by remember { mutableStateOf<VoiceIntent?>(null) }
    var notifiedApkCode by remember { mutableLongStateOf(0L) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    val business = (businessState as? UiState.Success)?.data
    val profile = (userProfileState as? UiState.Success)?.data

    LaunchedEffect(profile?.userId, business?.id) {
        if (profile != null && business != null && Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(authGateFailure) {
        val failure = authGateFailure
        if (!failure.isNullOrBlank()) {
            AuthSessionPrefs.pendingAuthGateError = failure
            viewModel.clearAuthGateFailure()
            onSignOut()
        }
    }

    LaunchedEffect(actionStatus) {
        val msg = actionStatus
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val deliveries = (deliveriesState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val bills = (billsState as? UiState.Success)?.data.orEmpty()
    val expenses = (expensesState as? UiState.Success)?.data.orEmpty()
    val staff = (staffState as? UiState.Success)?.data.orEmpty()
    val branches = (branchesState as? UiState.Success)?.data.orEmpty()
    val whatsappLogs = (whatsappLogsState as? UiState.Success)?.data.orEmpty()
    val requests = (requestsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val activityLogs = (activityLogsState as? UiState.Success)?.data.orEmpty()
    val bookings = (bookingsState as? UiState.Success)?.data.orEmpty()
    val apkReleases = (apkReleasesState as? UiState.Success)?.data.orEmpty()
    val apkDownloadLogs = (apkDownloadLogsState as? UiState.Success)?.data.orEmpty()
    val inventoryEntries = (inventoryEntriesState as? UiState.Success)?.data.orEmpty()
    val latestPublishedApk = apkReleases.firstOrNull { it.published } ?: apkReleases.firstOrNull()

    LaunchedEffect(profile?.businessId, business?.ownerUid) {
        if (profile != null && business != null && business.ownerUid.isNotBlank()) {
            viewModel.syncLocalBookingsToCloud(context, profile.businessId, business.ownerUid)
        }
    }

    LaunchedEffect(business?.latestApkPublished, business?.latestApkCode) {
        val biz = business ?: return@LaunchedEffect
        if (biz.latestApkPublished && biz.latestApkCode > BuildConfig.VERSION_CODE && biz.latestApkCode > notifiedApkCode) {
            notifiedApkCode = biz.latestApkCode
            LocalNotificationHelper.showNotification(
                context,
                "Update Available: Mahi Water Filter v${biz.latestApkVersion}",
                "Download the latest Android APK from Dashboard or Website safely without losing data."
            )
        }
    }

    CompositionLocalProvider(LocalStrings provides stringsFor(currentLanguage)) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (val pState = userProfileState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyStateView(
                            icon = Icons.Default.Assessment,
                            title = "Workspace Error",
                            subtitle = pState.message
                        )
                        TextButton(onClick = onSignOut) { Text("Sign Out") }
                    }
                }

                is UiState.Success -> {
                    if (showWebsiteFull) {
                        BackHandler { showWebsiteFull = false }
                        WebsiteScreen(
                            business = business ?: Business(),
                            isAuthenticated = true,
                            latestApkRelease = latestPublishedApk,
                            onBack = { showWebsiteFull = false },
                            onSubmitAuthenticatedBooking = { bk ->
                                val biz = business
                                if (biz != null) {
                                    viewModel.submitBookingAuthenticated(context, biz.id, biz.ownerUid, bk)
                                }
                            },
                            onDownloadApk = {
                                viewModel.downloadOrExportApk(
                                    context = context,
                                    business = business ?: Business(),
                                    release = latestPublishedApk,
                                    role = pState.data?.role ?: "USER",
                                    source = "WEBSITE"
                                )
                            }
                        )
                    } else if (pState.data == null) {
                        val isBootstrappedAdmin = isBootstrappedAdminAccount(userEmail, userPhone)
                        var autoConnectTriggered by remember(uid, intendedPortal, userPhone, userEmail) { mutableStateOf(false) }
                        LaunchedEffect(uid, intendedPortal, userPhone, userEmail) {
                            if (!autoConnectTriggered) {
                                val isSignUp = AuthSessionPrefs.isSignUpIntent(context)
                                val effectivePortal = when {
                                    isBootstrappedAdmin && (intendedPortal == null || (intendedPortal == LoginPortal.CUSTOMER && !isSignUp)) ->
                                        LoginPortal.OWNER
                                    intendedPortal != null -> intendedPortal
                                    else -> null
                                }
                                if (effectivePortal != null) {
                                    autoConnectTriggered = true
                                    if (intendedPortal != effectivePortal) {
                                        onSwitchPortal(effectivePortal)
                                    }
                                    when (effectivePortal) {
                                        LoginPortal.OWNER -> viewModel.setupOwnerWorkspace(signOutOnFailure = true)
                                        LoginPortal.DELIVERY_BOY -> viewModel.joinAsDeliveryBoy(MahiRepository.DEFAULT_BUSINESS_ID, signOutOnFailure = true)
                                        LoginPortal.CUSTOMER -> viewModel.tryAutoLinkCustomer(MahiRepository.DEFAULT_BUSINESS_ID, failIfUnregistered = !isSignUp)
                                    }
                                }
                            }
                        }
                        val pubBusinesses = (publicBusinessesState as? UiState.Success)?.data.orEmpty()
                        WorkspaceOnboardingScreen(
                            userEmail = userEmail,
                            userPhone = userPhone,
                            userName = userName,
                            intendedPortal = intendedPortal,
                            publicBusinesses = pubBusinesses,
                            isBusy = isBusy,
                            statusMessage = actionStatus,
                            onSetupOwner = { viewModel.setupOwnerWorkspace() },
                            onJoinDeliveryBoy = { bizId -> viewModel.joinAsDeliveryBoy(bizId) },
                            onRegisterCustomer = { bizId, name, mobile, addr, area ->
                                viewModel.registerAsCustomer(bizId, name, mobile, addr, area)
                            },
                            onSwitchPortal = onSwitchPortal,
                            onOpenWebsitePreview = { showWebsiteFull = true },
                            onSignOut = onSignOut
                        )
                    } else if (business == null) {
                        val isBootstrappedAdmin = isBootstrappedAdminAccount(userEmail, userPhone)
                        when (val bState = businessState) {
                            is UiState.Error -> {
                                PortalDisabledScreen(
                                    title = "Workspace Connection Issue",
                                    subtitle = bState.message,
                                    primaryActionText = if (pState.data.roleEnum() == UserRole.OWNER || isBootstrappedAdmin) "Initialize / Retry Workspace" else null,
                                    onPrimaryAction = if (pState.data.roleEnum() == UserRole.OWNER || isBootstrappedAdmin) {
                                        { viewModel.setupOwnerWorkspace() }
                                    } else null,
                                    onSignOut = onSignOut
                                )
                            }
                            is UiState.Success -> {
                                if (pState.data.roleEnum() == UserRole.OWNER || isBootstrappedAdmin) {
                                    LaunchedEffect(uid) { viewModel.setupOwnerWorkspace() }
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (isBusy) {
                                            CircularProgressIndicator()
                                        }
                                        Text(
                                            text = if (isBusy) "Initializing Mahi Water Filter workspace..."
                                            else (actionStatus ?: "Workspace initialization did not complete."),
                                            modifier = Modifier.padding(top = 12.dp),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (!isBusy) {
                                            Button(
                                                onClick = { viewModel.setupOwnerWorkspace() },
                                                modifier = Modifier.padding(top = 12.dp).testTag("retry_workspace_setup_btn")
                                            ) {
                                                Text("Retry Workspace Setup")
                                            }
                                        }
                                        TextButton(onClick = onSignOut, modifier = Modifier.padding(top = 8.dp)) { Text("Sign Out") }
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                } else {
                                    PortalDisabledScreen(
                                        title = "Workspace Unavailable",
                                        subtitle = "Business workspace (${pState.data.businessId}) could not be loaded. Contact Admin.",
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                            else -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(modifier = Modifier.weight(1f))
                                    CircularProgressIndicator()
                                    Text(
                                        text = "Loading Mahi Water Filter workspace...",
                                        modifier = Modifier.padding(top = 12.dp),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (pState.data.roleEnum() == UserRole.OWNER || isBootstrappedAdmin) {
                                        TextButton(
                                            onClick = { viewModel.setupOwnerWorkspace() },
                                            modifier = Modifier.padding(top = 12.dp)
                                        ) { Text("Re-initialize Workspace") }
                                    }
                                    TextButton(onClick = onSignOut, modifier = Modifier.padding(top = 4.dp)) { Text("Sign Out") }
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else if (intendedPortal == LoginPortal.OWNER && isBootstrappedAdminAccount(userEmail, userPhone) && pState.data.roleEnum() != UserRole.OWNER) {
                        LaunchedEffect(uid) {
                            viewModel.setupOwnerWorkspace()
                        }
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            if (isBusy) CircularProgressIndicator()
                            Text(
                                text = if (isBusy) "Connecting Admin workspace..."
                                else (actionStatus ?: "Unable to switch to Admin workspace."),
                                modifier = Modifier.padding(top = 12.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (!isBusy) {
                                Button(
                                    onClick = { viewModel.setupOwnerWorkspace() },
                                    modifier = Modifier.padding(top = 12.dp)
                                ) { Text("Retry Admin Connect") }
                            }
                            TextButton(onClick = onSignOut, modifier = Modifier.padding(top = 8.dp)) { Text("Sign Out") }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    } else if (
                        intendedPortal != null &&
                        intendedPortal.roleKey != pState.data.role &&
                        !(isBootstrappedAdminAccount(userEmail, userPhone) && pState.data.roleEnum() == UserRole.OWNER && intendedPortal == LoginPortal.CUSTOMER)
                    ) {
                        val contactLabel = userPhone.ifBlank { userEmail }.ifBlank { "This account" }
                        PortalDisabledScreen(
                            title = "Unauthorized Portal Access",
                            subtitle = "You selected ${intendedPortal.title}, but $contactLabel is registered as ${pState.data.roleEnum().name}. Unauthorized access is blocked.",
                            primaryActionText = "Open My ${pState.data.roleEnum().name} Dashboard",
                            onPrimaryAction = { onSwitchPortal(LoginPortal.fromRole(pState.data.roleEnum())) },
                            onSignOut = onSignOut
                        )
                    } else {
                        when (pState.data.roleEnum()) {
                            UserRole.OWNER -> {
                                val authorizedOwner = business.ownerUid == uid ||
                                    userEmail.equals(MahiRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) ||
                                    isAdminMobile(userPhone)
                                if (!authorizedOwner) {
                                    PortalDisabledScreen(
                                        title = "Unauthorized Admin Access",
                                        subtitle = "Only Admin mobile 9860982535 or authorized Admin accounts can access the Admin Dashboard for ${business.businessName}.",
                                        onSignOut = onSignOut
                                    )
                                } else {
                                    OwnerMainScaffold(
                                        business = business,
                                        customers = customers,
                                        deliveries = deliveries,
                                        payments = payments,
                                        bills = bills,
                                        expenses = expenses,
                                        staff = staff,
                                        branches = branches,
                                        whatsappLogs = whatsappLogs,
                                        requests = requests,
                                        activityLogs = activityLogs,
                                        bookings = bookings,
                                        apkReleases = apkReleases,
                                        apkDownloadLogs = apkDownloadLogs,
                                        inventoryEntries = inventoryEntries,
                                        selectedBranchId = selectedBranchId,
                                        currentLanguage = currentLanguage,
                                        isBusy = isBusy,
                                        pendingVoiceIntent = pendingVoiceIntent,
                                        onConsumeVoiceIntent = { pendingVoiceIntent = null },
                                        viewModel = viewModel,
                                        onSelectBranch = { viewModel.setSelectedBranch(it) },
                                        onOpenWebsite = { showWebsiteFull = true },
                                        onOpenVoiceAssistant = { showVoiceDialog = true },
                                        onSignOut = onSignOut
                                    )
                                }
                            }

                            UserRole.DELIVERY_BOY -> {
                                val currentStaff = staff.firstOrNull {
                                    it.staffUid == uid || it.id == pState.data.linkedStaffId
                                }
                                if (!business.staffLoginEnabled) {
                                    PortalDisabledScreen(
                                        title = "Staff Login Disabled",
                                        subtitle = "Admin has temporarily disabled Delivery Staff login. Contact ${business.supportPhone}.",
                                        onSignOut = onSignOut
                                    )
                                } else if (staffState is UiState.Success && (currentStaff == null || !currentStaff.active)) {
                                    PortalDisabledScreen(
                                        title = "Account Disabled by Admin",
                                        subtitle = "Your Staff account has been disabled or removed by Admin. Contact ${business.supportPhone}.",
                                        onSignOut = onSignOut
                                    )
                                } else {
                                    DeliveryBoyScreen(
                                        business = business,
                                        currentStaff = currentStaff,
                                        assignedCustomers = customers,
                                        deliveries = deliveries,
                                        bookings = bookings,
                                        currentLanguage = currentLanguage,
                                        isBusy = isBusy,
                                        onSelectLanguage = { viewModel.setLanguage(it) },
                                        onRecordDelivery = { c, dk, full, empty, cash, online, st, bId, bName, sendWa, notes, dType, slot, existing ->
                                            viewModel.recordDelivery(
                                                context, business.id, business, c, dk, full, empty,
                                                cash, online, st, bId, bName, sendWa, notes, dType, slot, existing
                                            )
                                        },
                                        onRecordBulkDeliveries = { dk, items, includeFee, onComplete ->
                                            viewModel.recordBulkDeliveries(
                                                context = context,
                                                businessId = business.id,
                                                business = business,
                                                dateKey = dk,
                                                items = items,
                                                deliveryBoyId = currentStaff?.id.orEmpty(),
                                                deliveryBoyName = currentStaff?.name ?: userName,
                                                includeDeliveryFee = includeFee,
                                                onComplete = onComplete
                                            )
                                        },
                                        onSendDeliveryWhatsApp = { cust, _, msgType, msg ->
                                            viewModel.dispatchSingleWhatsApp(
                                                context = context,
                                                businessId = business.id,
                                                business = business,
                                                customer = cust,
                                                messageType = msgType,
                                                messageBody = msg,
                                                attachQr = true,
                                                dateKey = MahiRepository.todayDateKey()
                                            )
                                        },
                                        onQuickAddCustomer = { c ->
                                            viewModel.saveCustomer(business.id, business.ownerUid, c)
                                        },
                                        onOpenVoiceAssistant = { showVoiceDialog = true },
                                        onSignOut = onSignOut
                                    )
                                }
                            }

                            UserRole.CUSTOMER -> {
                                val myCustomer = customers.firstOrNull {
                                    it.id == pState.data.linkedCustomerId || it.customerUid == uid
                                }
                                if (!business.customerLoginEnabled) {
                                    PortalDisabledScreen(
                                        title = "Customer Login Disabled",
                                        subtitle = "Admin has temporarily disabled Customer login. Contact ${business.supportPhone}.",
                                        onSignOut = onSignOut
                                    )
                                } else if (customersState is UiState.Success && myCustomer != null && myCustomer.status == CustomerStatus.INACTIVE.name) {
                                    PortalDisabledScreen(
                                        title = "Account Disabled by Admin",
                                        subtitle = "Your Customer account is currently inactive. Contact ${business.supportPhone}.",
                                        onSignOut = onSignOut
                                    )
                                } else {
                                    CustomerPortalScreen(
                                        business = business,
                                        customer = myCustomer,
                                        deliveries = deliveries,
                                        payments = payments,
                                        bills = bills,
                                        requests = requests,
                                        notifications = notifications,
                                        currentLanguage = currentLanguage,
                                        onSelectLanguage = { viewModel.setLanguage(it) },
                                        onSubmitPaymentClaim = { cust, amt, utr ->
                                            viewModel.recordPayment(
                                                context = context,
                                                businessId = business.id,
                                                ownerUid = business.ownerUid,
                                                customer = cust,
                                                amount = amt,
                                                method = PaymentMethod.UPI,
                                                paymentType = PaymentType.REGULAR,
                                                status = PaymentVerificationStatus.PENDING_VERIFICATION,
                                                referenceId = utr,
                                                dateKey = MahiRepository.todayDateKey(),
                                                recordedByName = cust.name,
                                                notes = "Submitted from Customer Portal"
                                            )
                                        },
                                        onSubmitRequest = { cust, type, jars, msg ->
                                            viewModel.submitCustomerRequest(business.id, business.ownerUid, cust, type, jars, msg)
                                        },
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }

                        if (showVoiceDialog && business.voiceCommandsEnabled) {
                            val currentStaff = staff.firstOrNull { it.staffUid == uid || it.id == profile?.linkedStaffId }
                            val isOwner = profile?.roleEnum() == UserRole.OWNER
                            VoiceCommandDialog(
                                business = business,
                                customers = customers,
                                voiceState = voiceUiState,
                                canDeliveryEntry = isOwner || (currentStaff?.permissions?.canDeliveryEntry != false),
                                canPaymentEntry = isOwner || (currentStaff?.permissions?.canPaymentEntry != false),
                                canWhatsappMessaging = isOwner || (currentStaff?.permissions?.canWhatsappMessaging != false),
                                onAnalyzeCommand = { text -> viewModel.parseVoiceCommand(text, customers) },
                                onClearVoiceState = { viewModel.clearVoiceState() },
                                onConfirmDelivery = { c, full, empty, cash, online, dt, wa ->
                                    viewModel.recordDelivery(
                                        context = context,
                                        businessId = business.id,
                                        business = business,
                                        customer = c,
                                        dateKey = MahiRepository.todayDateKey(),
                                        fullJars = full,
                                        emptyReturned = empty,
                                        cashCollected = cash,
                                        onlineCollected = online,
                                        deliveryStatus = DeliveryStatus.COMPLETED,
                                        deliveryBoyId = currentStaff?.id ?: "",
                                        deliveryBoyName = currentStaff?.name ?: userName,
                                        sendWhatsappNow = wa,
                                        notes = "Logged via AI Voice Command",
                                        deliveryType = dt
                                    )
                                },
                                onConfirmPayment = { c, amt, method ->
                                    viewModel.recordPayment(
                                        context = context,
                                        businessId = business.id,
                                        ownerUid = business.ownerUid,
                                        customer = c,
                                        amount = amt,
                                        method = method,
                                        paymentType = PaymentType.REGULAR,
                                        status = PaymentVerificationStatus.CONFIRMED,
                                        referenceId = "VOICE-${System.currentTimeMillis() % 10000}",
                                        dateKey = MahiRepository.todayDateKey(),
                                        recordedByName = userName,
                                        notes = "Recorded via AI Voice Command"
                                    )
                                },
                                onNavigateIntent = { intent ->
                                    pendingVoiceIntent = intent
                                },
                                onDismiss = { showVoiceDialog = false }
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)
            )
        }
    }
}

private enum class OwnerTab(val title: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard),
    CUSTOMERS("Customers", Icons.Default.Group),
    DELIVERIES("Deliveries", Icons.Default.LocalShipping),
    BILLING("Billing", Icons.AutoMirrored.Filled.ReceiptLong),
    WHATSAPP("WhatsApp", Icons.AutoMirrored.Filled.Chat),
    MORE("More", Icons.Default.MoreHoriz)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerMainScaffold(
    business: Business,
    customers: List<Customer>,
    deliveries: List<com.example.data.model.Delivery>,
    payments: List<com.example.data.model.Payment>,
    bills: List<com.example.data.model.Bill>,
    expenses: List<com.example.data.model.Expense>,
    staff: List<com.example.data.model.StaffMember>,
    branches: List<com.example.data.model.Branch>,
    whatsappLogs: List<com.example.data.model.WhatsAppLog>,
    requests: List<com.example.data.model.CustomerRequest>,
    activityLogs: List<com.example.data.model.ActivityLog>,
    bookings: List<com.example.data.model.BookingRequest>,
    apkReleases: List<ApkRelease>,
    apkDownloadLogs: List<ApkDownloadLog>,
    inventoryEntries: List<InventoryEntry>,
    selectedBranchId: String,
    currentLanguage: AppLanguage,
    isBusy: Boolean,
    pendingVoiceIntent: VoiceIntent?,
    onConsumeVoiceIntent: () -> Unit,
    viewModel: MahiViewModel,
    onSelectBranch: (String) -> Unit,
    onOpenWebsite: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var currentTab by remember { mutableStateOf(OwnerTab.DASHBOARD) }
    var moreSubTab by remember { mutableIntStateOf(0) }
    var openAddCustomerNow by remember { mutableStateOf(false) }
    var preselectedDeliveryCustomer by remember { mutableStateOf<Customer?>(null) }
    var preselectedPaymentCustomer by remember { mutableStateOf<Customer?>(null) }
    var preselectedWaCustomer by remember { mutableStateOf<Customer?>(null) }
    var branchMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(pendingVoiceIntent) {
        when (pendingVoiceIntent) {
            VoiceIntent.SHOW_TODAY_SALES -> {
                currentTab = OwnerTab.DASHBOARD
                onConsumeVoiceIntent()
            }
            VoiceIntent.SHOW_PENDING_BILLS -> {
                currentTab = OwnerTab.BILLING
                onConsumeVoiceIntent()
            }
            VoiceIntent.ADD_CUSTOMER -> {
                openAddCustomerNow = true
                currentTab = OwnerTab.CUSTOMERS
                onConsumeVoiceIntent()
            }
            VoiceIntent.SHOW_LAST_MONTH -> {
                moreSubTab = 2
                currentTab = OwnerTab.MORE
                onConsumeVoiceIntent()
            }
            VoiceIntent.SEARCH_CUSTOMER -> {
                currentTab = OwnerTab.CUSTOMERS
                onConsumeVoiceIntent()
            }
            else -> {}
        }
    }

    if (currentTab != OwnerTab.DASHBOARD) {
        BackHandler { currentTab = OwnerTab.DASHBOARD }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(business.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${strings.dashboard} • ${currentLanguage.code}", style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        actions = {
                            if (branches.isNotEmpty()) {
                                Box {
                                    TextButton(onClick = { branchMenuExpanded = true }) {
                                        Text(if (selectedBranchId == "ALL") "All Branches" else branches.firstOrNull { it.id == selectedBranchId }?.name ?: selectedBranchId)
                                    }
                                    DropdownMenu(expanded = branchMenuExpanded, onDismissRequest = { branchMenuExpanded = false }) {
                                        DropdownMenuItem(text = { Text("All Branches") }, onClick = { onSelectBranch("ALL"); branchMenuExpanded = false })
                                        branches.forEach { br ->
                                            DropdownMenuItem(text = { Text(br.name) }, onClick = { onSelectBranch(br.id); branchMenuExpanded = false })
                                        }
                                    }
                                }
                            }
                            if (business.voiceCommandsEnabled && currentTab == OwnerTab.DELIVERIES) {
                                IconButton(onClick = onOpenVoiceAssistant, modifier = Modifier.testTag("topbar_voice_btn")) {
                                    Icon(Icons.Default.Mic, contentDescription = "AI Voice Command")
                                }
                            }
                            IconButton(onClick = onOpenWebsite, modifier = Modifier.testTag("topbar_website_btn")) {
                                Icon(Icons.Default.Language, contentDescription = strings.website)
                            }
                            TextButton(onClick = onSignOut) { Text(strings.signOut) }
                        }
                    )
                    if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        OwnerTab.entries.forEach { tab ->
                            val label = when (tab) {
                                OwnerTab.DASHBOARD -> strings.dashboard
                                OwnerTab.CUSTOMERS -> strings.customers
                                OwnerTab.DELIVERIES -> strings.deliveries
                                OwnerTab.BILLING -> strings.billing
                                OwnerTab.WHATSAPP -> strings.whatsapp
                                OwnerTab.MORE -> strings.more
                            }
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (business.voiceCommandsEnabled && currentTab != OwnerTab.DELIVERIES) {
                    FloatingActionButton(
                        onClick = onOpenVoiceAssistant,
                        containerColor = AquaCyan,
                        modifier = Modifier.testTag("owner_voice_fab")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "AI Voice Command")
                    }
                }
            }
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (useRail) {
                    NavigationRail {
                        OwnerTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = { Text(tab.title) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        OwnerTab.DASHBOARD -> {
                            val latestApk = apkReleases.firstOrNull { it.published } ?: apkReleases.firstOrNull()
                            AdminDashboardScreen(
                                business = business,
                                customers = customers,
                                deliveries = deliveries,
                                payments = payments,
                                expenses = expenses,
                                staff = staff,
                                requests = requests,
                                bookings = bookings,
                                latestApkRelease = latestApk,
                                onQuickAddCustomer = {
                                    openAddCustomerNow = true
                                    currentTab = OwnerTab.CUSTOMERS
                                },
                                onQuickLogDelivery = { currentTab = OwnerTab.DELIVERIES },
                                onOpenBilling = { currentTab = OwnerTab.BILLING },
                                onOpenWhatsAppCenter = { currentTab = OwnerTab.WHATSAPP },
                                onOpenVoiceAssistant = onOpenVoiceAssistant,
                                onDownloadApk = {
                                    viewModel.downloadOrExportApk(context, business, latestApk, "OWNER", "ADMIN_DASHBOARD")
                                }
                            )
                        }

                        OwnerTab.CUSTOMERS -> CustomersScreen(
                            business = business,
                            customers = customers,
                            deliveries = deliveries,
                            payments = payments,
                            staff = staff,
                            selectedBranchId = selectedBranchId,
                            openAddDialogImmediately = openAddCustomerNow,
                            onConsumeAddDialogFlag = { openAddCustomerNow = false },
                            onSaveCustomer = { viewModel.saveCustomer(business.id, business.ownerUid, it) },
                            onDeleteCustomer = { viewModel.deleteCustomer(business.id, it) },
                            onQuickDeliver = { c ->
                                preselectedDeliveryCustomer = c
                                currentTab = OwnerTab.DELIVERIES
                            },
                            onQuickPayment = { c ->
                                preselectedPaymentCustomer = c
                                currentTab = OwnerTab.BILLING
                            },
                            onSendWhatsAppReminder = { c ->
                                preselectedWaCustomer = c
                                currentTab = OwnerTab.WHATSAPP
                            }
                        )

                        OwnerTab.DELIVERIES -> DeliveriesScreen(
                            business = business,
                            customers = customers,
                            deliveries = deliveries,
                            payments = payments,
                            staff = staff,
                            selectedBranchId = selectedBranchId,
                            isBusy = isBusy,
                            preselectedCustomerForDialog = preselectedDeliveryCustomer,
                            onClearPreselectedCustomer = { preselectedDeliveryCustomer = null },
                            onRecordDelivery = { c, dk, full, empty, cash, online, st, bId, bName, sendWa, notes, dType, slot, existing ->
                                viewModel.recordDelivery(
                                    context, business.id, business, c, dk, full, empty, cash, online,
                                    st, bId, bName, sendWa, notes, dType, slot, existing
                                )
                            },
                            onRecordBulkDeliveries = { dk, items, includeFee, onComplete ->
                                viewModel.recordBulkDeliveries(
                                    context = context,
                                    businessId = business.id,
                                    business = business,
                                    dateKey = dk,
                                    items = items,
                                    deliveryBoyId = "owner",
                                    deliveryBoyName = "Owner",
                                    includeDeliveryFee = includeFee,
                                    onComplete = onComplete
                                )
                            },
                            onSendDeliveryWhatsApp = { cust, _, msgType, msg ->
                                viewModel.dispatchSingleWhatsApp(
                                    context = context,
                                    businessId = business.id,
                                    business = business,
                                    customer = cust,
                                    messageType = msgType,
                                    messageBody = msg,
                                    attachQr = true,
                                    dateKey = MahiRepository.todayDateKey()
                                )
                            }
                        )

                        OwnerTab.BILLING -> BillingAndPaymentsScreen(
                            business = business,
                            customers = customers,
                            deliveries = deliveries,
                            payments = payments,
                            bills = bills,
                            preselectedCustomerForPayment = preselectedPaymentCustomer,
                            onClearPreselectedPayment = { preselectedPaymentCustomer = null },
                            onGenerateBill = { c, cycle, start, end ->
                                viewModel.generateBill(context, business, c, cycle, start, end, deliveries, payments)
                            },
                            onRecordPayment = { c, amt, method, pType, ref, dk, notes ->
                                viewModel.recordPayment(
                                    context, business.id, business.ownerUid, c, amt, method, pType,
                                    PaymentVerificationStatus.CONFIRMED, ref, dk, "Owner", notes
                                )
                            },
                            onVerifyPayment = { p, c, approve ->
                                viewModel.verifyPayment(business.id, p, c, approve)
                            },
                            onSendWhatsAppWithQr = { c, type, custom ->
                                val msg = WhatsAppEngine.buildAutomatedMessage(
                                    type = type,
                                    business = business,
                                    customer = c,
                                    dateKey = MahiRepository.todayDateKey(),
                                    customNote = custom
                                )
                                viewModel.dispatchSingleWhatsApp(
                                    context, business.id, business, c, type, msg, true, MahiRepository.todayDateKey()
                                )
                            }
                        )

                        OwnerTab.WHATSAPP -> WhatsAppCenterScreen(
                            business = business,
                            customers = customers,
                            deliveries = deliveries,
                            payments = payments,
                            logs = whatsappLogs,
                            preselectedCustomer = preselectedWaCustomer,
                            onClearPreselected = { preselectedWaCustomer = null },
                            onSendSingle = { c, type, body, attachQr, dk ->
                                viewModel.dispatchSingleWhatsApp(context, business.id, business, c, type, body, attachQr, dk)
                            },
                            onSendBatch = { list, type, attachQr, dk, note, skipDup ->
                                viewModel.sendBatchWhatsApp(
                                    context, business.id, business, list, deliveries, payments,
                                    type, attachQr, dk, note, whatsappLogs, skipDup
                                )
                            },
                            onRetryFailed = { log ->
                                viewModel.retryFailedWhatsApp(context, business.id, business, log, customers)
                            },
                            onSaveTemplatesAndApi = { updates ->
                                viewModel.saveBusinessSettings(business.id, updates)
                            }
                        )

                        OwnerTab.MORE -> Column(modifier = Modifier.fillMaxSize()) {
                            TabRow(selectedTabIndex = moreSubTab) {
                                Tab(selected = moreSubTab == 0, onClick = { moreSubTab = 0 }, text = { Text("Stock & Exp") })
                                Tab(selected = moreSubTab == 1, onClick = { moreSubTab = 1 }, text = { Text("Bookings/Staff") })
                                Tab(selected = moreSubTab == 2, onClick = { moreSubTab = 2 }, text = { Text("Reports/Set") })
                            }
                            when (moreSubTab) {
                                0 -> InventoryAndExpensesScreen(
                                    business = business,
                                    customers = customers,
                                    expenses = expenses,
                                    selectedBranchId = selectedBranchId,
                                    inventoryEntries = inventoryEntries,
                                    onAdjustInventory = { owned, full, empty, dmg, lost ->
                                        viewModel.adjustInventory(business.id, owned, full, empty, dmg, lost)
                                    },
                                    onRemindEmptyJars = { c ->
                                        val msg = WhatsAppEngine.buildAutomatedMessage(
                                            type = com.example.data.model.WhatsAppMessageType.EMPTY_JAR_REMINDER,
                                            business = business,
                                            customer = c,
                                            dateKey = MahiRepository.todayDateKey()
                                        )
                                        viewModel.dispatchSingleWhatsApp(
                                            context, business.id, business, c,
                                            com.example.data.model.WhatsAppMessageType.EMPTY_JAR_REMINDER,
                                            msg, false, MahiRepository.todayDateKey()
                                        )
                                    },
                                    onAddExpense = { dk, cat, title, amt, method, notes ->
                                        viewModel.addExpense(
                                            business.id, business.ownerUid,
                                            if (selectedBranchId == "ALL") "main" else selectedBranchId,
                                            dk, cat, title, amt, method, notes
                                        )
                                    },
                                    onDeleteExpense = { id -> viewModel.deleteExpense(business.id, id) }
                                )

                                1 -> BookingsAndStaffScreen(
                                    business = business,
                                    bookings = bookings,
                                    staff = staff,
                                    branches = branches,
                                    onUpdateBookingStatus = { id, st -> viewModel.updateBookingStatus(business.id, id, st) },
                                    onConvertBooking = { bk ->
                                        viewModel.convertBookingToCustomer(
                                            business.id, business.ownerUid, bk, customers, business.defaultJarPrice
                                        )
                                    },
                                    onSaveStaff = { st -> viewModel.saveStaff(business.id, business.ownerUid, st) },
                                    onDeleteStaff = { st -> viewModel.deleteStaff(business.id, st) },
                                    onSaveFeatureToggles = { updates -> viewModel.saveBusinessSettings(business.id, updates) }
                                )

                                else -> ReportsAndSettingsScreen(
                                    business = business,
                                    customers = customers,
                                    deliveries = deliveries,
                                    payments = payments,
                                    expenses = expenses,
                                    staff = staff,
                                    branches = branches,
                                    activityLogs = activityLogs,
                                    currentLanguage = currentLanguage,
                                    onSelectLanguage = { viewModel.setLanguage(it) },
                                    onUploadOriginalQr = { uri ->
                                        viewModel.uploadOriginalUpiQr(context, uri, business.id, business.ownerUid)
                                    },
                                    onUploadBusinessLogo = { uri ->
                                        viewModel.uploadBusinessLogo(context, uri, business.id, business.ownerUid)
                                    },
                                    onSaveBusinessSettings = { updates -> viewModel.saveBusinessSettings(business.id, updates) },
                                    onSaveBranch = { br -> viewModel.saveBranch(business.id, business.ownerUid, br) },
                                    onSendAnnouncement = { title, body, type ->
                                        viewModel.sendAnnouncement(business.id, business.ownerUid, "main", title, body, type)
                                    },
                                    onBuildBackupJson = { viewModel.buildBackupJson(business, customers, deliveries, payments, expenses) },
                                    onOpenWebsite = onOpenWebsite,
                                    apkReleases = apkReleases,
                                    apkDownloadLogs = apkDownloadLogs,
                                    onSaveApkRelease = { rel -> viewModel.saveApkRelease(business.id, business.ownerUid, rel, apkReleases) },
                                    onToggleApkPublished = { rel, pub -> viewModel.toggleApkPublished(business.id, rel, pub) },
                                    onDownloadApk = { rel, src -> viewModel.downloadOrExportApk(context, business, rel, "OWNER", src) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortalDisabledScreen(
    title: String,
    subtitle: String,
    primaryActionText: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))
        EmptyStateView(icon = Icons.Default.Language, title = title, subtitle = subtitle)
        if (primaryActionText != null && onPrimaryAction != null) {
            Button(
                onClick = onPrimaryAction,
                modifier = Modifier.padding(top = 12.dp).testTag("portal_switch_dashboard_btn")
            ) {
                Text(primaryActionText)
            }
        }
        TextButton(
            onClick = onSignOut,
            modifier = Modifier.padding(top = 8.dp).testTag("portal_blocked_signout_btn")
        ) {
            Text("Sign Out")
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}
