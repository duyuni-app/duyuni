package com.duyuni.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import com.duyuni.app.data.DebtRepository
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeNestedScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.util.Locale
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duyuni.app.ui.components.AppBackground
import com.duyuni.app.ui.theme.CairoFontFamily
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.duyuni.app.R
import com.duyuni.app.data.SyncMessage
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.util.AppPrivacyManager
import coil.compose.AsyncImage
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.OverallDashboardSummary
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.theme.DebtDueSoonColor
import com.duyuni.app.ui.theme.DebtOverdueColor
import com.duyuni.app.ui.theme.DebtOwedToYouColor
import com.duyuni.app.ui.theme.DebtOwedToYouContainer
import com.duyuni.app.ui.theme.DebtYouOweColor
import com.duyuni.app.ui.theme.DebtYouOweContainer
import com.duyuni.app.ui.theme.NetBalanceBorderDark
import com.duyuni.app.ui.theme.NetBalanceBorderLight
import com.duyuni.app.ui.theme.NetBalanceCardBgDark
import com.duyuni.app.ui.theme.NetBalanceCardBgLight
import com.duyuni.app.ui.theme.NetBalanceDividerDark
import com.duyuni.app.ui.theme.NetBalanceDividerLight
import com.duyuni.app.ui.theme.NetBalanceNegativeRedDark
import com.duyuni.app.ui.theme.NetBalanceNegativeRedLight
import com.duyuni.app.ui.theme.NetBalancePositiveTealDark
import com.duyuni.app.ui.theme.NetBalancePositiveTealLight
import com.duyuni.app.ui.theme.NetBalanceTextPrimaryDark
import com.duyuni.app.ui.theme.NetBalanceTextPrimaryLight
import com.duyuni.app.ui.theme.NetBalanceTextSecondaryDark
import com.duyuni.app.ui.theme.NetBalanceTextSecondaryLight
import com.duyuni.app.util.AppFontSizeManager
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppThemeManager
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings
import kotlin.math.abs

/**
 * Dynamically computes and remembers the exact letterSpacing required for the English branding
 * ("Duyuni") so that its rendered visual width exactly matches the Arabic branding ("ديـــوني").
 *
 * Uses Compose [rememberTextMeasurer] to measure the width of "ديـــوني" at the current font scale,
 * measures "Duyuni" with 0.sp letter spacing, and distributes the width difference across the 5
 * inter-character gaps in "Duyuni".
 */
