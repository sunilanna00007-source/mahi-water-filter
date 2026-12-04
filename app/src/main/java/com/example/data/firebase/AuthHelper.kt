package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.util.Patterns
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.model.UserRole
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

const val ADMIN_MOBILE_LOCAL = "9860982535"
const val ADMIN_MOBILE_E164 = "+919860982535"
const val OTP_EXPIRY_MILLIS = 5 * 60 * 1000L
const val RESEND_COOLDOWN_SECONDS = 30

fun extractTenDigitMobile(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        digits.length == 10 -> digits
        digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
        digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
        digits.length > 10 -> digits.takeLast(10)
        else -> digits
    }
}

fun normalizeIndianPhoneToE164(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("+") && !trimmed.startsWith("+91")) {
        val digits = trimmed.filter { it.isDigit() }
        return if (digits.length in 10..15) "+$digits" else null
    }
    val tenDigit = extractTenDigitMobile(trimmed)
    return if (tenDigit.length == 10 && tenDigit.first() in '6'..'9') {
        "+91$tenDigit"
    } else {
        null
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun formatIndianMobileInput(raw: String): String {
    val digitsOnly = raw.filter { it.isDigit() }
    return when {
        digitsOnly.length >= 12 && digitsOnly.startsWith("91") -> digitsOnly.drop(2).take(10)
        digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.drop(1).take(10)
        else -> digitsOnly.take(10)
    }
}

fun isAdminMobile(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    return normalizeIndianPhoneToE164(raw) == ADMIN_MOBILE_E164
}

fun isBootstrappedAdminAccount(email: String?, phone: String?): Boolean {
    if (isAdminMobile(phone)) return true
    val cleanEmail = email?.trim().orEmpty()
    return cleanEmail.equals(MahiRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
}

fun isOtpExpired(sentAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
    return sentAtMillis <= 0L || (nowMillis - sentAtMillis) > OTP_EXPIRY_MILLIS
}

data class PhoneOtpChallenge(
    val phoneE164: String,
    val verificationId: String,
    val resendToken: PhoneAuthProvider.ForceResendingToken?,
    val sentAtMillis: Long
)

enum class LoginPortal(val roleKey: String, val title: String, val subtitle: String) {
    OWNER(
        roleKey = UserRole.OWNER.name,
        title = "Admin Login",
        subtitle = "Full business control, staff permissions, bills, reports & settings"
    ),
    DELIVERY_BOY(
        roleKey = UserRole.DELIVERY_BOY.name,
        title = "Staff Login",
        subtitle = "Delivery routes, jar returns & collections permitted by Admin"
    ),
    CUSTOMER(
        roleKey = UserRole.CUSTOMER.name,
        title = "Customer Login",
        subtitle = "Your jar deliveries, pending bills, payments & new orders only"
    );

    companion object {
        fun fromRoleKey(roleKey: String?): LoginPortal? =
            entries.firstOrNull { it.roleKey == roleKey }

        fun fromRole(role: UserRole): LoginPortal = when (role) {
            UserRole.OWNER -> OWNER
            UserRole.DELIVERY_BOY -> DELIVERY_BOY
            UserRole.CUSTOMER -> CUSTOMER
        }
    }
}

object AuthSessionPrefs {
    private const val PREFS_NAME = "mahi_auth_prefs"
    private const val KEY_REMEMBER_ME = "remember_me"
    private const val KEY_SELECTED_PORTAL = "selected_portal"
    private const val KEY_SAVED_EMAIL_HINT = "saved_email_hint"
    private const val KEY_SAVED_MOBILE_HINT = "saved_mobile_hint"
    private const val KEY_IS_SIGN_UP_INTENT = "is_sign_up_intent"

    @Volatile
    var coldLaunchHandled: Boolean = false

    @Volatile
    var pendingAuthGateError: String? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isRememberMeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REMEMBER_ME, true)

    fun setRememberMe(context: Context, enabled: Boolean) {
        prefs(context).edit().apply {
            putBoolean(KEY_REMEMBER_ME, enabled)
            if (!enabled) {
                remove(KEY_SAVED_EMAIL_HINT)
                remove(KEY_SAVED_MOBILE_HINT)
            }
            apply()
        }
    }

    fun getSelectedPortal(context: Context): LoginPortal? =
        LoginPortal.fromRoleKey(prefs(context).getString(KEY_SELECTED_PORTAL, null))

    fun setSelectedPortal(context: Context, portal: LoginPortal?) {
        prefs(context).edit().apply {
            if (portal == null) remove(KEY_SELECTED_PORTAL) else putString(KEY_SELECTED_PORTAL, portal.roleKey)
            apply()
        }
    }

    fun getSavedEmailHint(context: Context): String =
        prefs(context).getString(KEY_SAVED_EMAIL_HINT, "").orEmpty()

    fun setSavedEmailHint(context: Context, email: String) {
        if (!isRememberMeEnabled(context)) return
        prefs(context).edit().putString(KEY_SAVED_EMAIL_HINT, email.trim()).apply()
    }

    fun getSavedMobileHint(context: Context): String =
        prefs(context).getString(KEY_SAVED_MOBILE_HINT, "").orEmpty()

    fun setSavedMobileHint(context: Context, mobile: String) {
        if (!isRememberMeEnabled(context)) return
        prefs(context).edit().putString(KEY_SAVED_MOBILE_HINT, mobile.trim()).apply()
    }

    fun isSignUpIntent(context: Context): Boolean =
        prefs(context).getBoolean(KEY_IS_SIGN_UP_INTENT, false)

    fun setSignUpIntent(context: Context, isSignUp: Boolean) {
        prefs(context).edit().putBoolean(KEY_IS_SIGN_UP_INTENT, isSignUp).apply()
    }

    fun consumePendingAuthGateError(): String? {
        val msg = pendingAuthGateError
        pendingAuthGateError = null
        return msg
    }
}

fun mapAuthErrorMessage(throwable: Throwable): String {
    val root = generateSequence(throwable) { it.cause }.lastOrNull() ?: throwable
    return when (throwable) {
        is FirebaseNetworkException ->
            "Internet connection problem. Please check your Wi-Fi or mobile data and try again."
        is FirebaseTooManyRequestsException ->
            "Too many OTP attempts from this device. Please wait a few minutes and try again."
        is FirebaseAuthMissingActivityForRecaptchaException ->
            "Verification check needs an active screen context. Please reopen the app and try again."
        is FirebaseAuthInvalidCredentialsException -> when (throwable.errorCode) {
            "ERROR_INVALID_VERIFICATION_CODE" ->
                "Invalid 6-digit OTP. Please check the SMS code and try again."
            "ERROR_INVALID_PHONE_NUMBER" ->
                "Incorrect mobile number format. Enter a valid 10-digit Indian mobile number."
            "ERROR_SESSION_EXPIRED" ->
                "OTP expired after 5 minutes. Please tap Resend OTP to receive a new SMS code."
            else ->
                "Invalid OTP or credentials. Please check and try again."
        }
        is FirebaseAuthInvalidUserException ->
            "Account not found or disabled by Admin. Please check your mobile/email or contact Admin."
        is FirebaseAuthUserCollisionException ->
            "Account already exists for this credential. Please use Sign In instead."
        is FirebaseAuthRecentLoginRequiredException ->
            "Session expired. Please sign in again to continue."
        is FirebaseAuthException -> when (throwable.errorCode) {
            "ERROR_INVALID_VERIFICATION_CODE" ->
                "Invalid 6-digit OTP. Please check the SMS code and try again."
            "ERROR_SESSION_EXPIRED" ->
                "OTP expired after 5 minutes. Please tap Resend OTP to receive a new SMS code."
            "ERROR_INVALID_PHONE_NUMBER" ->
                "Incorrect mobile number. Enter a valid 10-digit mobile number."
            "ERROR_TOO_MANY_REQUESTS", "ERROR_QUOTA_EXCEEDED" ->
                "SMS OTP limit reached temporarily. Please wait a few minutes and try again."
            "ERROR_MISSING_CLIENT_IDENTIFIER" ->
                "App verification could not complete. Ensure Google Play Services and SHA-1/SHA-256 are configured in Firebase."
            "ERROR_USER_DISABLED" ->
                "Account disabled by Admin. Please contact the Mahi Water Filter owner."
            "ERROR_USER_NOT_FOUND" ->
                "Account not found. Please verify your registered mobile number or sign up."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                "Invalid credentials or OTP."
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "Internet connection problem. Please try again."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                formatOperationNotAllowedMessage(throwable.message)
            "ERROR_APP_NOT_AUTHORIZED" ->
                "App signature or package verification failed for Phone Auth. Check SHA-1/SHA-256 in Firebase Console or use Sign In with Google above."
            else -> when {
                throwable.message?.contains("17006", ignoreCase = true) == true ||
                    throwable.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
                    throwable.message?.contains("not allowed", ignoreCase = true) == true ->
                    formatOperationNotAllowedMessage(throwable.message)
                throwable.message?.contains("recaptcha", ignoreCase = true) == true ||
                    throwable.message?.contains("play_integrity", ignoreCase = true) == true ->
                    "App verification (reCAPTCHA / Play Integrity) failed. Ensure Google Play Services and Phone Auth are enabled in Firebase Console, or use Sign In with Google above."
                else -> throwable.localizedMessage ?: "Authentication failed (${throwable.errorCode})."
            }
        }
        is NoCredentialException ->
            "No Google account found on this device. Add a Google account in Android Settings or use Mobile SMS OTP below."
        is GetCredentialException ->
            "Unable to complete Google Sign In on this device. Use Mobile SMS OTP below or ensure Google Play Services is active."
        else -> when {
            root is UnknownHostException || root is SocketTimeoutException ->
                "Internet connection problem. Please check your network and try again."
            throwable.message?.contains("17006", ignoreCase = true) == true ||
                throwable.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
                throwable.message?.contains("not allowed", ignoreCase = true) == true ->
                formatOperationNotAllowedMessage(throwable.message)
            throwable.message?.contains("recaptcha", ignoreCase = true) == true ->
                "App verification (reCAPTCHA / Play Integrity) failed. Ensure Google Play Services and Phone Auth are enabled in Firebase Console, or use Sign In with Google above."
            throwable.message?.contains("expired", ignoreCase = true) == true ->
                throwable.message ?: "OTP expired after 5 minutes."
            throwable.message?.contains("disabled", ignoreCase = true) == true ->
                throwable.message ?: "Account disabled by Admin."
            throwable.message?.contains("not found", ignoreCase = true) == true ||
                throwable.message?.contains("not registered", ignoreCase = true) == true ->
                throwable.message ?: "Mobile number is not registered."
            else -> throwable.localizedMessage ?: "Sign in failed. Please try again."
        }
    }
}

private fun formatOperationNotAllowedMessage(rawMessage: String?): String {
    val clean = rawMessage?.trim().orEmpty()
    return when {
        clean.contains("region", ignoreCase = true) ->
            "India (+91) is disabled in Firebase SMS Region Policy (Error 17006). In Firebase Console (gen-lang-client-0377576332), open Authentication > Settings > SMS region policy, allow India (+91) and Save — or use Sign In with Google below."
        clean.isNotBlank() ->
            "SMS OTP blocked by Firebase (Error 17006): $clean. Check Firebase Console (gen-lang-client-0377576332) > Authentication > Settings > SMS region policy allows India (+91), or use Sign In with Google below."
        else ->
            "SMS OTP blocked by Firebase (Error 17006). Check Firebase Console (gen-lang-client-0377576332) > Authentication > Settings > SMS region policy allows India (+91), or use Sign In with Google below."
    }
}

fun isLikelyEmulator(): Boolean {
    return (android.os.Build.FINGERPRINT.startsWith("generic") ||
        android.os.Build.FINGERPRINT.startsWith("unknown") ||
        android.os.Build.MODEL.contains("google_sdk") ||
        android.os.Build.MODEL.contains("Emulator") ||
        android.os.Build.MODEL.contains("Android SDK built for x86") ||
        android.os.Build.MANUFACTURER.contains("Genymotion") ||
        (android.os.Build.BRAND.startsWith("generic") && android.os.Build.DEVICE.startsWith("generic")) ||
        "google_sdk" == android.os.Build.PRODUCT ||
        android.os.Build.HARDWARE.contains("goldfish") ||
        android.os.Build.HARDWARE.contains("ranchu"))
}

internal fun isVerificationFlowFallbackEligible(
    errorCode: String?,
    message: String?,
    isMissingActivity: Boolean = false
): Boolean {
    if (errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
        errorCode == "ERROR_INVALID_PHONE_NUMBER" ||
        errorCode == "ERROR_TOO_MANY_REQUESTS" ||
        errorCode == "ERROR_QUOTA_EXCEEDED" ||
        errorCode == "ERROR_USER_DISABLED"
    ) {
        return false
    }
    val msg = message.orEmpty()
    if (msg.contains("17006", ignoreCase = true) ||
        msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)
    ) {
        return false
    }
    return isMissingActivity ||
        errorCode == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
        errorCode == "ERROR_APP_NOT_AUTHORIZED" ||
        msg.contains("recaptcha", ignoreCase = true) ||
        msg.contains("play_integrity", ignoreCase = true) ||
        msg.contains("integrity", ignoreCase = true) ||
        msg.contains("siteKey", ignoreCase = true)
}

