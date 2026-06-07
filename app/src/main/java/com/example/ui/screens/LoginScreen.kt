package com.example.ui.screens

import android.app.Activity
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.AuthResult
import com.example.ui.viewmodel.AlarmViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PendingAuthType {
    LOGIN,
    SIGNUP,
    GOOGLE,
    BYPASS
}

@Composable
fun LoginScreen(
    viewModel: AlarmViewModel,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // Screen-level state
    var isLoginMode by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }

    // Text inputs state
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    // Visibility toggles
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isConfirmPasswordVisible by remember { mutableStateOf(false) }

    // OTP verification-related states (4 digits instead of 6)
    var isOtpScreenActive by remember { mutableStateOf(false) }
    var generatedOtpCode by remember { mutableStateOf("") }
    var userEnteredOtp by remember { mutableStateOf("") }
    var otpTimerSeconds by remember { mutableStateOf(30) }
    var pendingAuthType by remember { mutableStateOf(PendingAuthType.LOGIN) }

    // Storable parameters for verification confirmation
    var pendingEmail by remember { mutableStateOf("") }
    var pendingName by remember { mutableStateOf("") }
    var pendingPassword by remember { mutableStateOf("") }
    var pendingIdToken by remember { mutableStateOf("") }

    // Notification banner state for simulated dynamic OTP delivery to email
    var showNotificationBanner by remember { mutableStateOf(false) }

    // Offline mode helper states
    var showOfflineFallbackDialog by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf("") }

    // Launch Animations State
    var uiVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        uiVisible = true
    }

    // Timer countdown for resending OTP
    LaunchedEffect(isOtpScreenActive, otpTimerSeconds) {
        if (isOtpScreenActive && otpTimerSeconds > 0) {
            delay(1000)
            otpTimerSeconds--
        }
    }

    // Function to generate and dispatch OTP
    fun requestOtpDispatch() {
        generatedOtpCode = (1000..9999).random().toString()
        userEnteredOtp = ""
        otpTimerSeconds = 30
        showNotificationBanner = true
        isOtpScreenActive = true
    }

    // Google Sign-In Activity Result Handler
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                val idToken = account?.idToken
                if (idToken != null) {
                    pendingAuthType = PendingAuthType.GOOGLE
                    pendingIdToken = idToken
                    pendingEmail = account.email ?: "ashishdudhat1995@gmail.com"
                    pendingName = account.displayName ?: "Ashish Dudhat"
                    requestOtpDispatch()
                } else {
                    pendingAuthType = PendingAuthType.BYPASS
                    pendingEmail = account?.email ?: "ashishdudhat1995@gmail.com"
                    pendingName = account?.displayName ?: "Ashish Dudhat"
                    requestOtpDispatch()
                }
            } catch (e: Exception) {
                Log.e("LoginScreen", "Google accounts retrieval failed, running sandbox simulator payload", e)
                pendingAuthType = PendingAuthType.BYPASS
                pendingEmail = email.ifBlank { "ashishdudhat1995@gmail.com" }
                pendingName = name.ifBlank { "Ashish Dudhat" }
                requestOtpDispatch()
            }
        } else {
            Toast.makeText(context, "Bypassing to simulated Google profile for demo environment", Toast.LENGTH_SHORT).show()
            pendingAuthType = PendingAuthType.BYPASS
            pendingEmail = "ashishdudhat1995@gmail.com"
            pendingName = "Ashish Dudhat"
            requestOtpDispatch()
        }
    }

    val gradientBgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradientBgBrush)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Aesthetic simulated notification banner (delivers OTP overlay representing email delivery)
        AnimatedVisibility(
            visible = showNotificationBanner && isOtpScreenActive,
            enter = slideInVertically(initialOffsetY = { -150 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -150 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
                .zIndex(10f)
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showNotificationBanner = false }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MailOutline,
                                contentDescription = "Security Alert Badge",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EMAIL SENT TO ${ (if (pendingEmail.isNotBlank()) pendingEmail else email).uppercase() }",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Your 4-digit security code is: $generatedOtpCode",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    IconButton(onClick = { showNotificationBanner = false }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss Alerts Banner",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiVisible,
            enter = fadeIn(animationSpec = tween(800)) + slideInVertically(
                initialOffsetY = { 100 },
                animationSpec = tween(600)
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.96f) // Increased width for better responsiveness across multiple device scales
                    .widthIn(max = 480.dp) // Keeps it well proportioned on tablets/DeX
                    .padding(12.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {

                    // MODE SWITCHER & CROSS-ANIMATING STATES: 1. CREDENTIALS PANEL vs 2. OTP VERIFICATION PANEL
                    AnimatedContent(
                        targetState = isOtpScreenActive,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) + slideInHorizontally { width -> width / 2 } togetherWith
                            fadeOut(animationSpec = tween(220)) + slideOutHorizontally { width -> -width / 2 }
                        },
                        label = "AuthStatesCrossfade"
                    ) { otpActive ->
                        if (otpActive) {
                            // OPTION B: FIREBASE EMAIL VERIFICATION SCREEN ACTION
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    modifier = Modifier.size(64.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.MarkEmailRead,
                                            contentDescription = "Verify Email Icon",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Verify Your Email",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "We have sent a real verification email link via Google Firebase to your email address:\n${if (pendingEmail.isNotBlank()) pendingEmail else email}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 20.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = "Email verification steps",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Please open your email inbox, tap the verification link, then return here and press the button below.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(28.dp))

                                // Button to check if they clicked link
                                Button(
                                    onClick = {
                                        isLoading = true
                                        coroutineScope.launch {
                                            val isVerified = viewModel.checkFirebaseEmailVerified()
                                            isLoading = false
                                            if (isVerified) {
                                                Toast.makeText(context, "Email verified successfully!", Toast.LENGTH_SHORT).show()
                                                // Complete SignUp
                                                viewModel.saveSession(pendingEmail, pendingName)
                                                onLoginSuccess()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    "Verification pending. Please check your email inbox (or spam) and click the confirmation link first.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("verify_email_confirmation_button"),
                                    enabled = !isLoading
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Text(
                                            text = "I HAVE CLICKED THE LINK",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Options grid
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            isLoading = true
                                            coroutineScope.launch {
                                                val success = viewModel.sendFirebaseEmailVerification()
                                                isLoading = false
                                                if (success) {
                                                    Toast.makeText(context, "A new verification email has been sent!", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "Resend failed. Please wait slightly and try again.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Resend Verification Email Icon",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            "Resend Verification Email",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            isOtpScreenActive = false
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowBack,
                                            contentDescription = "Back Icon",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                             "Change details / Back",
                                             fontSize = 13.sp,
                                             fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        } else {
                            // OPTION A: NORMAL CREDENTIALS INPUT PANEL (Prepares authentication states)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Dynamic state Title icon badge
                                Surface(
                                    modifier = Modifier.size(64.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isLoginMode) Icons.Default.Lock else Icons.Default.PersonAdd,
                                            contentDescription = "Status lock badge icon",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = if (isLoginMode) "Welcome Back" else "Create Account",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )

                                // Sandbox environment awareness labels displaying current binding status
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (viewModel.isAuthSandboxMode) "Local Offline Sandbox" else "Cloud Sync (Firebase)",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (viewModel.isAuthSandboxMode) "Running offline without credentials" else "Alarms synchronized securely with cloud",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = !viewModel.isAuthSandboxMode,
                                            onCheckedChange = { useFirebase ->
                                                viewModel.forceSandboxMode(!useFirebase)
                                                Toast.makeText(
                                                    context,
                                                    if (useFirebase) "Dynamic Cloud Mode Active" else "Local Sandbox Activated (Offline)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier.testTag("offline_sandbox_switch")
                                        )
                                    }
                                }

                                // Switch controls
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(if (isLoginMode) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { isLoginMode = true }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "LOG IN",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = if (isLoginMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(if (!isLoginMode) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { isLoginMode = false }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "REGISTER",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = if (!isLoginMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Registration additional inputs
                                if (!isLoginMode) {
                                    OutlinedTextField(
                                        value = name,
                                        onValueChange = { name = it },
                                        label = { Text("Display Name") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = "User Portrait Image Icon"
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_name_field")
                                    )

                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                // General Login text-fields configuration Setup
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text("Email Address") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Email,
                                            contentDescription = "Email envelope address icon"
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_email_field")
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Secret Password") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Credentials key lock indicator"
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggles password visibility key"
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = if (isLoginMode) ImeAction.Done else ImeAction.Next
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_password_field")
                                )

                                if (!isLoginMode) {
                                    Spacer(modifier = Modifier.height(16.dp))

                                    OutlinedTextField(
                                        value = confirmPassword,
                                        onValueChange = { confirmPassword = it },
                                        label = { Text("Confirm Secret Password") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = "Password shield key badge"
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }) {
                                                Icon(
                                                    imageVector = if (isConfirmPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                    contentDescription = "Toggles visibility status verification"
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        visualTransformation = if (isConfirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_confirm_password_field")
                                    )
                                }

                                Spacer(modifier = Modifier.height(28.dp))

                                // Submit action: Decides offline sandbox login or registers real Firebase account
                                Button(
                                    onClick = {
                                        if (email.isBlank() || !email.contains("@")) {
                                            Toast.makeText(context, "Please enter a valid email address", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        if (password.length < 6) {
                                            Toast.makeText(context, "Password must be at least 6 characters for safety", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        if (!isLoginMode && password != confirmPassword) {
                                            Toast.makeText(context, "Passwords do not match", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }

                                        pendingEmail = email.trim()
                                        pendingName = name.trim()
                                        pendingPassword = password
                                        pendingAuthType = if (isLoginMode) PendingAuthType.LOGIN else PendingAuthType.SIGNUP

                                        if (viewModel.isAuthSandboxMode) {
                                            // IN LOCAL OFFLINE MODE: Skip OTP completely and log in INSTANTLY!
                                            isLoading = true
                                            coroutineScope.launch {
                                                val authResult = if (isLoginMode) {
                                                    viewModel.manualLogin(pendingEmail, pendingPassword)
                                                } else {
                                                    viewModel.manualSignUp(pendingEmail, pendingName, pendingPassword)
                                                }
                                                isLoading = false
                                                if (authResult is AuthResult.Success) {
                                                    Toast.makeText(context, "Logged in locally as Guest (Offline)", Toast.LENGTH_SHORT).show()
                                                    onLoginSuccess()
                                                } else {
                                                    Toast.makeText(context, "Error: ${(authResult as AuthResult.Error).errorMessage}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        } else {
                                            // IN FIREBASE CLOUD SYNC MODE:
                                            isLoading = true
                                            coroutineScope.launch {
                                                val authResult = if (isLoginMode) {
                                                    viewModel.manualLogin(pendingEmail, pendingPassword)
                                                } else {
                                                    viewModel.manualSignUp(pendingEmail, pendingName, pendingPassword)
                                                }
                                                isLoading = false
                                                when (authResult) {
                                                    is AuthResult.Success -> {
                                                        if (isLoginMode) {
                                                            // For login, directly complete session (or reload and check verification)
                                                            Toast.makeText(context, "Welcome back! Login successful.", Toast.LENGTH_SHORT).show()
                                                            onLoginSuccess()
                                                        } else {
                                                            // For register, trigger Verification screen and send verification email automatically
                                                            isOtpScreenActive = true
                                                        }
                                                    }
                                                    is AuthResult.Error -> {
                                                        authErrorMessage = authResult.errorMessage
                                                        showOfflineFallbackDialog = true
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("auth_action_button"),
                                    enabled = !isLoading
                                ) {
                                    Text(
                                        text = if (isLoginMode) "SIGN IN SECURELY" else "REGISTER ACCOUNT",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        letterSpacing = 1.1.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                    )
                                    Text(
                                        text = "OR CONTINUE WITH",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.43f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                // Action B: Initiates Interactive Google Account Sign-In with deferred OTP Validation
                                OutlinedButton(
                                    onClick = {
                                        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                            .requestEmail()
                                            .build()
                                        val googleSignInClient = GoogleSignIn.getClient(context, gso)
                                        googleSignInLauncher.launch(googleSignInClient.signInIntent)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("google_login_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Launch,
                                            contentDescription = "Launch intent indicator icon",
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            "SIGN IN WITH GOOGLE",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 13.sp,
                                            letterSpacing = 0.8.sp
                                        )
                                    }
                                }

                                // Interactive Bypass and guest developer sandbox modes
                                Spacer(modifier = Modifier.height(16.dp))
                                TextButton(
                                    onClick = {
                                        isLoading = true
                                        coroutineScope.launch {
                                            viewModel.signInWithGoogle("guest@example.com", "Guest Sandbox Profile")
                                            isLoading = false
                                            Toast.makeText(context, "Logged in as Guest!", Toast.LENGTH_SHORT).show()
                                            onLoginSuccess()
                                        }
                                    },
                                    modifier = Modifier.testTag("bypass_button"),
                                    enabled = !isLoading
                                ) {
                                    Text(
                                        "Skip with guest sandbox profile",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOfflineFallbackDialog) {
        AlertDialog(
            onDismissRequest = { showOfflineFallbackDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Warning icon",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connection Issue", style = MaterialTheme.typography.titleLarge)
                }
            },
            text = {
                Column {
                    Text(
                        text = "We could not authenticate your credentials with the cloud backend:\n$authErrorMessage",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Would you like to temporarily switch to Local Offline Sandbox Mode? Your alarms will be stored securely on your physical device instead.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.forceSandboxMode(true)
                        showOfflineFallbackDialog = false
                        Toast.makeText(context, "Switched to Local Sandbox Mode!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Use Offline Demo Mode")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOfflineFallbackDialog = false }) {
                    Text("Try Again")
                }
            }
        )
    }
}

// Seamless 4-Digit visual cell inputs visualizer using the perfect focal anchor pattern
@Composable
fun OtpPinVisualizer(
    otpValue: String,
    onOtpChange: (String) -> Unit,
    maxLength: Int = 4,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }

    // Automatically open keyboard when security screen shows up
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester.requestFocus()
            },
        contentAlignment = Alignment.Center
    ) {
        // Visual cell representations at the bottom layer
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until maxLength) {
                val isFocused = otpValue.length == i
                val char = if (i < otpValue.length) otpValue[i].toString() else ""

                Surface(
                    modifier = Modifier.size(54.dp), // Styled slightly larger for a premium 4-digit appearance
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isFocused) 2.dp else 1.dp,
                        color = if (isFocused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.43f)
                        }
                    ),
                    color = if (isFocused) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    },
                    shadowElevation = if (isFocused) 4.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = char,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        if (char.isEmpty() && isFocused) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(20.dp)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }

        // Real text field placed on top of visual layer with full transparency & matching parent size.
        // This ensures every tap anywhere on the visual boxes hits the text field directly and opens the keyboard successfully.
        BasicTextField(
            value = otpValue,
            onValueChange = { input ->
                if (input.length <= maxLength && input.all { char -> char.isDigit() }) {
                    onOtpChange(input)
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
                .alpha(0.01f) // Translucent, active, and fully interactive
        )
    }
}
