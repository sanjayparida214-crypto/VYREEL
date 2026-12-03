package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

@Composable
fun LinkPhoneNumberDialog(
    onLinked: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    var selectedCountry by remember { mutableStateOf(SupportedCountryCodes.INDIA) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var isOtpStep by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var isLinking by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var countdownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(countdownSec) {
        if (countdownSec > 0) {
            delay(1000L)
            countdownSec -= 1
        }
    }

    val requestOtp: (Boolean) -> Unit = { isResend ->
        errorMessage = null
        PhoneAuthHelper.validateAndFormatE164(selectedCountry, phoneInput).fold(
            onFailure = { err ->
                errorMessage = err.message ?: "Enter a valid mobile number."
            },
            onSuccess = { e164 ->
                isSending = true
                PhoneAuthHelper.sendOtp(
                    context = context,
                    e164PhoneNumber = e164,
                    resendToken = if (isResend) resendToken else null,
                    onAutoVerified = { credential ->
                        isSending = false
                        isLinking = true
                        PhoneAuthHelper.linkPhoneCredential(
                            credential = credential,
                            onSuccess = {
                                isLinking = false
                                onLinked()
                            },
                            onError = { msg ->
                                isLinking = false
                                errorMessage = msg
                            },
                        )
                    },
                    onCodeSent = { verId, token ->
                        isSending = false
                        verificationId = verId
                        resendToken = token
                        otpCode = ""
                        countdownSec = 60
                        isOtpStep = true
                    },
                    onError = { msg ->
                        isSending = false
                        errorMessage = msg
                    },
                )
            },
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isSending && !isLinking) onDismiss() },
        title = {
            Text(if (isOtpStep) "Verify Mobile Number" else "Link Mobile Number")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isOtpStep) {
                        "Enter the 6-digit SMS OTP sent to ${PhoneAuthHelper.formatDisplayPhone(selectedCountry, phoneInput)}."
                    } else {
                        "Link a verified mobile number to sign in with either Google or SMS OTP without creating duplicate accounts."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (!isOtpStep) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            label = { Text("Mobile") },
                            singleLine = true,
                            enabled = !isSending,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("link_phone_input"),
                        )
                    }
                } else {
                    OtpDigitBoxes(
                        otpValue = otpCode,
                        onOtpChange = { digits ->
                            otpCode = digits
                            if (errorMessage != null) errorMessage = null
                        },
                        enabled = !isLinking,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                isOtpStep = false
                                errorMessage = null
                            },
                            enabled = !isLinking && !isSending,
                        ) {
                            Text("Edit number")
                        }
                        TextButton(
                            onClick = { requestOtp(true) },
                            enabled = countdownSec == 0 && !isSending && !isLinking,
                        ) {
                            Text(
                                if (countdownSec > 0) "Resend in ${countdownSec}s" else "Resend OTP"
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isOtpStep) {
                Button(
                    onClick = { requestOtp(false) },
                    enabled = !isSending && phoneInput.length >= selectedCountry.minDigits,
                    modifier = Modifier.testTag("link_phone_send_otp_button"),
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sending...")
                    } else {
                        Text("Send OTP")
                    }
                }
            } else {
                Button(
                    onClick = {
                        val verId = verificationId
                        if (verId.isNullOrBlank()) {
                            errorMessage = "Session expired. Request a new OTP."
                        } else {
                            errorMessage = null
                            isLinking = true
                            PhoneAuthHelper.linkPhoneWithOtpCode(
                                verificationId = verId,
                                smsCode = otpCode,
                                onSuccess = {
                                    isLinking = false
                                    onLinked()
                                },
                                onError = { msg ->
                                    isLinking = false
                                    errorMessage = msg
                                },
                            )
                        }
                    },
                    enabled = !isLinking && otpCode.length == 6,
                    modifier = Modifier.testTag("link_phone_verify_button"),
                ) {
                    if (isLinking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying...")
                    } else {
                        Text("Verify & Link")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSending && !isLinking,
            ) {
                Text("Cancel")
            }
        },
    )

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
}
