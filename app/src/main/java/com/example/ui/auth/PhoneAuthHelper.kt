package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

data class CountryCode(
    val name: String,
    val iso: String,
    val flag: String,
    val dialCode: String,
    val minDigits: Int,
    val maxDigits: Int,
)

object SupportedCountryCodes {
    val INDIA = CountryCode(
        name = "India",
        iso = "IN",
        flag = "🇮🇳",
        dialCode = "+91",
        minDigits = 10,
        maxDigits = 10,
    )

    val all: List<CountryCode> = listOf(
        INDIA,
        CountryCode("United States", "US", "🇺🇸", "+1", 10, 10),
        CountryCode("United Kingdom", "GB", "🇬🇧", "+44", 10, 10),
        CountryCode("United Arab Emirates", "AE", "🇦🇪", "+971", 9, 9),
        CountryCode("Australia", "AU", "🇦🇺", "+61", 9, 9),
        CountryCode("Canada", "CA", "🇨🇦", "+1", 10, 10),
        CountryCode("Singapore", "SG", "🇸🇬", "+65", 8, 8),
        CountryCode("Germany", "DE", "🇩🇪", "+49", 10, 11),
        CountryCode("France", "FR", "🇫🇷", "+33", 9, 9),
        CountryCode("Japan", "JP", "🇯🇵", "+81", 10, 10),
        CountryCode("Brazil", "BR", "🇧🇷", "+55", 10, 11),
        CountryCode("Indonesia", "ID", "🇮🇩", "+62", 9, 12),
        CountryCode("Philippines", "PH", "🇵🇭", "+63", 10, 10),
        CountryCode("Malaysia", "MY", "🇲🇾", "+60", 9, 10),
        CountryCode("South Africa", "ZA", "🇿🇦", "+27", 9, 9),
        CountryCode("Nepal", "NP", "🇳🇵", "+977", 10, 10),
        CountryCode("Bangladesh", "BD", "🇧🇩", "+880", 10, 10),
        CountryCode("Sri Lanka", "LK", "🇱🇰", "+94", 9, 9),
    )
}

fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

object PhoneAuthHelper {
    private const val TAG = "PhoneAuth"

    fun validateAndFormatE164(country: CountryCode, rawInput: String): Result<String> {
        var digits = rawInput.filter { it.isDigit() }
        // Strip leading trunk '0' when users enter e.g. 09876543210
        if (digits.startsWith("0") && digits.length == country.maxDigits + 1) {
            digits = digits.drop(1)
        }
        if (digits.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter your mobile number."))
        }
        if (digits.length < country.minDigits || digits.length > country.maxDigits) {
            val expected = if (country.minDigits == country.maxDigits) {
                "${country.minDigits}-digit"
            } else {
                "${country.minDigits}–${country.maxDigits}-digit"
            }
            return Result.failure(
                IllegalArgumentException("Enter a valid $expected mobile number for ${country.name} (${country.dialCode}).")
            )
        }
        if (country.iso == "IN" && digits.first() !in '6'..'9') {
            return Result.failure(
                IllegalArgumentException("Indian mobile numbers must start with 6, 7, 8, or 9.")
            )
        }
        val e164 = "${country.dialCode}$digits"
        if (e164.length > 20) {
            return Result.failure(IllegalArgumentException("Mobile number format is invalid."))
        }
        return Result.success(e164)
    }

    fun formatDisplayPhone(country: CountryCode, rawInput: String): String {
        val digits = rawInput.filter { it.isDigit() }.let {
            if (it.startsWith("0") && it.length == country.maxDigits + 1) it.drop(1) else it
        }
        return if (digits.length == 10) {
            "${country.dialCode} ${digits.substring(0, 5)} ${digits.substring(5)}"
        } else {
            "${country.dialCode} $digits"
        }
    }

    fun sendOtp(
        context: Context,
        e164PhoneNumber: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onAutoVerified: (PhoneAuthCredential) -> Unit,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
        onError: (String) -> Unit,
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onError("Unable to launch phone verification from this screen. Please restart the app.")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d(TAG, "Phone verification completed automatically.")
                onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Phone verification failed: ${e.message}", e)
                onError(mapAuthException(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken,
            ) {
                Log.d(TAG, "SMS OTP sent successfully.")
                onCodeSent(verificationId, token)
            }
        }

        try {
            val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
                .setPhoneNumber(e164PhoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)

            if (resendToken != null) {
                builder.setForceResendingToken(resendToken)
            }

            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate Firebase Phone Auth", e)
            onError(mapAuthException(e))
        }
    }

