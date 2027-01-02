package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PortalConfig
import com.example.data.StudySubject
import com.example.data.SubjectCardItem
import com.example.data.UiState
import com.example.data.timeOfDayGreeting
import com.example.ui.components.CampusEmptyState
import com.example.ui.components.RoleBadge
import com.example.ui.components.SubjectCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CoralSecondary
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCobaltContainer

@Composable
fun SubjectsHomeScreen(
    displayName: String,
    isAdmin: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    subjectCardsState: UiState<List<SubjectCardItem>>,
    onSubjectClick: (StudySubject) -> Unit,
    onUploadClick: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    portalConfig: PortalConfig = PortalConfig(),
    onFeedbackClick: () -> Unit = {},
    onShareInviteClick: () -> Unit = {},
) {
    val firstName = displayName.trim().substringBefore(" ").ifBlank { "there" }
    val greetingPrefix = remember { timeOfDayGreeting() }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val columns = when {
            maxWidth < 300.dp || (maxWidth < 360.dp && fontScale >= 1.6f) -> 1
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .widthIn(max = 1080.dp)
                .fillMaxSize()
                .testTag("subjects_grid"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (isAdmin) 104.dp else 28.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$greetingPrefix, $firstName",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = onShareInviteClick,
                                modifier = Modifier.testTag("home_share_invite_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share and invite friends",
                                    tint = CobaltPrimary,
                                )
                            }
                            if (!isAdmin) {
                                IconButton(
                                    onClick = onFeedbackClick,
                                    modifier = Modifier.testTag("home_feedback_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forum,
                                        contentDescription = "Send feedback or report a bug",
                                        tint = CobaltPrimary,
                                    )
                                }
                            }
                            RoleBadge(isAdmin = isAdmin)
                        }
                        Text(
                            text = "Pick a subject",
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isAdmin && portalConfig.maintenanceMode) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AmberContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_maintenance_active_banner"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Engineering,
                                    contentDescription = "Maintenance active",
                                    tint = OnAmberContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Maintenance mode is ON — students on all versions are seeing the pause screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OnAmberContainer,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    if (portalConfig.greetingMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CobaltContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("opening_greeting_card"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WavingHand,
                                    contentDescription = null,
                                    tint = CobaltPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = portalConfig.greetingTitle.ifBlank { "Welcome" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = OnCobaltContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = portalConfig.greetingMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnCobaltContainer.copy(alpha = 0.88f),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search subjects",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.testTag("clear_home_search"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_search_input"),
                    )

                    Spacer(Modifier.height(2.dp))
                }
            }

            when (subjectCardsState) {
                is UiState.Loading -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                text = "Loading subjects…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is UiState.Error -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CampusEmptyState(
                            title = "Couldn't load subjects",
                            subtitle = subjectCardsState.message,
                            action = {
                                Button(onClick = onRetry) {
                                    Text(stringResource(R.string.retry))
                                }
                            },
                        )
                    }
                }
                is UiState.Success -> {
                    val cards = subjectCardsState.data
                    if (cards.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            CampusEmptyState(
                                title = "No matching subjects",
                                subtitle = "Try another keyword or clear your search to see all subject cards.",
                                action = {
                                    Button(onClick = { onSearchChange("") }) {
                                        Text("Clear search")
                                    }
                                },
                            )
                        }
                    } else {
                        items(cards, key = { it.subject.id }) { item ->
                            SubjectCard(
                                subject = item.subject,
                                documentCount = item.documentCount,
                                onClick = { onSubjectClick(item.subject) },
                            )
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            ExtendedFloatingActionButton(
                onClick = onUploadClick,
                containerColor = CoralSecondary,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Upload document",
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.upload_material),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("admin_upload_fab"),
            )
        }
    }
}
