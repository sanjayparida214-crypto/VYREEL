package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.theme.VyroBrushes
import com.example.ui.theme.VyroCyanGlow
import com.example.ui.theme.VyroElectricBlue
import com.example.ui.theme.VyroMagenta
import com.example.ui.theme.VyroViolet
import com.example.ui.theme.VyroVioletBright
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

private enum class AuthStep {
    OPTIONS,
    PHONE_INPUT,
    OTP_VERIFY,
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var currentStep by remember { mutableStateOf(AuthStep.OPTIONS) }
    var isSigningInGoogle by remember { mutableStateOf(false) }
    var isSendingOtp by remember { mutableStateOf(false) }
    var isVerifyingOtp by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showPolicyDialog by remember { mutableStateOf<String?>(null) }

    // Phone Auth State (Default: India +91)
    var selectedCountry by remember { mutableStateOf(SupportedCountryCodes.INDIA) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var verifiedTargetE164 by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var resendCountdownSec by remember { mutableIntStateOf(0) }

    // Navigate back cleanly between auth steps
    BackHandler(enabled = currentStep != AuthStep.OPTIONS) {
        errorMessage = null
        infoMessage = null
        currentStep = when (currentStep) {
            AuthStep.OTP_VERIFY -> AuthStep.PHONE_INPUT
            AuthStep.PHONE_INPUT -> AuthStep.OPTIONS
            AuthStep.OPTIONS -> AuthStep.OPTIONS
        }
    }

    // Countdown timer for Resend OTP
    LaunchedEffect(resendCountdownSec) {
        if (resendCountdownSec > 0) {
            delay(1000L)
            resendCountdownSec -= 1
        }
    }

    // Attempt silent returning Google One-Tap sign-in only on initial OPTIONS step
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(1800)
        if (currentStep == AuthStep.OPTIONS && !isSigningInGoogle && !isSendingOtp && !isVerifyingOtp) {
            val credentialManager = CredentialManager.create(context)
            GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val startPhoneVerification: (Boolean) -> Unit = { isResend ->
        errorMessage = null
        infoMessage = null
        val formattedResult = PhoneAuthHelper.validateAndFormatE164(selectedCountry, phoneInput)
        formattedResult.fold(
            onFailure = { err ->
                errorMessage = err.message ?: "Please enter a valid mobile number."
            },
            onSuccess = { e164 ->
                verifiedTargetE164 = e164
                isSendingOtp = true
                PhoneAuthHelper.sendOtp(
                    context = context,
                    e164PhoneNumber = e164,
                    resendToken = if (isResend) resendToken else null,
                    onAutoVerified = { credential ->
                        isSendingOtp = false
                        isVerifyingOtp = true
                        infoMessage = "Verification detected automatically. Signing you in..."
                        PhoneAuthHelper.signInWithPhoneCredential(
                            credential = credential,
                            onSuccess = {
                                isVerifyingOtp = false
                                onAuthSuccess()
                            },
                            onError = { msg ->
                                isVerifyingOtp = false
                                errorMessage = msg
                            },
                        )
                    },
                    onCodeSent = { verId, token ->
                        isSendingOtp = false
                        verificationId = verId
                        resendToken = token
                        otpCode = ""
                        resendCountdownSec = 60
                        infoMessage = if (isResend) "A new 6-digit OTP has been sent via SMS." else null
                        currentStep = AuthStep.OTP_VERIFY
                    },
                    onError = { msg ->
                        isSendingOtp = false
                        errorMessage = msg
                    },
                )
            },
        )
    }

    val verifyEnteredOtp: () -> Unit = {
        val verId = verificationId
        if (verId.isNullOrBlank()) {
            errorMessage = "Verification session expired. Please request a new OTP."
        } else {
            errorMessage = null
            infoMessage = null
            isVerifyingOtp = true
            PhoneAuthHelper.signInWithOtpCode(
                verificationId = verId,
                smsCode = otpCode,
                onSuccess = {
                    isVerifyingOtp = false
                    onAuthSuccess()
                },
                onError = { msg ->
                    isVerifyingOtp = false
                    errorMessage = msg
                },
            )
        }
    }

    val cardBg = if (isDark) Color(0xD9171428) else Color(0xF5FFFFFF)
    val cardBorder = if (isDark) Color(0x557C3AED) else Color(0x337C3AED)
    val subtitleColor = if (isDark) Color(0xFFD6CEFF) else VyroViolet
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (isDark) {
            Image(
                painter = painterResource(id = R.drawable.img_vyro_welcome_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x44090811),
                                Color(0xB3090811),
                                Color(0xF7090811),
                            )
                        )
                    ),
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_vyro_welcome_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.14f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFF6F2FF),
                                Color(0xFFFBFAFF),
                                Color(0xFFF3EEFF),
                            )
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Brand Emblem & Wordmark
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(if (currentStep == AuthStep.OPTIONS) 88.dp else 64.dp)
                        .clip(RoundedCornerShape(if (currentStep == AuthStep.OPTIONS) 24.dp else 18.dp))
                        .border(1.5.dp, VyroBrushes.primaryGradient, RoundedCornerShape(if (currentStep == AuthStep.OPTIONS) 24.dp else 18.dp)),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_vyreel_icon),
                        contentDescription = stringResource(R.string.cd_vyro_logo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "VYREEL",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (currentStep == AuthStep.OPTIONS) 38.sp else 30.sp,
                        letterSpacing = 5.sp,
                        brush = VyroBrushes.primaryGradient,
                    ),
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.titleMedium,
                    color = subtitleColor,
                    letterSpacing = 1.2.sp,
                )

                if (currentStep == AuthStep.OPTIONS) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.brand_message),
                        style = MaterialTheme.typography.bodyLarge,
                        color = secondaryTextColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            if (currentStep == AuthStep.OPTIONS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HighlightPill(
                        icon = Icons.Filled.AutoAwesome,
                        label = "Stories",
                        tint = VyroMagenta,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                    HighlightPill(
                        icon = Icons.Filled.PlayCircle,
                        label = "Reels",
                        tint = VyroCyanGlow,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                    HighlightPill(
                        icon = Icons.Filled.Explore,
                        label = "Explore",
                        tint = VyroVioletBright,
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Main Auth Card with smooth step transitions
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(26.dp),
                tonalElevation = if (isDark) 0.dp else 4.dp,
                shadowElevation = if (isDark) 0.dp else 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, cardBorder, RoundedCornerShape(26.dp)),
            ) {
                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        if (forward) {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { -it / 3 } + fadeOut())
                        } else {
                            (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { it / 3 } + fadeOut())
                        }
                    },
                    label = "auth_step_transition",
                ) { step ->
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (step) {
                            AuthStep.OPTIONS -> {
                                Text(
                                    text = "Welcome to VYREEL",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Sign in or create your account instantly with Google or your mobile number.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryTextColor,
                                    textAlign = TextAlign.Center,
                                )

                                Spacer(modifier = Modifier.height(20.dp))

                                AuthStatusBanner(errorMessage = errorMessage, infoMessage = infoMessage)

                                // OPTION 1: Official Google Sign-In Button
                                OutlinedButton(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        isSigningInGoogle = true
                                        val credentialManager = CredentialManager.create(context)
                                        GoogleAuthHelper.onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isSigningInGoogle = false
                                                onAuthSuccess()
                                            },
                                            onAuthError = { msg ->
                                                isSigningInGoogle = false
                                                errorMessage = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isSigningInGoogle = false
                                            },
                                        )
                                    },
                                    enabled = !isSigningInGoogle && !isSendingOtp,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF1F1F1F),
                                        disabledContainerColor = Color.White.copy(alpha = 0.65f),
                                        disabledContentColor = Color(0xFF5F6368),
                                    ),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isDark) Color(0x44FFFFFF) else Color(0xFFDADCE0),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("google_sign_in_button"),
                                ) {
                                    if (isSigningInGoogle) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = VyroElectricBlue,
                                            strokeWidth = 2.5.dp,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "Signing in with Google...",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_google_logo),
                                            contentDescription = stringResource(R.string.cd_google_logo),
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.sign_in_google),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                    Text(
                                        text = "OR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = secondaryTextColor,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // OPTION 2: Continue with Mobile Number (Gradient CTA)
                                Button(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        currentStep = AuthStep.PHONE_INPUT
                                    },
                                    enabled = !isSigningInGoogle && !isSendingOtp,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("mobile_sign_in_button")
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(VyroBrushes.primaryGradient),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.sign_in_mobile),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Terms of Service",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { showPolicyDialog = "terms" }
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                            .testTag("terms_link"),
                                    )
                                    Text("•", color = secondaryTextColor)
                                    Text(
                                        text = "Privacy Policy",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { showPolicyDialog = "privacy" }
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                            .testTag("privacy_link"),
                                    )
                                }
                            }

                            AuthStep.PHONE_INPUT -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            errorMessage = null
                                            infoMessage = null
                                            currentStep = AuthStep.OPTIONS
                                        },
                                        modifier = Modifier.testTag("phone_back_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.cd_back),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Mobile Number Login",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Text(
                                            text = "We will send a 6-digit SMS OTP via Firebase",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryTextColor,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                AuthStatusBanner(errorMessage = errorMessage, infoMessage = infoMessage)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    CountryCodeChip(
                                        selectedCountry = selectedCountry,
                                        onClick = { showCountryPicker = true },
                                    )

                                    OutlinedTextField(
                                        value = phoneInput,
                                        onValueChange = { raw ->
                                            phoneInput = raw.filter { it.isDigit() }.take(selectedCountry.maxDigits + 1)
                                            if (errorMessage != null) errorMessage = null
                                        },
                                        label = { Text("Mobile number") },
                                        placeholder = {
                                            Text(if (selectedCountry.iso == "IN") "98765 43210" else "Enter number")
                                        },
                                        singleLine = true,
                                        enabled = !isSendingOtp,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        shape = RoundedCornerShape(14.dp),
                                        supportingText = {
                                            Text("${phoneInput.length} / ${selectedCountry.maxDigits} digits (${selectedCountry.name})")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("phone_number_input"),
                                    )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Button(
                                    onClick = { startPhoneVerification(false) },
                                    enabled = !isSendingOtp && phoneInput.length >= selectedCountry.minDigits,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("send_otp_button")
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (!isSendingOtp && phoneInput.length >= selectedCountry.minDigits) {
                                                VyroBrushes.primaryGradient
                                            } else {
                                                Brush.linearGradient(
                                                    listOf(
                                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    )
                                                )
                                            }
                                        ),
                                ) {
                                    if (isSendingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Sending SMS OTP...",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Sms,
                                            contentDescription = null,
                                            tint = if (phoneInput.length >= selectedCountry.minDigits) Color.White else secondaryTextColor,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(R.string.send_otp),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (phoneInput.length >= selectedCountry.minDigits) Color.White else secondaryTextColor,
                                        )
                                    }
                                }
                            }

                            AuthStep.OTP_VERIFY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            errorMessage = null
                                            infoMessage = null
                                            currentStep = AuthStep.PHONE_INPUT
                                        },
                                        enabled = !isVerifyingOtp,
                                        modifier = Modifier.testTag("otp_back_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.cd_back),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Verify OTP",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Text(
                                            text = "Enter the 6-digit SMS code sent to ${PhoneAuthHelper.formatDisplayPhone(selectedCountry, phoneInput)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryTextColor,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                AuthStatusBanner(errorMessage = errorMessage, infoMessage = infoMessage)

                                OtpDigitBoxes(
                                    otpValue = otpCode,
                                    onOtpChange = { digits ->
                                        otpCode = digits
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    enabled = !isVerifyingOtp,
                                )

                                Spacer(modifier = Modifier.height(20.dp))

                                val canVerify = otpCode.length == 6 && !isVerifyingOtp && !isSendingOtp
                                Button(
                                    onClick = verifyEnteredOtp,
                                    enabled = canVerify,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("verify_otp_button")
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (canVerify) {
                                                VyroBrushes.primaryGradient
                                            } else {
                                                Brush.linearGradient(
                                                    listOf(
                                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    )
                                                )
                                            }
                                        ),
                                ) {
                                    if (isVerifyingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Verifying OTP...",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.verify_otp),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (canVerify) Color.White else secondaryTextColor,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = {
                                            errorMessage = null
                                            infoMessage = null
                                            currentStep = AuthStep.PHONE_INPUT
                                        },
                                        enabled = !isVerifyingOtp && !isSendingOtp,
                                    ) {
                                        Text("Change number")
                                    }

                                    TextButton(
                                        onClick = { startPhoneVerification(true) },
                                        enabled = resendCountdownSec == 0 && !isSendingOtp && !isVerifyingOtp,
                                        modifier = Modifier.testTag("resend_otp_button"),
                                    ) {
                                        Text(
                                            text = when {
                                                isSendingOtp -> "Resending..."
                                                resendCountdownSec > 0 -> "Resend OTP in ${resendCountdownSec}s"
                                                else -> stringResource(R.string.resend_otp)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Ages 13+ • Secured by Firebase Authentication",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showCountryPicker) {
        CountryCodePickerDialog(
            selectedCountry = selectedCountry,
            onSelect = { country ->
                selectedCountry = country
                phoneInput = phoneInput.take(country.maxDigits)
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false },
        )
    }

    if (showPolicyDialog != null) {
        val isTerms = showPolicyDialog == "terms"
        AlertDialog(
            onDismissRequest = { showPolicyDialog = null },
            title = { Text(if (isTerms) "VYREEL Terms of Service" else "VYREEL Privacy Policy") },
            text = {
                Text(
                    text = if (isTerms) {
                        "Welcome to VYREEL. By creating an account you confirm you are at least 13 years old and agree to follow VYREEL Community Guidelines: no spam, harassment, hate speech, non-consensual content, copyright infringement, or impersonation. Content violating safety policies may be removed by moderators."
                    } else {
                        "VYREEL isolates private account metadata (email, verified phone number, age verification, notification preferences, saved collections, and blocked lists) under owner-only Firestore security rules. Direct messages are restricted strictly to conversation participants. You can export your data or delete your account anytime in Settings."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPolicyDialog = null }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun AuthStatusBanner(
    errorMessage: String?,
    infoMessage: String?,
) {
    if (errorMessage != null) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
        ) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
                textAlign = TextAlign.Center,
            )
        }
    } else if (infoMessage != null) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
        ) {
            Text(
                text = infoMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(12.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HighlightPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (isDark) Color(0xAA171428) else Color(0xE6FFFFFF),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(
            1.dp,
            if (isDark) Color(0x33FFFFFF) else Color(0x227C3AED),
            RoundedCornerShape(14.dp),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