internal fun isVerificationFlowFallbackEligible(e: FirebaseException): Boolean {
    val code = (e as? FirebaseAuthException)?.errorCode
    return isVerificationFlowFallbackEligible(
        errorCode = code,
        message = e.message,
        isMissingActivity = e is FirebaseAuthMissingActivityForRecaptchaException
    )
}

fun sendPhoneOtp(
    activity: Activity,
    rawMobile: String,
    resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    scope: CoroutineScope,
    onCodeSent: (PhoneOtpChallenge) -> Unit,
    onAutoVerified: () -> Unit,
    onError: (String) -> Unit
) {
    val e164 = normalizeIndianPhoneToE164(rawMobile)
    if (e164 == null) {
        onError("Incorrect mobile number. Please enter a valid 10-digit Indian mobile number.")
        return
    }

    fun launchVerification(forceRecaptchaFallback: Boolean, allowRetryFallback: Boolean) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                scope.launch {
                    try {
                        Firebase.auth.signInWithCredential(credential).await()
                        onAutoVerified()
                    } catch (e: Exception) {
                        onError(mapAuthErrorMessage(e))
                    }
                }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                if (allowRetryFallback && isVerificationFlowFallbackEligible(e)) {
                    Log.w("PhoneAuth", "Primary verification failed for $e164; retrying via standard reCAPTCHA fallback", e)
                    launchVerification(forceRecaptchaFallback = true, allowRetryFallback = false)
                    return
                }
                Log.w("PhoneAuth", "OTP verification failed for $e164", e)
                onError(mapAuthErrorMessage(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(
                    PhoneOtpChallenge(
                        phoneE164 = e164,
                        verificationId = verificationId,
                        resendToken = token,
                        sentAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }

        try {
            val auth = Firebase.auth
            auth.useAppLanguage()
            runCatching {
                auth.firebaseAuthSettings.forceRecaptchaFlowForTesting(forceRecaptchaFallback)
            }
            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
            if (resendToken != null) {
                builder.setForceResendingToken(resendToken)
            }
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: Exception) {
            Log.e("PhoneAuth", "Failed to start verifyPhoneNumber for $e164", e)
            onError(mapAuthErrorMessage(e))
        }
    }

    // On emulators and debug builds, Play Integrity and unconfigured reCAPTCHA Enterprise fail with
    // `No Recaptcha Enterprise siteKey configured`; forcing standard reCAPTCHA flow avoids E/zzh.
    val preferRecaptchaFlow = isLikelyEmulator() || com.example.BuildConfig.DEBUG
    launchVerification(
        forceRecaptchaFallback = preferRecaptchaFlow,
        allowRetryFallback = !preferRecaptchaFlow
    )
}

suspend fun verifyPhoneOtpCode(
    challenge: PhoneOtpChallenge,
    rawOtpCode: String
): Result<Unit> {
    val cleanOtp = rawOtpCode.trim()
    if (cleanOtp.length != 6 || !cleanOtp.all { it.isDigit() }) {
        return Result.failure(IllegalArgumentException("Invalid OTP. Please enter the 6-digit numeric SMS code."))
    }
    if (isOtpExpired(challenge.sentAtMillis)) {
        return Result.failure(IllegalStateException("OTP expired after 5 minutes. Please tap Resend OTP to get a new SMS code."))
    }
    return try {
        val credential = PhoneAuthProvider.getCredential(challenge.verificationId, cleanOtp)
        Firebase.auth.signInWithCredential(credential).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
    }
}

suspend fun sendRecoveryPasswordResetEmail(email: String): Result<String> {
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
        return Result.failure(IllegalArgumentException("Please enter a valid registered email address."))
    }
    return try {
        Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
        Result.success("Password reset email sent successfully to $cleanEmail.")
    } catch (e: Exception) {
        Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
    }
}

fun openGoogleAccountRecovery(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://accounts.google.com/signin/recovery"))
        )
    }
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (!AuthSessionPrefs.isRememberMeEnabled(context)) {
        onUnauthenticated()
        return
    }
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Sign In with Google",
    containerColor: Color = MaterialTheme.colorScheme.primary,
    tag: String = "google_sign_in_button",
    onAuthCancelled: () -> Unit = {},
    onBeforeLaunch: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(32_000L)
            if (isLoading) {
                isLoading = false
                onAuthError("Google Sign-In timed out. Please try again or use Mobile SMS OTP.")
            }
        }
    }

    Button(
        onClick = {
            onBeforeLaunch()
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = {
                    isLoading = false
                    onAuthCancelled()
                }
            )
        },
        enabled = !isLoading,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag(tag)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = "Connecting Google...", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
        try {
            val activityContext = context.findActivity() ?: context
            val cred = withTimeout(25_000L) {
                credentialManager.getCredential(activityContext, request).credential
            }
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withTimeout(20_000L) {
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned during Sign In.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.w("Auth", "Google Sign-In timed out", e)
            onAuthError("Google Sign-In timed out. Ensure a Google account is active on this device or try again.")
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(mapAuthErrorMessage(e))
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    context: Context? = null,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                if (context != null) {
                    AuthSessionPrefs.setSelectedPortal(context, null)
                    AuthSessionPrefs.setSignUpIntent(context, false)
                }
                kotlinx.coroutines.withTimeoutOrNull(1500L) {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
