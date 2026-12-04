package com.example.ui.auth

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.ADMIN_MOBILE_LOCAL
import com.example.data.firebase.AuthSessionPrefs
import com.example.data.firebase.GoogleSignInButton
import com.example.data.firebase.LoginPortal
import com.example.data.firebase.MahiRepository
import com.example.data.firebase.OTP_EXPIRY_MILLIS
import com.example.data.firebase.PhoneOtpChallenge
import com.example.data.firebase.RESEND_COOLDOWN_SECONDS
import com.example.data.firebase.extractTenDigitMobile
import com.example.data.firebase.findActivity
import com.example.data.firebase.formatIndianMobileInput
import com.example.data.firebase.isAdminMobile
import com.example.data.firebase.normalizeIndianPhoneToE164
import com.example.data.firebase.openGoogleAccountRecovery
import com.example.data.firebase.sendPhoneOtp
import com.example.data.firebase.sendRecoveryPasswordResetEmail
import com.example.data.firebase.verifyPhoneOtpCode
import com.example.data.model.Business
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue
import com.example.ui.theme.WaterBlueDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthSuccess: (LoginPortal) -> Unit,
    onOpenPublicBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var selectedPortal by remember {
        mutableStateOf(AuthSessionPrefs.getSelectedPortal(context) ?: LoginPortal.OWNER)
    }
    var isSignUpMode by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(AuthSessionPrefs.isRememberMeEnabled(context)) }
    var mobileInput by remember {
        mutableStateOf(AuthSessionPrefs.getSavedMobileHint(context))
    }
    var otpCode by remember { mutableStateOf("") }
    var otpVisible by remember { mutableStateOf(true) }
    var otpChallenge by remember { mutableStateOf<PhoneOtpChallenge?>(null) }
    var isSendingOtp by remember { mutableStateOf(false) }
    var isVerifyingOtp by remember { mutableStateOf(false) }
    var resendSecondsLeft by remember { mutableIntStateOf(0) }
    var expirySecondsLeft by remember { mutableIntStateOf(0) }

    var errorMessage by remember { mutableStateOf<String?>(AuthSessionPrefs.consumePendingAuthGateError()) }
    var statusSuccessMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isSendingOtp) {
        if (isSendingOtp) {
            delay(22_000L)
            if (isSendingOtp) {
                isSendingOtp = false
                errorMessage = "SMS OTP request timed out. Please try Sign In with Google above or retry OTP."
            }
        }
    }

    LaunchedEffect(otpChallenge?.sentAtMillis, resendSecondsLeft) {
        if (resendSecondsLeft > 0) {
            delay(1000L)
            resendSecondsLeft -= 1
        }
    }

    LaunchedEffect(otpChallenge?.sentAtMillis) {
        val challenge = otpChallenge ?: return@LaunchedEffect
        while (true) {
            val remainingMs = (OTP_EXPIRY_MILLIS - (System.currentTimeMillis() - challenge.sentAtMillis)).coerceAtLeast(0L)
            expirySecondsLeft = (remainingMs / 1000L).toInt()
            if (remainingMs <= 0L) break
            delay(1000L)
        }
    }

    fun launchOtpSend(isResend: Boolean) {
        focusManager.clearFocus()
        errorMessage = null
        statusSuccessMessage = null
        val act = activity
        if (act == null) {
            errorMessage = "Unable to start SMS OTP verification without an active screen."
            return
        }
        val normalized = normalizeIndianPhoneToE164(mobileInput)
        if (normalized == null) {
            errorMessage = "Incorrect mobile number. Enter a valid 10-digit Indian mobile number."
            return
        }
        if (selectedPortal == LoginPortal.OWNER && !isAdminMobile(normalized)) {
            errorMessage = "Incorrect Admin mobile number. Admin OTP login is restricted to $ADMIN_MOBILE_LOCAL."
            return
        }

        AuthSessionPrefs.setSelectedPortal(context, selectedPortal)
        AuthSessionPrefs.setRememberMe(context, rememberMe)
        AuthSessionPrefs.setSavedMobileHint(context, mobileInput)
        AuthSessionPrefs.setSignUpIntent(context, isSignUpMode && selectedPortal == LoginPortal.CUSTOMER)

        isSendingOtp = true
        sendPhoneOtp(
            activity = act,
            rawMobile = mobileInput,
            resendToken = if (isResend) otpChallenge?.resendToken else null,
            scope = scope,
            onCodeSent = { challenge ->
                isSendingOtp = false
                otpChallenge = challenge
                otpCode = ""
                resendSecondsLeft = RESEND_COOLDOWN_SECONDS
                expirySecondsLeft = (OTP_EXPIRY_MILLIS / 1000L).toInt()
                statusSuccessMessage = "OTP ready for ${challenge.phoneE164} (valid 5 min). Use the SMS code — or your Firebase test code if configured."
            },
            onAutoVerified = {
                isSendingOtp = false
                onAuthSuccess(selectedPortal)
            },
            onError = { msg ->
                isSendingOtp = false
                errorMessage = msg
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(WaterBlueDark, WaterBlue, MaterialTheme.colorScheme.background)
                )
            )
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_water_hero),
                        contentDescription = "Mahi Water Filter Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MAHI WATER FILTER",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Admin • Staff • Customer Login",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Card(
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusSuccessMessage?.let { okMsg ->
                            Surface(
                                color = PaidEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PaidEmerald)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(okMsg, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        errorMessage?.let { errMsg ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("auth_error_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = errMsg,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (errMsg.contains("17006", ignoreCase = true) ||
                                        errMsg.contains("reCAPTCHA", ignoreCase = true) ||
                                        errMsg.contains("OTP", ignoreCase = true)
                                    ) {
                                        Text(
                                            text = "Tip: Tap \"Sign In with Google\" right below for instant login (${MahiRepository.BOOTSTRAPPED_ADMIN_EMAIL} for Admin).",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Choose Portal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        // 3 Separate Login Portals: Admin, Staff, Customer (always fits single row)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            LoginPortal.entries.forEachIndexed { index, portal ->
                                val shortLabel = when (portal) {
                                    LoginPortal.OWNER -> "Admin"
                                    LoginPortal.DELIVERY_BOY -> "Staff"
                                    LoginPortal.CUSTOMER -> "Customer"
                                }
                                SegmentedButton(
                                    selected = selectedPortal == portal,
                                    onClick = {
                                        focusManager.clearFocus()
                                        selectedPortal = portal
                                        if (portal != LoginPortal.CUSTOMER) isSignUpMode = false
                                        if (portal != LoginPortal.OWNER && mobileInput == ADMIN_MOBILE_LOCAL) {
                                            mobileInput = AuthSessionPrefs.getSavedMobileHint(context)
                                                .takeUnless { it == ADMIN_MOBILE_LOCAL } ?: ""
                                        }
                                        otpChallenge = null
                                        otpCode = ""
                                        resendSecondsLeft = 0
                                        errorMessage = null
                                        statusSuccessMessage = null
                                        AuthSessionPrefs.setSelectedPortal(context, portal)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = LoginPortal.entries.size),
                                    modifier = Modifier.testTag("portal_chip_${portal.roleKey.lowercase()}")
                                ) {
                                    Text(shortLabel, maxLines = 1)
                                }
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (selectedPortal == LoginPortal.OWNER) {
                                    "${selectedPortal.title}: Tap Google (${MahiRepository.BOOTSTRAPPED_ADMIN_EMAIL}) or use Mobile OTP ($ADMIN_MOBILE_LOCAL)."
                                } else {
                                    "${selectedPortal.title}: ${selectedPortal.subtitle}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }

                        if (selectedPortal == LoginPortal.CUSTOMER) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = !isSignUpMode,
                                    onClick = {
                                        isSignUpMode = false
                                        errorMessage = null
                                        AuthSessionPrefs.setSignUpIntent(context, false)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    modifier = Modifier.testTag("auth_mode_signin")
                                ) { Text("Existing Customer") }
                                SegmentedButton(
                                    selected = isSignUpMode,
                                    onClick = {
                                        isSignUpMode = true
                                        errorMessage = null
                                        AuthSessionPrefs.setSignUpIntent(context, true)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    modifier = Modifier.testTag("auth_mode_signup")
                                ) { Text("New Sign Up") }
                            }
                        }

                        val googleCtaLabel = when {
                            selectedPortal == LoginPortal.CUSTOMER && isSignUpMode -> "Sign Up with Google"
                            else -> "Sign In with Google (${selectedPortal.title.replace(" Login", "")})"
                        }

                        GoogleSignInButton(
                            onAuthSuccess = { onAuthSuccess(selectedPortal) },
                            onAuthError = { errorMessage = it },
                            onAuthCancelled = {
                                errorMessage = "Google Sign-In was closed or no Google account was selected. Select your Google account or use Mobile SMS OTP below."
                            },
                            label = googleCtaLabel,
                            containerColor = MaterialTheme.colorScheme.primary,
                            tag = "primary_sign_in_button",
                            onBeforeLaunch = {
                                focusManager.clearFocus()
                                errorMessage = null
                                statusSuccessMessage = null
                                AuthSessionPrefs.setSelectedPortal(context, selectedPortal)
                                AuthSessionPrefs.setRememberMe(context, rememberMe)
                                AuthSessionPrefs.setSignUpIntent(
                                    context,
                                    isSignUpMode && selectedPortal == LoginPortal.CUSTOMER
                                )
                            }
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f))
                            Text(
                                "  OR MOBILE SMS OTP  ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f))
                        }

                        OutlinedTextField(
                            value = mobileInput,
                            onValueChange = { raw ->
                                val filtered = formatIndianMobileInput(raw)
                                mobileInput = filtered
                                if (otpChallenge != null) {
                                    otpChallenge = null
                                    otpCode = ""
                                }
                                errorMessage = null
                            },
                            enabled = !isSendingOtp && !isVerifyingOtp,
                            label = {
                                Text(
                                    when (selectedPortal) {
                                        LoginPortal.OWNER -> "Admin Mobile ($ADMIN_MOBILE_LOCAL)"
                                        LoginPortal.DELIVERY_BOY -> "Staff Mobile Number"
                                        LoginPortal.CUSTOMER -> "Customer Mobile Number"
                                    }
                                )
                            },
                            placeholder = { Text("10-digit mobile (e.g. 9860982535)") },
                            prefix = { Text("+91 ", fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_mobile_input")
                        )

                        if (selectedPortal == LoginPortal.OWNER && !isAdminMobile(mobileInput)) {
                            AssistChip(
                                onClick = {
                                    focusManager.clearFocus()
                                    mobileInput = ADMIN_MOBILE_LOCAL
                                    errorMessage = null
                                },
                                label = { Text("Fill Admin Mobile: $ADMIN_MOBILE_LOCAL") },
                                leadingIcon = {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("fill_admin_mobile_chip")
                            )
                        }

                        val ctaColor = when (selectedPortal) {
                            LoginPortal.OWNER -> WaterBlue
                            LoginPortal.DELIVERY_BOY -> AquaCyan
                            LoginPortal.CUSTOMER -> PaidEmerald
                        }

                        val activeChallenge = otpChallenge
                        if (activeChallenge == null) {
                            Button(
                                onClick = { launchOtpSend(isResend = false) },
                                enabled = !isSendingOtp && mobileInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ctaColor,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_otp_button")
                            ) {
                                if (isSendingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sending SMS OTP...")
                                } else {
                                    Icon(Icons.Default.Sms, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Send SMS OTP")
                                }
                            }
                        } else {
                            val mins = expirySecondsLeft / 60
                            val secs = expirySecondsLeft % 60
                            val timerText = String.format("%02d:%02d", mins, secs)
                            val expiredNow = expirySecondsLeft <= 0

                            Surface(
                                color = if (expiredNow) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    PendingAmber.copy(alpha = 0.14f)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (expiredNow) {
                                            "OTP expired (5 min limit). Tap Resend OTP."
                                        } else {
                                            "OTP sent to ${activeChallenge.phoneE164}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (expiredNow) "00:00" else "Expires $timerText",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (expiredNow) MaterialTheme.colorScheme.error else WaterBlue
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { raw ->
                                    otpCode = raw.filter { it.isDigit() }.take(6)
                                    errorMessage = null
                                },
                                enabled = !isVerifyingOtp && !isSendingOtp,
                                label = { Text("Enter 6-Digit SMS OTP *") },
                                placeholder = { Text("6-digit verification code") },
                                visualTransformation = if (otpVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { otpVisible = !otpVisible },
                                        modifier = Modifier.testTag("toggle_otp_visibility_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (otpVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (otpVisible) "Hide OTP" else "Show OTP"
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
                            )

                            if (expiredNow) {
                                Button(
                                    onClick = { launchOtpSend(isResend = true) },
                                    enabled = !isSendingOtp && !isVerifyingOtp,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("resend_expired_otp_button")
                                ) {
                                    if (isSendingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onError,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Resending OTP...")
                                    } else {
                                        Icon(Icons.Default.Sms, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("OTP Expired — Tap to Resend OTP")
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        focusManager.clearFocus()
                                        errorMessage = null
                                        statusSuccessMessage = null
                                        isVerifyingOtp = true
                                        scope.launch {
                                            val res = verifyPhoneOtpCode(activeChallenge, otpCode)
                                            isVerifyingOtp = false
                                            res.fold(
                                                onSuccess = {
                                                    AuthSessionPrefs.setSelectedPortal(context, selectedPortal)
                                                    AuthSessionPrefs.setRememberMe(context, rememberMe)
                                                    AuthSessionPrefs.setSavedMobileHint(context, mobileInput)
                                                    onAuthSuccess(selectedPortal)
                                                },
                                                onFailure = { e ->
                                                    errorMessage = e.localizedMessage ?: "Invalid or expired OTP."
                                                }
                                            )
                                        }
                                    },
                                    enabled = !isVerifyingOtp && !isSendingOtp && otpCode.length == 6,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ctaColor,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verify_otp_button")
                                ) {
                                    if (isVerifyingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Verifying OTP...")
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Verify OTP & Sign In")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { launchOtpSend(isResend = true) },
                                    enabled = resendSecondsLeft == 0 && !isSendingOtp && !isVerifyingOtp,
                                    modifier = Modifier.weight(1f).height(46.dp).testTag("resend_otp_button")
                                ) {
                                    Text(
                                        if (resendSecondsLeft > 0) "Resend (${resendSecondsLeft}s)"
                                        else "Resend OTP"
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        otpChallenge = null
                                        otpCode = ""
                                        resendSecondsLeft = 0
                                        errorMessage = null
                                        statusSuccessMessage = null
                                    },
                                    enabled = !isSendingOtp && !isVerifyingOtp,
                                    modifier = Modifier.height(46.dp).testTag("change_mobile_button")
                                ) {
                                    Text("Change Number")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = rememberMe,
                                    onCheckedChange = { checked ->
                                        rememberMe = checked
                                        AuthSessionPrefs.setRememberMe(context, checked)
                                    },
                                    modifier = Modifier.testTag("remember_me_checkbox")
                                )
                                Text("Remember Me", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(
                                onClick = { showForgotDialog = true },
                                modifier = Modifier.testTag("forgot_password_btn")
                            ) {
                                Text("Account Help?")
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenPublicBooking,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("public_booking_btn")
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("New Customer Booking (No Login)")
                        }
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        var resetEmail by remember { mutableStateOf(AuthSessionPrefs.getSavedEmailHint(context)) }
        var resetFeedback by remember { mutableStateOf<String?>(null) }
        var sending by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LockReset, contentDescription = null, tint = WaterBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("OTP & Account Recovery")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "You can always log back in anytime with a fresh 6-digit SMS OTP sent to your registered mobile number (Admin: $ADMIN_MOBILE_LOCAL). For Google accounts, use email reset or Google Account Recovery below.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text("Registered Email (for Google/Email)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("forgot_email_input")
                    )
                    resetFeedback?.let { fbMsg ->
                        Text(fbMsg, style = MaterialTheme.typography.bodySmall, color = WaterBlue)
                    }
                    OutlinedButton(
                        onClick = { openGoogleAccountRecovery(context) },
                        modifier = Modifier.fillMaxWidth().testTag("google_recovery_btn")
                    ) {
                        Text("Open Google Account Recovery")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !sending && resetEmail.isNotBlank(),
                    onClick = {
                        sending = true
                        scope.launch {
                            val res = sendRecoveryPasswordResetEmail(resetEmail)
                            sending = false
                            res.fold(
                                onSuccess = { msg ->
                                    statusSuccessMessage = msg
                                    showForgotDialog = false
                                },
                                onFailure = { e ->
                                    resetFeedback = e.localizedMessage ?: "Failed to send password reset email."
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("send_reset_email_btn")
                ) { Text(if (sending) "Sending..." else "Send Reset Email") }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun WorkspaceOnboardingScreen(
    userEmail: String,
    userPhone: String = "",
    userName: String,
    intendedPortal: LoginPortal?,
    publicBusinesses: List<Business>,
    isBusy: Boolean,
    statusMessage: String?,
    onSetupOwner: () -> Unit,
    onJoinDeliveryBoy: (String) -> Unit,
    onRegisterCustomer: (businessId: String, name: String, mobile: String, address: String, area: String) -> Unit,
    onSwitchPortal: (LoginPortal?) -> Unit,
    onOpenWebsitePreview: () -> Unit,
    onSignOut: () -> Unit
) {
    val userContact = userPhone.ifBlank { userEmail }.ifBlank { "Verified Account" }
    var selectedMode by remember(intendedPortal) {
        mutableStateOf(
            when (intendedPortal) {
                LoginPortal.DELIVERY_BOY -> "DELIVERY"
                LoginPortal.CUSTOMER -> "CUSTOMER"
                else -> "CHOOSE"
            }
        )
    }
    var selectedBusinessId by remember(publicBusinesses) {
        mutableStateOf(publicBusinesses.firstOrNull()?.id ?: MahiRepository.DEFAULT_BUSINESS_ID)
    }
    var custName by remember { mutableStateOf(if (userName == userPhone) "" else userName) }
    var custMobile by remember { mutableStateOf(extractTenDigitMobile(userPhone)) }
    var custAddress by remember { mutableStateOf("") }
    var custArea by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 580.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Welcome, $userName", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(userContact, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onSignOut, modifier = Modifier.testTag("onboarding_signout_btn")) {
                    Text("Sign Out")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (statusMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (isBusy) {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            when (selectedMode) {
                "CHOOSE" -> {
                    if (intendedPortal == LoginPortal.OWNER || intendedPortal == null) {
                        RoleOptionCard(
                            icon = Icons.Default.AdminPanelSettings,
                            title = "Admin / Owner Workspace",
                            subtitle = "Authorized Admin mobile $ADMIN_MOBILE_LOCAL or Owner Google account only.",
                            accent = WaterBlue,
                            buttonText = "Verify & Open Admin Dashboard",
                            testTag = "role_owner_button",
                            onClick = onSetupOwner
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    RoleOptionCard(
                        icon = Icons.Default.DeliveryDining,
                        title = "Staff / Delivery Boy Portal",
                        subtitle = "Connect your mobile number or email added by Admin to access assigned routes.",
                        accent = AquaCyan,
                        buttonText = "Connect Staff Account",
                        testTag = "role_delivery_button",
                        onClick = { selectedMode = "DELIVERY" }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    RoleOptionCard(
                        icon = Icons.Default.Person,
                        title = "Customer Portal Sign Up",
                        subtitle = "Link or create your personal Mahi Water Filter customer account.",
                        accent = PaidEmerald,
                        buttonText = "Register / Open Customer Portal",
                        testTag = "role_customer_button",
                        onClick = { selectedMode = "CUSTOMER" }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onOpenWebsitePreview,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_website_onboarding")
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Visit MAHI WATER FILTER Website")
                    }
                }

                "DELIVERY" -> {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Staff / Delivery Boy Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "Your verified contact ($userContact) must match an Active Staff profile added by Admin in Staff Settings.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = selectedBusinessId,
                                onValueChange = { selectedBusinessId = it },
                                label = { Text("Business ID") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onSwitchPortal(null)
                                        selectedMode = "CHOOSE"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Switch Role") }
                                Button(
                                    onClick = { onJoinDeliveryBoy(selectedBusinessId.trim()) },
                                    modifier = Modifier.weight(1f).testTag("connect_staff_btn")
                                ) { Text("Sign In Staff") }
                            }
                        }
                    }
                }

                "CUSTOMER" -> {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Customer Account Sign Up / Link", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "If your mobile/email ($userContact) is already linked to a Customer record, your past deliveries and bills will load automatically.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(value = selectedBusinessId, onValueChange = { selectedBusinessId = it }, label = { Text("Business ID") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = custName, onValueChange = { custName = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = custMobile, onValueChange = { custMobile = it }, label = { Text("Mobile / WhatsApp *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = custAddress, onValueChange = { custAddress = it }, label = { Text("Complete Address *") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = custArea, onValueChange = { custArea = it }, label = { Text("Area / Locality") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onSwitchPortal(null)
                                        selectedMode = "CHOOSE"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Switch Role") }
                                Button(
                                    onClick = { onRegisterCustomer(selectedBusinessId.trim(), custName, custMobile, custAddress, custArea) },
                                    enabled = custName.isNotBlank() && custMobile.isNotBlank() && custAddress.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("register_customer_btn")
                                ) { Text("Open Portal") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    buttonText: String,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag(testTag)
            ) {
                Text(buttonText)
            }
        }
    }
}