@Composable
fun rememberCalibratedDuyuniLetterSpacing(
    arabicText: String = LocalStrings.current.brandArabic,
    englishText: String = LocalStrings.current.brandLatin,
    arabicStyle: TextStyle = MaterialTheme.typography.titleMedium.copy(
        fontFamily = CairoFontFamily,
        fontSize = 17.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
        lineHeight = 20.sp
    ),
    englishStyle: TextStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = CairoFontFamily,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 13.sp
    )
): TextUnit {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    return remember(arabicText, englishText, arabicStyle, englishStyle, density) {
        val arabicResult = textMeasurer.measure(
            text = AnnotatedString(arabicText),
            style = arabicStyle
        )
        val arabicWidthPx = arabicResult.size.width

        val englishBaseResult = textMeasurer.measure(
            text = AnnotatedString(englishText),
            style = englishStyle.copy(letterSpacing = 0.sp)
        )
        val englishBaseWidthPx = englishBaseResult.size.width

        val gapCount = (englishText.length - 1).coerceAtLeast(1)
        val diffPx = (arabicWidthPx - englishBaseWidthPx).coerceAtLeast(0)

        with(density) { (diffPx.toFloat() / gapCount).toSp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    session: UserSession,
    syncState: SyncState,
    summary: OverallDashboardSummary,
    peopleWithBalances: List<PersonWithBalance>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onPersonClick: (personId: String) -> Unit,
    onAddPersonClick: () -> Unit,
    onRecordLentClick: () -> Unit,
    onRecordBorrowedClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onTransactionClick: (txWithRepayments: TransactionWithRepayments) -> Unit,
    onUpdateDisplayName: (String) -> Unit = {},
    onSyncClick: () -> Unit = {},
    onDeletePerson: (personId: String) -> Unit = {},
    onDeletePeople: (personIds: List<String>) -> Unit = {},
    onArchivePeople: (personIds: List<String>) -> Unit = {},
    onOpenArchivedClick: () -> Unit = {}
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val isBalancesHidden by AppPrivacyManager.isBalancesHidden.collectAsStateWithLifecycle()
    val currentAppFontSize by AppFontSizeManager.fontSize.collectAsStateWithLifecycle()
    val fontScale = currentAppFontSize.scaleFactor
    var showEditNameDialog by rememberSaveable { mutableStateOf(false) }
    var selectedCustomerIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet<String>()) }
    var personToDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var personToArchiveId by rememberSaveable { mutableStateOf<String?>(null) }
    val personToDelete = personToDeleteId?.let { id -> peopleWithBalances.find { it.person.id == id }?.person }
    val personToArchive = personToArchiveId?.let { id -> peopleWithBalances.find { it.person.id == id }?.person }
    var showMultiDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showMultiArchiveConfirm by rememberSaveable { mutableStateOf(false) }

    val isSelectionMode = selectedCustomerIds.isNotEmpty()

    var isSearchPinned by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isKeyboardOpen = imeBottomPx > 0
    val listState = rememberLazyListState()

    LaunchedEffect(isSearchPinned) {
        if (isSearchPinned) {
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val nestedScrollConnection = remember(listState, isSearchPinned) {
        object : NestedScrollConnection {
            private var accumulatedDown = 0f

            @Suppress("DEPRECATION")
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isSearchPinned || (source != NestedScrollSource.UserInput && source != NestedScrollSource.Drag)) {
                    accumulatedDown = 0f
                    return Offset.Zero
                }
                if (available.y < 0f) {
                    accumulatedDown = 0f
                }
                return Offset.Zero
            }

            @Suppress("DEPRECATION")
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (isSearchPinned && (source == NestedScrollSource.UserInput || source == NestedScrollSource.Drag) && available.y > 0f) {
                    if (listState.firstVisibleItemIndex <= 1 && listState.firstVisibleItemScrollOffset == 0) {
                        accumulatedDown += available.y
                        if (accumulatedDown > 25f) {
                            accumulatedDown = 0f
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            isSearchPinned = false
                        }
                    }
                } else if (available.y <= 0f) {
                    accumulatedDown = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulatedDown = 0f
                return super.onPostFling(consumed, available)
            }
        }
    }

    // Customer multi-select BackHandler
    BackHandler(enabled = isSelectionMode) {
        selectedCustomerIds = emptySet()
    }

    // Search-specific BackHandler (active only while isSearchPinned == true)
    BackHandler(enabled = isSearchPinned) {
        if (isKeyboardOpen) {
            // Priority 1: Soft keyboard is OPEN -> close ONLY the keyboard.
            keyboardController?.hide()
            focusManager.clearFocus()
        } else if (searchQuery.isNotEmpty()) {
            // Priority 2: Keyboard CLOSED AND search field contains text -> clear text.
            onSearchQueryChange("")
        } else {
            // Priority 3: Keyboard CLOSED AND search field is EMPTY -> exit search session.
            isSearchPinned = false
        }
    }

    val effectiveDisplayName = remember(session.displayName, session.email, session.userId, strings) {
        if (session.userId == "guest") {
            strings.guestModeTitle
        } else {
            session.displayName?.trim()?.takeIf { it.isNotBlank() && it != "null" }
                ?: session.email?.substringBefore('@')?.trim()?.takeIf { it.isNotBlank() && it != "null" }
                ?: strings.privateAccount
        }
    }

    @Composable
    fun SearchFieldItem(modifier: Modifier = Modifier) {
        DuyuniTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        isSearchPinned = true
                    }
                }
                .testTag("search_people_input"),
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
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .statusBarsPadding()
                        .heightIn(min = 56.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left (Navigation): Profile avatar & Archive button
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (session.userId == "guest") {
                                            onOpenSettingsClick()
                                        } else {
                                            showEditNameDialog = true
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("user_profile_header")
                            ) {
                                if (!session.photoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = session.photoUrl,
                                        contentDescription = effectiveDisplayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .testTag("topbar_user_photo")
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("topbar_user_photo")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = onOpenArchivedClick,
                                modifier = Modifier.testTag("home_archived_customers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = strings.archivedCustomersTitle,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("home_archive_button")
                                )
                            }
                        }

                        // Center (Title): Logo and Column with "ديـــوني" and "Duyuni"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .wrapContentHeight()
                                .padding(horizontal = 4.dp)
                                .testTag("brand_header")
                                .testTag("topbar_app_identity")
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.duyuni_icon_source),
                                contentDescription = strings.duyuniLogoContentDescription,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .testTag("duyuni_logo_circular")
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.wrapContentHeight()
                            ) {
                                val arabicStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = CairoFontFamily,
                                    fontSize = (17.5 * fontScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp,
                                    lineHeight = (22 * fontScale).sp
                                )
                                val englishStyleBase = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = CairoFontFamily,
                                    fontSize = (11.5 * fontScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = (15 * fontScale).sp
                                )
                                val duyuniLetterSpacing = rememberCalibratedDuyuniLetterSpacing(
                                    arabicText = strings.brandArabic,
                                    englishText = strings.brandLatin,
                                    arabicStyle = arabicStyle,
                                    englishStyle = englishStyleBase
                                )

                                Text(
                                    text = strings.brandArabic,
                                    style = arabicStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.brandLatin,
                                    style = englishStyleBase.copy(letterSpacing = duyuniLetterSpacing),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }

                        // Right (Actions): Sync, Theme Toggle, Settings
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Sync Button (triggers sync directly, not settings)
                            IconButton(
                                onClick = onSyncClick,
                                modifier = Modifier.testTag("topbar_sync_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = when (syncState.status) {
                                        SyncStatus.SYNCED -> DebtOwedToYouContainer
                                        SyncStatus.SYNCING -> MaterialTheme.colorScheme.tertiaryContainer
                                        SyncStatus.LOCAL_ONLY -> MaterialTheme.colorScheme.surfaceVariant
                                        SyncStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                                    },
                                    modifier = Modifier
                                        .clickable { onSyncClick() }
                                        .testTag("topbar_sync_indicator")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (syncState.status == SyncStatus.SYNCED)
                                                Icons.Default.CloudDone
                                            else
                                                Icons.Default.CloudSync,
                                            contentDescription = if (syncState.message is SyncMessage.Error) {
                                                strings.syncStatusError
                                            } else {
                                                syncState.resolveMessage(strings)
                                            },
                                            modifier = Modifier.size(17.dp),
                                            tint = when (syncState.status) {
                                                SyncStatus.SYNCED -> DebtOwedToYouColor
                                                SyncStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }
                            }

                            // Theme Toggle Button (Light Mode <-> Dark Mode)
                            val isDarkMode by AppThemeManager.isDarkMode.collectAsStateWithLifecycle()
                            val context = LocalContext.current
                            IconButton(
                                onClick = { AppThemeManager.setDarkMode(context, !isDarkMode) },
                                modifier = Modifier.testTag("home_theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (isDarkMode) strings.themeLightMode else strings.themeDarkMode,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            IconButton(
                                onClick = onOpenSettingsClick,
                                modifier = Modifier.testTag("home_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = strings.settingsTitle,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
        bottomBar = {
            if (isSelectionMode) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    tonalElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .testTag("customer_selection_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { selectedCustomerIds = emptySet() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("cancel_customer_selection")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.cancel,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            val count = selectedCustomerIds.size
                            val selectedText = when (count) {
                                1 -> strings.multiSelectOne
                                2 -> strings.multiSelectTwo
                                else -> String.format(Locale.US, strings.multiSelectMany, count)
                            }
                            Text(
                                text = selectedText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showMultiArchiveConfirm = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("archive_selected_customers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = strings.archiveSelectedButton,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.archiveButton,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = { showMultiDeleteConfirm = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("delete_selected_customers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.delete,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = onAddPersonClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_person")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = strings.addPerson)
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (isSearchPinned) {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                }
                .nestedScroll(nestedScrollConnection)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 80.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // TOP COLLAPSIBLE SECTIONS (COLLAPSE ON SEARCH PIN)
            item(key = "top_collapsible_sections") {
                AnimatedVisibility(
                    visible = !isSearchPinned,
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                    ) + fadeIn(animationSpec = tween(durationMillis = 250)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(durationMillis = 200))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FinancialOverviewCard(
                            summary = summary,
                            onRecordLentClick = onRecordLentClick,
                            onRecordBorrowedClick = onRecordBorrowedClick,
                            isBalancesHidden = isBalancesHidden,
                            onToggleBalancesVisibility = { AppPrivacyManager.toggle(context) }
                        )

                        if (summary.overdueTransactions.isNotEmpty()) {
                            OverdueSection(
                                overdueList = summary.overdueTransactions,
                                onTransactionClick = onTransactionClick,
                                isBalancesHidden = isBalancesHidden
                            )
                        }

                        if (summary.upcomingTransactions.isNotEmpty()) {
                            UpcomingSection(
                                upcomingList = summary.upcomingTransactions,
                                onTransactionClick = onTransactionClick,
                                isBalancesHidden = isBalancesHidden,
                                isParentScrolling = listState.isScrollInProgress
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }

            // STICKY SEARCH BAR (PINS AT TOP IN DEFAULT SCROLL AND WHILE SEARCHING)
            stickyHeader(key = "sticky_search_bar") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pinned_search_bar_container"),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        SearchFieldItem()
                    }
                }
            }

            // PEOPLE LIST HEADER
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.peopleHeader} (${peopleWithBalances.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onAddPersonClick,
                        modifier = Modifier.testTag("add_person_quick_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.addPerson)
                    }
                }
            }

            // EMPTY STATE OR LIST
            if (peopleWithBalances.isEmpty()) {
                item {
                    EmptyPeopleCard(
                        isSearching = searchQuery.isNotBlank(),
                        onAddPerson = onAddPersonClick
                    )
                }
            } else {
                items(peopleWithBalances, key = { it.person.id }) { pwb ->
                    val isSelected = selectedCustomerIds.contains(pwb.person.id)
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { dismissValue ->
                            when (dismissValue) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    personToArchiveId = pwb.person.id
                                    false
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    personToDeleteId = pwb.person.id
                                    false
                                }
                                SwipeToDismissBoxValue.Settled -> false
                            }
                        }
                    )

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = !isSelectionMode,
                            enableDismissFromEndToStart = !isSelectionMode,
                            backgroundContent = {
                                val targetValue = dismissState.targetValue
                                if (targetValue != SwipeToDismissBoxValue.Settled) {
                                    val isArchive = targetValue == SwipeToDismissBoxValue.StartToEnd
                                    val isDelete = targetValue == SwipeToDismissBoxValue.EndToStart
                                    val bgColor = when {
                                        isArchive -> MaterialTheme.colorScheme.primaryContainer
                                        isDelete -> MaterialTheme.colorScheme.errorContainer
                                        else -> Color.Transparent
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(bgColor)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = if (isArchive) Alignment.CenterStart else Alignment.CenterEnd
                                    ) {
                                        if (isArchive) {
                                            Icon(
                                                imageVector = Icons.Default.Archive,
                                                contentDescription = strings.archiveButton,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else if (isDelete) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = strings.delete,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize())
                                }
                            },
                            content = {
                                PersonCard(
                                    personWithBalance = pwb,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = isSelected,
                                    fontScale = fontScale,
                                    onToggleSelect = {
                                        selectedCustomerIds = if (isSelected) {
                                            selectedCustomerIds - pwb.person.id
                                        } else {
                                            selectedCustomerIds + pwb.person.id
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) {
                                            selectedCustomerIds = setOf(pwb.person.id)
                                        } else {
                                            selectedCustomerIds = if (isSelected) {
                                                selectedCustomerIds - pwb.person.id
                                            } else {
                                                selectedCustomerIds + pwb.person.id
                                            }
                                        }
                                    },
                                    isBalancesHidden = isBalancesHidden,
                                    onClick = { onPersonClick(pwb.person.id) }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
    }

    // Single person delete confirmation dialog
    if (personToDelete != null) {
        val targetPerson = personToDelete
        AlertDialog(
            onDismissRequest = { personToDeleteId = null },
            title = {
                Text(
                    text = strings.confirmDeletePersonTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val consequence = strings.deleteCustomerConsequenceOne
                Text(
                    text = "${strings.confirmDeletePersonMessage}\n\n${targetPerson.fullName}\n\n$consequence"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = targetPerson.id
                        onDeletePerson(id)
                        selectedCustomerIds = selectedCustomerIds - id
                        personToDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_person_button")
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { personToDeleteId = null },
                    modifier = Modifier.testTag("cancel_delete_person_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Single person archive confirmation dialog
    if (personToArchive != null) {
        val targetPerson = personToArchive
        AlertDialog(
            onDismissRequest = { personToArchiveId = null },
            title = {
                Text(
                    text = strings.archiveCustomerDialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${strings.archiveConfirmSingle}\n\n${targetPerson.fullName}\n\n${strings.archiveConsequenceSingle}"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = targetPerson.id
                        onArchivePeople(listOf(id))
                        selectedCustomerIds = selectedCustomerIds - id
                        personToArchiveId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("confirm_archive_person_button")
                ) {
                    Text(strings.archiveButton)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { personToArchiveId = null },
                    modifier = Modifier.testTag("cancel_archive_person_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Multiple people delete confirmation dialog
    if (showMultiDeleteConfirm && selectedCustomerIds.isNotEmpty()) {
        val count = selectedCustomerIds.size
        val confirmMsg = when (count) {
            1 -> strings.deleteCustomerConfirmOne
            2 -> strings.deleteCustomerConfirmTwo
            else -> String.format(Locale.US, strings.deleteCustomerConfirmMany, count)
        }
        AlertDialog(
            onDismissRequest = { showMultiDeleteConfirm = false },
            title = {
                Text(
                    text = strings.confirmDeletePersonTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val consequence = strings.deleteCustomerConsequenceMany
                Text(text = "$confirmMsg\n\n$consequence")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePeople(selectedCustomerIds.toList())
                        selectedCustomerIds = emptySet()
                        showMultiDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_people_button")
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMultiDeleteConfirm = false },
                    modifier = Modifier.testTag("cancel_delete_people_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Multiple people archive confirmation dialog
    if (showMultiArchiveConfirm && selectedCustomerIds.isNotEmpty()) {
        val count = selectedCustomerIds.size
        val confirmMsg = when (count) {
            1 -> strings.archiveConfirmSingle
            2 -> strings.archiveConfirmTwo
            else -> String.format(Locale.US, strings.archiveConfirmMany, count)
        }
        AlertDialog(
            onDismissRequest = { showMultiArchiveConfirm = false },
            title = {
                Text(
                    text = strings.archiveCustomerDialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val consequence = strings.archiveConsequenceMany
                Text(text = "$confirmMsg\n\n$consequence")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onArchivePeople(selectedCustomerIds.toList())
                        selectedCustomerIds = emptySet()
                        showMultiArchiveConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("confirm_archive_people_button")
                ) {
                    Text(strings.archiveButton)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMultiArchiveConfirm = false },
                    modifier = Modifier.testTag("cancel_archive_people_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showEditNameDialog) {
        var editedName by rememberSaveable { mutableStateOf(effectiveDisplayName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = {
                Text(
                    text = strings.editDisplayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    DuyuniTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text(strings.displayNameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_display_name_input_topbar")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onUpdateDisplayName(editedName.trim())
                            showEditNameDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_display_name_button_topbar")
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditNameDialog = false },
                    modifier = Modifier.testTag("cancel_display_name_button_topbar")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
fun FinancialOverviewCard(
    summary: OverallDashboardSummary,
    onRecordLentClick: () -> Unit,
    onRecordBorrowedClick: () -> Unit,
    isBalancesHidden: Boolean = false,
    onToggleBalancesVisibility: () -> Unit = {}
) {
    val strings = LocalStrings.current
    val isDarkMode by AppThemeManager.isDarkMode.collectAsStateWithLifecycle()
    val fontScale = AppFontSizeManager.fontSize.collectAsStateWithLifecycle().value.scaleFactor

    val cardBg = if (isDarkMode) NetBalanceCardBgDark else NetBalanceCardBgLight
    val cardBorder = BorderStroke(1.dp, if (isDarkMode) NetBalanceBorderDark else NetBalanceBorderLight)
    val textPrimary = if (isDarkMode) NetBalanceTextPrimaryDark else NetBalanceTextPrimaryLight
    val textSecondary = if (isDarkMode) NetBalanceTextSecondaryDark else NetBalanceTextSecondaryLight
    val dividerColor = if (isDarkMode) NetBalanceDividerDark else NetBalanceDividerLight
    val positiveColor = if (isDarkMode) NetBalancePositiveTealDark else NetBalancePositiveTealLight
    val negativeColor = if (isDarkMode) NetBalanceNegativeRedDark else NetBalanceNegativeRedLight

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("financial_overview_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardBg
        ),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: "الرصيد الصافي" (centered) with privacy eye toggle button
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.netBalance.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = (19 * fontScale).sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )
                IconButton(
                    onClick = onToggleBalancesVisibility,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(36.dp)
                        .testTag("home_privacy_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isBalancesHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (isBalancesHidden) strings.privacyShowBalances else strings.privacyHideBalances,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            val isMultiCurrency = summary.balancesByCurrency.size > 1

            if (!isMultiCurrency) {
                val single = summary.balancesByCurrency.firstOrNull()
                val currCode = single?.currencyCode ?: "DZD"
                val net = single?.netBalance ?: summary.netBalance
                val isPositive = net > DebtRepository.MONEY_EPSILON
                val isNegative = net < -DebtRepository.MONEY_EPSILON

                val netDisplayColor = when {
                    isPositive -> positiveColor
                    isNegative -> negativeColor
                    else -> textPrimary
                }

                val netPrefix = when {
                    isPositive -> "+ "
                    isNegative -> "- "
                    else -> ""
                }

                // Main Large Net Balance Amount (Centered horizontally, visually dominant)
                Text(
                    text = Formatters.maskIfHidden("$netPrefix${Formatters.formatCurrency(abs(net), currCode)}", isBalancesHidden),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = (25 * fontScale).sp
                    ),
                    color = netDisplayColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Subtitle state badge (centered)
                Text(
                    text = when {
                        isPositive -> strings.netInYourFavor
                        isNegative -> strings.netYouOwe
                        else -> strings.netBalanced
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = (15.5 * fontScale).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                val nonZeroBalances = summary.balancesByCurrency.filter { abs(it.netBalance) > DebtRepository.MONEY_EPSILON }
                if (nonZeroBalances.isEmpty()) {
                    Text(
                        text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = (25 * fontScale).sp
                        ),
                        color = textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.netBalanced,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = (15.5 * fontScale).sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        nonZeroBalances.forEach { bal ->
                            val isPos = bal.netBalance > DebtRepository.MONEY_EPSILON
                            val isNeg = bal.netBalance < -DebtRepository.MONEY_EPSILON
                            val color = when {
                                isPos -> positiveColor
                                isNeg -> negativeColor
                                else -> textPrimary
                            }
                            val prefix = when {
                                isPos -> "+ "
                                isNeg -> "- "
                                else -> ""
                            }
                            Text(
                                text = Formatters.maskIfHidden("$prefix${Formatters.formatCurrency(abs(bal.netBalance), bal.currencyCode)}", isBalancesHidden),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Black,
                                    fontSize = (22 * fontScale).sp
                                ),
                                color = color,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = dividerColor)
            Spacer(modifier = Modifier.height(10.dp))

            // Split metrics: Total Lent (لك) vs Total Borrowed (عليك) (smaller supporting values)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Lent (Owed to you - لك)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(positiveColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.owedToYou,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = (15.5 * fontScale).sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    if (!isMultiCurrency) {
                        val single = summary.balancesByCurrency.firstOrNull()
                        val currCode = single?.currencyCode ?: "DZD"
                        val owed = single?.totalOwedToUser ?: summary.totalOwedToUser
                        Text(
                            text = Formatters.maskIfHidden(Formatters.formatCurrency(owed, currCode), isBalancesHidden),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = (20.5 * fontScale).sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = positiveColor
                        )
                    } else {
                        val owedList = summary.balancesByCurrency.filter { it.totalOwedToUser > DebtRepository.MONEY_EPSILON }
                        if (owedList.isEmpty()) {
                            Text(
                                text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (18 * fontScale).sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = positiveColor
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                owedList.forEach { bal ->
                                    Text(
                                        text = Formatters.maskIfHidden(Formatters.formatCurrency(bal.totalOwedToUser, bal.currencyCode), isBalancesHidden),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = (18 * fontScale).sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = positiveColor,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = strings.recordLent,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (14 * fontScale).sp
                        ),
                        color = textSecondary.copy(alpha = 0.8f)
                    )
                }

                // Vertical separator between metrics
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(dividerColor)
                )

                // Borrowed (You owe - عليك)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(negativeColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.youOwe,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = (15.5 * fontScale).sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    if (!isMultiCurrency) {
                        val single = summary.balancesByCurrency.firstOrNull()
                        val currCode = single?.currencyCode ?: "DZD"
                        val owes = single?.totalUserOwes ?: summary.totalUserOwes
                        Text(
                            text = Formatters.maskIfHidden(Formatters.formatCurrency(owes, currCode), isBalancesHidden),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = (20.5 * fontScale).sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = negativeColor
                        )
                    } else {
                        val owesList = summary.balancesByCurrency.filter { it.totalUserOwes > DebtRepository.MONEY_EPSILON }
                        if (owesList.isEmpty()) {
                            Text(
                                text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (18 * fontScale).sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = negativeColor
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                owesList.forEach { bal ->
                                    Text(
                                        text = Formatters.maskIfHidden(Formatters.formatCurrency(bal.totalUserOwes, bal.currencyCode), isBalancesHidden),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = (18 * fontScale).sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = negativeColor,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = strings.recordBorrowed,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (14 * fontScale).sp
                        ),
                        color = textSecondary.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Record Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRecordLentClick,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("home_record_lent_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = DebtOwedToYouColor),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.recordLent,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (17.5 * fontScale).sp
                        ),
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onRecordBorrowedClick,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("home_record_borrowed_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = DebtYouOweColor),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.recordBorrowed,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (17.5 * fontScale).sp
                        ),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun OverdueSection(
    overdueList: List<TransactionWithRepayments>,
    onTransactionClick: (TransactionWithRepayments) -> Unit,
    isBalancesHidden: Boolean = false
) {
    val strings = LocalStrings.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = DebtOverdueColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${strings.overdueSectionTitle} (${overdueList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = DebtOverdueColor
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(overdueList, key = { it.transaction.id }) { item ->
                OutlinedCard(
                    onClick = { onTransactionClick(item) },
                    modifier = Modifier
                        .widthIn(min = 120.dp, max = 280.dp)
                        .wrapContentWidth()
                        .testTag("overdue_item_${item.transaction.id}"),
                    colors = CardDefaults.outlinedCardColors(containerColor = DebtYouOweContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, DebtOverdueColor.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .wrapContentWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    ) {
                        Column(
                            modifier = Modifier.wrapContentWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.personName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.wrapContentWidth()
                            )
                            Surface(
                                color = DebtOverdueColor,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = Formatters.getDueStatusText(item.dueState, item.daysDiff, item.transaction.dueDate, strings),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        val rawAmount = Formatters.formatCurrency(item.remainingAmount, item.transaction.currencyCode)
                        val displayAmount = Formatters.maskIfHidden(rawAmount, isBalancesHidden)
                        Text(
                            text = if (item.transaction.type == TransactionType.LENT)
                                "${strings.owedToYou}: $displayAmount"
                            else
                                "${strings.youOwe}: $displayAmount",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (item.transaction.type == TransactionType.LENT) DebtOwedToYouColor else DebtYouOweColor
                        )

                        if (item.transaction.dueDate != null) {
                            Text(
                                text = "${strings.dueDateLabel}: ${Formatters.formatDate(item.transaction.dueDate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UpcomingSection(
    upcomingList: List<TransactionWithRepayments>,
    onTransactionClick: (TransactionWithRepayments) -> Unit,
    isBalancesHidden: Boolean = false,
    isParentScrolling: Boolean = false
) {
    val strings = LocalStrings.current

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (upcomingList.size >= 1) (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % upcomingList.size) else 0
    )
    var isUserTouching by remember { mutableStateOf(false) }
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    val isPaused = isUserTouching || isUserDragging || isParentScrolling

    LaunchedEffect(isPaused, upcomingList.size) {
        if (!isPaused && upcomingList.size >= 1) {
            while (isActive) {
                listState.scrollBy(0.8f)
                withFrameNanos { }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Event,
                contentDescription = null,
                tint = DebtDueSoonColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${strings.upcomingSectionTitle} (${upcomingList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            isUserTouching = event.changes.any { it.pressed }
                        }
                    }
                }
        ) {
            items(
                count = if (upcomingList.size >= 1) Int.MAX_VALUE else upcomingList.size,
                key = { index ->
                    val item = upcomingList[index % upcomingList.size]
                    "${item.transaction.id}_$index"
                }
            ) { index ->
                val item = upcomingList[index % upcomingList.size]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedCard(
                        onClick = { onTransactionClick(item) },
                        modifier = Modifier
                            .widthIn(min = 120.dp, max = 280.dp)
                            .wrapContentWidth()
                            .testTag("upcoming_item_${item.transaction.id}"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .wrapContentWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                        ) {
                            Column(
                                modifier = Modifier.wrapContentWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.personName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.wrapContentWidth()
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = Formatters.getDueStatusText(item.dueState, item.daysDiff, item.transaction.dueDate, strings),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = Formatters.maskIfHidden(Formatters.formatCurrency(item.remainingAmount, item.transaction.currencyCode), isBalancesHidden),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (item.transaction.type == TransactionType.LENT) DebtOwedToYouColor else DebtYouOweColor
                            )

                            Text(
                                text = if (item.transaction.type == TransactionType.LENT) strings.owedToYou else strings.youOwe,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    if (upcomingList.size == 1) {
                        Spacer(modifier = Modifier.width(100.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonCard(
    personWithBalance: PersonWithBalance,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    isBalancesHidden: Boolean = false,
    fontScale: Float = 1f,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current
    val p = personWithBalance.person
    val isMultiCurrency = personWithBalance.balancesByCurrency.size > 1
    val singleBal = personWithBalance.balancesByCurrency.firstOrNull()
    val singleCurrCode = singleBal?.currencyCode ?: "DZD"
    val net = singleBal?.netBalance ?: personWithBalance.netBalance
    val isPositive = net > DebtRepository.MONEY_EPSILON
    val isNegative = net < -DebtRepository.MONEY_EPSILON

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else {
                        onClick()
                    }
                },
                onLongClick = {
                    onLongClick()
                }
            )
            .testTag("person_card_${p.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 14.dp,
                        end = if (isSelectionMode) 6.dp else 14.dp,
                        top = 10.dp,
                        bottom = 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // CENTER: Customer content with layout direction matching language
                CompositionLocalProvider(LocalLayoutDirection provides if (AppLanguageManager.isRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Avatar Initials
                        val isDark = isSystemInDarkTheme()
                        val avatarContainerColor = if (isDark) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                        val avatarLetterColor = if (isDark) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(avatarContainerColor),
                            contentAlignment = Alignment.Center
                        ) {
                            val initials = if (p.firstName.isNotEmpty()) {
                                val firstChar = p.firstName.first()
                                val lastChar = p.lastName.firstOrNull() ?: ""
                                "$firstChar$lastChar".uppercase()
                            } else "?"
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = avatarLetterColor
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Person Info
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.fullName,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = (14 * fontScale).sp),
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Formatters.formatTransactionCount(personWithBalance.transactions.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                if (personWithBalance.overdueDebtCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = DebtOverdueColor.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "${personWithBalance.overdueDebtCount} ${strings.statusActive}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DebtOverdueColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Net Balance Indicator
                        Column(horizontalAlignment = Alignment.End) {
                            if (!isMultiCurrency) {
                                Text(
                                    text = Formatters.maskIfHidden(
                                        when {
                                            isPositive -> "+ ${Formatters.formatCurrency(net, singleCurrCode)}"
                                            isNegative -> "- ${Formatters.formatCurrency(abs(net), singleCurrCode)}"
                                            else -> Formatters.formatCurrency(0.0, singleCurrCode)
                                        },
                                        isBalancesHidden
                                    ),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = (19 * fontScale).sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = when {
                                        isPositive -> DebtOwedToYouColor
                                        isNegative -> DebtYouOweColor
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                )
                                Text(
                                    text = when {
                                        isPositive -> strings.owedToYou
                                        isNegative -> strings.youOwe
                                        else -> strings.paidInFull
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val nonZeroBalances = personWithBalance.balancesByCurrency.filter { abs(it.netBalance) > DebtRepository.MONEY_EPSILON }
                                if (nonZeroBalances.isEmpty()) {
                                    Text(
                                        text = Formatters.maskIfHidden(Formatters.formatCurrency(0.0, "DZD"), isBalancesHidden),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = (19 * fontScale).sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                    Text(
                                        text = strings.paidInFull,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        nonZeroBalances.forEach { bal ->
                                            val isPos = bal.netBalance > DebtRepository.MONEY_EPSILON
                                            val isNeg = bal.netBalance < -DebtRepository.MONEY_EPSILON
                                            val raw = when {
                                                isPos -> "+ ${Formatters.formatCurrency(bal.netBalance, bal.currencyCode)}"
                                                isNeg -> "- ${Formatters.formatCurrency(abs(bal.netBalance), bal.currencyCode)}"
                                                else -> Formatters.formatCurrency(0.0, bal.currencyCode)
                                            }
                                            Text(
                                                text = Formatters.maskIfHidden(raw, isBalancesHidden),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = (if (nonZeroBalances.size > 1) 15 * fontScale else 19 * fontScale).sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = when {
                                                    isPos -> DebtOwedToYouColor
                                                    isNeg -> DebtYouOweColor
                                                    else -> MaterialTheme.colorScheme.outline
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT SIDE: Checkbox for selection when in selection mode
                if (isSelectionMode) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.testTag("person_checkbox_${p.id}")
                    )
                }
            }
        }
    }
}

@Composable
fun RecentTransactionItem(
    txWithRepayments: TransactionWithRepayments,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current
    val tx = txWithRepayments.transaction
    val isLent = tx.type == TransactionType.LENT

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_tx_${tx.id}"),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isLent) DebtOwedToYouContainer else DebtYouOweContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLent) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = if (isLent) DebtOwedToYouColor else DebtYouOweColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = txWithRepayments.personName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${if (isLent) strings.recordLent else strings.recordBorrowed} • ${Formatters.formatShortDate(tx.transactionDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatCurrency(tx.amount, tx.currencyCode),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isLent) DebtOwedToYouColor else DebtYouOweColor
                )
                if (txWithRepayments.computedStatus == DebtStatus.PAID) {
                    Text(
                        text = strings.statusPaid,
                        style = MaterialTheme.typography.labelSmall,
                        color = DebtOwedToYouColor,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (txWithRepayments.computedStatus == DebtStatus.PARTIALLY_PAID) {
                    Text(
                        text = "${strings.remainingAmount}: ${Formatters.formatCurrency(txWithRepayments.remainingAmount, tx.currencyCode)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyPeopleCard(
    isSearching: Boolean,
    onAddPerson: () -> Unit
) {
    val strings = LocalStrings.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PersonAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = if (isSearching) strings.searchNoResults else strings.noPeopleFound,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isSearching)
                    strings.searchPlaceholder
                else
                    strings.noPeopleFoundDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isSearching) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAddPerson,
                    modifier = Modifier.testTag("empty_add_person_button")
                ) {
                    Text(strings.addPerson)
                }
            }
        }
    }
}
