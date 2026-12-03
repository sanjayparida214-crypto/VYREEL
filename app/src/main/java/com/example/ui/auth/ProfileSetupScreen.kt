package com.example.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.ui.VyroViewModel
import com.example.ui.components.VyroAvatar
import com.example.ui.theme.VyroBrushes
import com.example.ui.theme.VyroSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ProfileSetupScreen(
    viewModel: VyroViewModel,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val defaultName = viewModel.currentUserDisplayName.orEmpty().ifBlank { "VYREEL Creator" }
    val defaultHandle = remember(defaultName) {
        MediaUtils.sanitizeUsername(defaultName).ifBlank { "vyreel_${viewModel.currentUserId.take(6).lowercase()}" }
    }

    var fullName by remember { mutableStateOf(defaultName) }
    var username by remember { mutableStateOf(defaultHandle) }
    var bio by remember { mutableStateOf("") }
    var birthYearText by remember { mutableStateOf("2000") }
    var privateAccount by remember { mutableStateOf(false) }
    var acceptedPolicies by remember { mutableStateOf(true) }
    var avatarData by remember { mutableStateOf<String?>(null) }

    var checkingUsername by remember { mutableStateOf(false) }
    var usernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                avatarData = MediaUtils.compressUriToDataUri(context, uri, maxDimension = 256)
            }
        }
    }

    LaunchedEffect(username) {
        val clean = MediaUtils.sanitizeUsername(username)
        if (!MediaUtils.isValidUsername(clean)) {
            usernameAvailable = false
            checkingUsername = false
            return@LaunchedEffect
        }
        checkingUsername = true
        delay(350)
        val result = viewModel.checkUsernameAvailability(clean)
        usernameAvailable = result.getOrDefault(false)
        checkingUsername = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Set up your VYREEL profile",
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = onSignOut) {
                    Text("Sign out")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Choose your unique @handle, confirm your age (13+), and personalize your space.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )

            val verifiedIdentityLabel = remember(viewModel.currentUserPhone, viewModel.currentUserEmail) {
                when {
                    !viewModel.currentUserPhone.isNullOrBlank() -> "Verified mobile: ${viewModel.currentUserPhone}"
                    !viewModel.currentUserEmail.isNullOrBlank() -> "Verified Google: ${viewModel.currentUserEmail}"
                    else -> null
                }
            }
            if (verifiedIdentityLabel != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = "Verified account",
                            tint = VyroSuccess,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = verifiedIdentityLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Avatar picker
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clickable {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("setup_avatar_picker"),
                contentAlignment = Alignment.BottomEnd,
            ) {
                VyroAvatar(
                    avatarData = avatarData.orEmpty(),
                    name = fullName,
                    size = 96.dp,
                    showRing = true,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(VyroBrushes.primaryGradient)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddAPhoto,
                        contentDescription = "Choose profile photo",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it.take(80) },
                label = { Text("Full name") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_fullname_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = MediaUtils.sanitizeUsername(it) },
                label = { Text("Unique username") },
                prefix = { Text("@") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                trailingIcon = {
                    when {
                        checkingUsername -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        usernameAvailable == true -> Icon(Icons.Filled.CheckCircle, contentDescription = "Available", tint = VyroSuccess)
                        usernameAvailable == false -> Icon(Icons.Filled.Error, contentDescription = "Unavailable", tint = MaterialTheme.colorScheme.error)
                    }
                },
                supportingText = {
                    val msg = when {
                        username.length < 3 -> "At least 3 characters (a-z, 0-9, _)"
                        checkingUsername -> "Checking availability..."
                        usernameAvailable == true -> "@$username is available!"
                        else -> "@$username is unavailable or invalid"
                    }
                    Text(msg)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_username_input"),
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(220) },
                label = { Text("Bio (optional)") },
                placeholder = { Text("Creator, photographer, dreamer...") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_bio_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = birthYearText,
                onValueChange = { birthYearText = it.filter { ch -> ch.isDigit() }.take(4) },
                label = { Text("Birth year (13+ age verification)") },
                placeholder = { Text("e.g. 1999") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_birth_year_input"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private account", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Approve follow requests before people follow you",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = privateAccount,
                        onCheckedChange = { privateAccount = it },
                        modifier = Modifier.testTag("setup_private_switch"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = acceptedPolicies,
                    onCheckedChange = { acceptedPolicies = it },
                    modifier = Modifier.testTag("setup_tos_checkbox"),
                )
                Text(
                    text = "I confirm I am at least 13 years old and accept the VYREEL Terms of Service & Privacy Policy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            val birthYear = birthYearText.toIntOrNull() ?: 0
            val canSubmit = !submitting &&
                fullName.isNotBlank() &&
                usernameAvailable == true &&
                acceptedPolicies &&
                birthYear in 1900..2013

            Button(
                onClick = {
                    errorMessage = null
                    if (birthYear !in 1900..2013) {
                        errorMessage = "You must be at least 13 years old (birth year 2013 or earlier)."
                        return@Button
                    }
                    submitting = true
                    viewModel.completeProfileSetup(
                        username = username,
                        fullName = fullName,
                        bio = bio,
                        avatarData = avatarData,
                        privateAccount = privateAccount,
                        birthYear = birthYear,
                        onSuccess = { submitting = false },
                        onError = { msg ->
                            submitting = false
                            errorMessage = msg
                        },
                    )
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("setup_complete_button"),
            ) {
                if (submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Creating profile...")
                } else {
                    Text("Enter VYREEL", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
