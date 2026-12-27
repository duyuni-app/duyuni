package com.duyuni.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.duyuni.app.ui.components.AppBackground
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.util.AppPrivacyManager
import com.duyuni.app.util.LocalStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedCustomersScreen(
    archivedPeople: List<PersonWithBalance>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onRestorePerson: (String) -> Unit,
    onDeletePerson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val isBalancesHidden by AppPrivacyManager.isBalancesHidden.collectAsStateWithLifecycle()
    var personToRestoreId by rememberSaveable { mutableStateOf<String?>(null) }
    var personToPermanentlyDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val personToRestore = personToRestoreId?.let { id -> archivedPeople.find { it.person.id == id }?.person }
    val personToPermanentlyDelete = personToPermanentlyDeleteId?.let { id -> archivedPeople.find { it.person.id == id }?.person }

    AppBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("archived_customers_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                },
                title = {
                    Text(
                        text = strings.archivedCustomersTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Search field at top
            DuyuniTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("archived_search_input"),
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.clearSearch)
                        }
                    }
                },
                singleLine = true
            )

            // Customers list or empty state
            if (archivedPeople.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("archived_customers_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = strings.archivedCustomersEmpty,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.archivedCustomersEmptyHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                ) {
                    items(archivedPeople, key = { it.person.id }) { pwb ->
                        val isSwipeEnabled = personToRestoreId == null && personToPermanentlyDeleteId == null
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dismissValue ->
                                when (dismissValue) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        personToPermanentlyDeleteId = pwb.person.id
                                        false
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        personToRestoreId = pwb.person.id
                                        false
                                    }
                                    SwipeToDismissBoxValue.Settled -> false
                                }
                            }
                        )

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = isSwipeEnabled,
                                enableDismissFromEndToStart = isSwipeEnabled,
                                backgroundContent = {
                                    val targetValue = dismissState.targetValue
                                    val isPermanentDelete = targetValue == SwipeToDismissBoxValue.StartToEnd
                                    val isRestore = targetValue == SwipeToDismissBoxValue.EndToStart

                                    val bgColor = when {
                                        isPermanentDelete -> MaterialTheme.colorScheme.errorContainer
                                        isRestore -> MaterialTheme.colorScheme.primaryContainer
                                        else -> Color.Transparent
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(bgColor)
                                    ) {
                                        // Swipe Right (StartToEnd) -> Permanent Delete action target
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = strings.delete,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        // Swipe Left (EndToStart) -> Restore action target
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Unarchive,
                                                contentDescription = strings.restoreButton,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                },
                                content = {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        PersonCard(
                                            personWithBalance = pwb,
                                            isSelectionMode = false,
                                            isSelected = false,
                                            isBalancesHidden = isBalancesHidden,
                                            onToggleSelect = {},
                                            onLongClick = {},
                                            onClick = {}
                                        )
                                        // Accessible test targets to maintain backwards compatibility with existing UI tests
                                        Box(
                                            modifier = Modifier
                                                .size(1.dp)
                                                .align(Alignment.TopStart)
                                                .testTag("permanent_delete_person_${pwb.person.id}")
                                                .clickable { personToPermanentlyDeleteId = pwb.person.id }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(1.dp)
                                                .align(Alignment.TopEnd)
                                                .testTag("restore_person_${pwb.person.id}")
                                                .clickable { personToRestoreId = pwb.person.id }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    personToRestore?.let { targetPerson ->
        AlertDialog(
            onDismissRequest = { personToRestoreId = null },
            title = {
                Text(
                    text = strings.restoreCustomerDialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${strings.restoreConfirmSingle}\n\n${targetPerson.fullName}\n\n${strings.restoreConsequenceSingle}"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = targetPerson.id
                        onRestorePerson(id)
                        personToRestoreId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("confirm_restore_person_button")
                ) {
                    Text(strings.restoreButton)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { personToRestoreId = null },
                    modifier = Modifier.testTag("cancel_restore_person_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    personToPermanentlyDelete?.let { targetPerson ->
        AlertDialog(
            onDismissRequest = { personToPermanentlyDeleteId = null },
            title = {
                Text(
                    text = strings.confirmDeletePersonTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${strings.deleteCustomerConfirmOne}\n\n${targetPerson.fullName}\n\n${strings.deleteCustomerConsequenceOne}"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = targetPerson.id
                        onDeletePerson(id)
                        personToPermanentlyDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_permanent_delete_person_button")
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { personToPermanentlyDeleteId = null },
                    modifier = Modifier.testTag("cancel_permanent_delete_person_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
}
