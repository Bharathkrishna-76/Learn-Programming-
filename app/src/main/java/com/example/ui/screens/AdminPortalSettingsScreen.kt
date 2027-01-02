package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.PortalConfig
import com.example.ui.theme.CoralSecondary
import kotlinx.coroutines.launch

@Composable
fun AdminPortalSettingsScreen(
    currentConfig: PortalConfig,
    onSaveConfig: suspend (
        greetingTitle: String,
        greetingMessage: String,
        showGreetingPopup: Boolean,
        termsTitle: String,
        termsContent: String,
        requireReacceptance: Boolean,
        maintenanceMode: Boolean,
        maintenanceMessage: String,
    ) -> Result<Unit>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    var greetingTitle by remember(currentConfig) { mutableStateOf(currentConfig.greetingTitle) }
    var greetingMessage by remember(currentConfig) { mutableStateOf(currentConfig.greetingMessage) }
    var showGreetingPopup by remember(currentConfig) { mutableStateOf(currentConfig.showGreetingPopup) }
    var termsTitle by remember(currentConfig) { mutableStateOf(currentConfig.termsTitle) }
    var termsContent by remember(currentConfig) { mutableStateOf(currentConfig.termsContent) }
    var requireReacceptance by remember { mutableStateOf(false) }
    var maintenanceMode by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMode) }
    var maintenanceMessage by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMessage) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("admin_portal_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Greeting & Terms",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Shown to students when opening CampusVault",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Opening Greeting Message",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedTextField(
                    value = greetingTitle,
                    onValueChange = { greetingTitle = it.take(80); errorMessage = null },
                    label = { Text("Greeting title") },
                    placeholder = { Text("e.g., Welcome to CampusVault") },
                    enabled = !isSaving,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_greeting_title_input"),
                )

                OutlinedTextField(
                    value = greetingMessage,
                    onValueChange = { greetingMessage = it.take(400); errorMessage = null },
                    label = { Text("Opening greeting message") },
                    placeholder = { Text("Message displayed on launch and home screen") },
                    enabled = !isSaving,
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_greeting_message_input"),
                )

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show greeting popup on launch",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Displays a welcome dialog with your greeting message whenever the app opens.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = showGreetingPopup,
                            onCheckedChange = { showGreetingPopup = it },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("admin_show_greeting_switch"),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Terms & Conditions (Current v${currentConfig.termsVersion})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedTextField(
                    value = termsTitle,
                    onValueChange = { termsTitle = it.take(100); errorMessage = null },
                    label = { Text("Terms title") },
                    enabled = !isSaving,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_terms_title_input"),
                )

                OutlinedTextField(
                    value = termsContent,
                    onValueChange = { termsContent = it.take(5000); errorMessage = null },
                    label = { Text("Terms & Conditions body") },
                    enabled = !isSaving,
                    minLines = 6,
                    maxLines = 14,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_terms_content_input"),
                )

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Require students to re-accept Terms",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Increments Terms version so all students see and accept the updated terms on next open.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = requireReacceptance,
                            onCheckedChange = { requireReacceptance = it },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("admin_bump_terms_switch"),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "App Maintenance & Terminate (All Versions)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (maintenanceMode) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Terminate / Maintenance Mode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (maintenanceMode) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                text = "Immediately blocks all student app versions with an animated maintenance screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (maintenanceMode) {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Switch(
                            checked = maintenanceMode,
                            onCheckedChange = { maintenanceMode = it },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("admin_maintenance_switch"),
                        )
                    }
                }

                OutlinedTextField(
                    value = maintenanceMessage,
                    onValueChange = { maintenanceMessage = it.take(500); errorMessage = null },
                    label = { Text("Maintenance message for students") },
                    placeholder = { Text(PortalConfig.DEFAULT_MAINTENANCE_MESSAGE) },
                    enabled = !isSaving,
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_maintenance_message_input"),
                )

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Button(
                    onClick = {
                        if (greetingTitle.isBlank() || greetingMessage.isBlank() ||
                            termsTitle.isBlank() || termsContent.isBlank()
                        ) {
                            errorMessage = "Greeting title, message, Terms title, and Terms content cannot be empty."
                            return@Button
                        }
                        isSaving = true
                        errorMessage = null
                        scope.launch {
                            val result = onSaveConfig(
                                greetingTitle,
                                greetingMessage,
                                showGreetingPopup,
                                termsTitle,
                                termsContent,
                                requireReacceptance,
                                maintenanceMode,
                                maintenanceMessage.ifBlank { PortalConfig.DEFAULT_MAINTENANCE_MESSAGE },
                            )
                            isSaving = false
                            result.onSuccess { onBack() }
                                .onFailure { e ->
                                    errorMessage = e.localizedMessage ?: "Failed to save portal customization."
                                }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("admin_save_portal_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Saving…")
                    } else {
                        Text(
                            text = "Save Greeting & Terms",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