    fun signInWithOtpCode(
        verificationId: String,
        smsCode: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val cleanCode = smsCode.filter { it.isDigit() }
        if (cleanCode.length != 6) {
            onError("Please enter the complete 6-digit OTP code.")
            return
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
        signInWithPhoneCredential(credential, onSuccess, onError)
    }

    fun signInWithPhoneCredential(
        credential: PhoneAuthCredential,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        Firebase.auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    onSuccess()
                } else {
                    val ex = task.exception
                    Log.e(TAG, "Firebase Phone signInWithCredential failed", ex)
                    onError(mapAuthException(ex))
                }
            }
    }

    fun linkPhoneWithOtpCode(
        verificationId: String,
        smsCode: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val cleanCode = smsCode.filter { it.isDigit() }
        if (cleanCode.length != 6) {
            onError("Please enter the complete 6-digit OTP code.")
            return
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
        linkPhoneCredential(credential, onSuccess, onError)
    }

    fun linkPhoneCredential(
        credential: PhoneAuthCredential,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val user = Firebase.auth.currentUser
        if (user == null) {
            onError("You must be signed in to link a mobile number.")
            return
        }
        user.linkWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    user.reload().addOnCompleteListener { onSuccess() }
                } else {
                    val ex = task.exception
                    Log.e(TAG, "Firebase Phone linkWithCredential failed", ex)
                    onError(mapAuthException(ex, isLinking = true))
                }
            }
    }

    fun currentProviderIds(): List<String> {
        val user = Firebase.auth.currentUser ?: return emptyList()
        return user.providerData
            .mapNotNull { it.providerId.takeIf { id -> id.isNotBlank() && id != "firebase" } }
            .distinct()
    }

    fun mapAuthException(e: Exception?, isLinking: Boolean = false): String {
        if (e == null) return "Authentication failed. Please try again."
        return when (e) {
            is FirebaseAuthUserCollisionException -> {
                if (isLinking) {
                    "This mobile number is already registered with another VYREEL account. Sign in with that account instead to avoid duplicates."
                } else {
                    "An account already exists with these credentials. Sign in with your original method and link your mobile number in Settings."
                }
            }
            is FirebaseTooManyRequestsException -> {
                "Too many SMS OTP requests from this device. Please wait a few minutes and try again."
            }
            is FirebaseAuthInvalidCredentialsException -> {
                when (e.errorCode) {
                    "ERROR_INVALID_VERIFICATION_CODE" -> "Incorrect OTP code. Please double-check the 6 digits and try again."
                    "ERROR_SESSION_EXPIRED" -> "This OTP has expired. Tap Resend OTP to receive a fresh code."
                    "ERROR_INVALID_PHONE_NUMBER" -> "Please enter a valid mobile number with the correct country code."
                    else -> e.localizedMessage ?: "Invalid verification details. Please check and try again."
                }
            }
            is FirebaseAuthException -> {
                when (e.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" ->
                        "Phone Sign-In is not enabled yet in Firebase Console. Enable Phone authentication under Authentication → Sign-in method."
                    "ERROR_PROVIDER_ALREADY_LINKED" ->
                        "A mobile number is already linked to your VYREEL account."
                    "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                        "This mobile number is already linked to another VYREEL account."
                    "ERROR_APP_NOT_AUTHORIZED" ->
                        "App verification failed. Add your Android SHA-1 and SHA-256 certificates in Firebase Console → Project Settings."
                    "ERROR_MISSING_CLIENT_IDENTIFIER" ->
                        "Play Integrity / reCAPTCHA verification could not complete on this device. Verify SHA-1/SHA-256 in Firebase Console."
                    "ERROR_INVALID_VERIFICATION_CODE" ->
                        "Incorrect OTP code. Please check the 6-digit SMS code and try again."
                    "ERROR_SESSION_EXPIRED" ->
                        "OTP expired. Tap Resend OTP for a new verification code."
                    else -> e.localizedMessage ?: "Phone verification failed. Please try again."
                }
            }
            else -> {
                val msg = e.localizedMessage.orEmpty()
                when {
                    msg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                        "SMS verification requires Firebase Phone Auth (Blaze plan or configured test phone numbers in Firebase Console)."
                    msg.contains("PLAY_INTEGRITY", ignoreCase = true) || msg.contains("SHA", ignoreCase = true) ->
                        "Device verification failed. Register your app's SHA-1 and SHA-256 fingerprints in Firebase Console."
                    msg.isNotBlank() -> msg
                    else -> "Verification failed. Please check your connection and try again."
                }
            }
        }
    }
}
