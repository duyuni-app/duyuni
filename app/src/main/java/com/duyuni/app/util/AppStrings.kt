package com.duyuni.app.util

import androidx.compose.runtime.staticCompositionLocalOf

interface AppStrings {
    val appName: String
    val brandArabic: String
    val brandLatin: String
    val brandBilingual: String
    val privateAccount: String
    val signedInAs: String

    // Sync statuses
    val syncStatusSynced: String
    val syncStatusSyncing: String
    val syncStatusOffline: String
    val syncStatusError: String
    val syncStatusDeferredTimeout: String
    val syncNow: String
    val lastSynced: String

    // Dashboard Overview Card
    val netBalance: String
    val owedToYou: String
    val youOwe: String
    val activeDebtsCount: String
    val overdueDebtsCount: String
    val netInYourFavor: String
    val netYouOwe: String
    val netBalanced: String
    val recordLent: String
    val recordLentSub: String
    val recordBorrowed: String
    val recordBorrowedSub: String

    // Overdue & Upcoming sections
    val overdueSectionTitle: String
    val upcomingSectionTitle: String
    val dueToday: String
    val dueTomorrow: String
    val dueInDays: String // e.g. "مستحق بعد %d أيام"
    val overdueByOneDay: String
    val overdueByDays: String // e.g. "متأخر بـ %d أيام"
    val noDueDateSet: String
    val paidInFull: String

    // Search & People
    val searchPlaceholder: String
    val clearSearch: String
    val peopleHeader: String
    val noPeopleFound: String
    val noPeopleFoundDesc: String
    val searchNoResults: String
    val addPerson: String
    val importFromContacts: String
    val importContactSuccess: String
    val contactsPermissionRationale: String

    // Person Card & Detail
    val lentPersonTotal: String
    val borrowedPersonTotal: String
    val netPersonBalance: String
    val filterAll: String
    val filterActive: String
    val filterPaid: String
    val callPerson: String
    val smsPerson: String
    val editPerson: String
    val deletePerson: String
    val confirmDeletePersonTitle: String
    val confirmDeletePersonMessage: String
    val delete: String
    val back: String
    val addDebt: String
    val recordPayment: String
    val noTransactionsForPerson: String
    val repaymentsHistory: String
    val remainingAmount: String
    val originalAmount: String
    val repaidAmount: String
    val paymentOn: String
    val deleteTransactionConfirmTitle: String
    val deleteTransactionConfirmMessage: String
    val editTransaction: String
    val deleteTransaction: String

    // Add / Edit Transaction Dialog
    val recordNewDebtTitle: String
    val editDebtTitle: String
    val transactionType: String
    val typeLentOption: String
    val typeBorrowedOption: String
    val selectPersonLabel: String
    val selectPersonPrompt: String
    val personNameLabel: String
    val orAddNewPerson: String
    val amountLabel: String
    val amountPlaceholder: String
    val transactionDateLabel: String
    val dueDateLabel: String
    val noDueDateOption: String
    val advanceReminderLabel: String
    val reminderNone: String
    val reminderOneDay: String
    val reminderThreeDays: String
    val reminderSevenDays: String
    val reminderFifteenDays: String
    val reminderCustom: String
    val reminderDaysUnit: String
    val notesLabel: String
    val notesPlaceholder: String
    val validationAmountRequired: String
    val validationPersonRequired: String
    val validationOwnerUnavailable: String
    val cancel: String
    val save: String

    // Add / Edit Person Dialog
    val addPersonTitle: String
    val editPersonTitle: String
    val firstNameLabel: String
    val lastNameLabel: String
    val phoneNumberLabel: String
    val notesOptionalLabel: String
    val validationFirstNameRequired: String
    val duplicatePhoneWarning: String

    // Record Payment Dialog
    val recordPaymentTitle: String
    val currentRemaining: String
    val paymentAmountLabel: String
    val paymentDateLabel: String
    val paymentNoteLabel: String
    val confirmPayment: String
    val fullPaymentSettledBadge: String
    val partialPaymentBadge: String
    val validationPaymentAmountInvalid: String
    val validationPaymentExceedsRemaining: String
    val overpaidIndicator: String

    // Settings Dialog
    val settingsTitle: String
    val languageSectionTitle: String
    val langArabicOption: String
    val langEnglishOption: String
    val langFrenchOption: String
    val themeSectionTitle: String
    val themeLightMode: String
    val themeDarkMode: String
    val accountSectionTitle: String
    val userIdLabel: String
    val signInForCloudSync: String
    val signOut: String
    val signOutConfirmTitle: String
    val signOutConfirmMessage: String
    val synchronizationTitle: String
    val done: String
    val editDisplayName: String
    val displayNameLabel: String
    val nameUpdatedSuccess: String

    // Auth Dialog & Screen
    val authTitleSignIn: String
    val authTitleSignUp: String
    val emailLabel: String
    val passwordLabel: String
    val signInButton: String
    val signUpButton: String
    val needAccountPrompt: String
    val alreadyHaveAccountPrompt: String
    val validationEmailInvalid: String
    val validationPasswordShort: String
    val signInWithGoogle: String
    val googleSignInFailed: String
    val googleSignInCancelled: String
    val orDivider: String

    // Email Verification
    val verifyEmailTitle: String
    val verifyEmailSubtitle: String
    val verifyEmailInstructions: String
    val verifyEmailCheckButton: String
    val verifyEmailResendButton: String
    val verifyEmailNotVerifiedYet: String
    val verifyEmailSentSuccess: String

    // Contacts Permission
    val contactsPermissionDeniedTitle: String
    val contactsPermissionDeniedMessage: String
    val openSettingsButton: String

    // Status Badges
    val statusActive: String
    val statusPartiallyPaid: String
    val statusPaid: String

    // Snackbars
    val snackbarPersonAdded: String
    val snackbarPersonUpdated: String
    val snackbarPersonDeleted: String
    val snackbarTxRecorded: String
    val snackbarTxUpdated: String
    val snackbarTxDeleted: String
    val snackbarDebtNotFound: String
    val snackbarPaymentRecorded: String
    val snackbarSignedOut: String
    val snackbarSignedIn: String
    val snackbarAccountCreated: String

    // Notifications
    val notificationChannelName: String
    val notificationChannelDescription: String
    val notificationDefaultContact: String
    val notificationTitleBorrowed: String // e.g. "موعد سداد دين: %s"
    val notificationTitleLent: String     // e.g. "موعد استحقاق دين: %s"
    val notificationBodyBorrowed: String  // e.g. "أنت مدين بمبلغ %1$s لصالح %2$s، مستحق بتاريخ %3$s."
    val notificationBodyLent: String       // e.g. "مستحق لك مبلغ %2$s من %1$s، موعد السداد %3$s."

    // Group A — Font size section
    val fontSizeSectionTitle: String
    val fontSizeSmall: String
    val fontSizeMedium: String
    val fontSizeLarge: String

    // Group B — Guest mode & account required
    val guestModeTitle: String
    val guestModeSubtitle: String
    val guestSignInOrCreate: String
    val guestSyncUnavailable: String
    val guestSyncUnavailableShort: String
    val guestAccountRequiredTitle: String
    val guestAccountRequiredMessage: String

    // Group C — Common buttons
    val buttonSignUp: String
    val buttonSignIn: String
    val buttonSkipNow: String
    val buttonEnterApp: String
    val buttonOK: String
    val buttonLater: String
    val buttonLinkGoogle: String

    // Group D — Email & password management
    val emailChangeUnifiedTitle: String
    val emailChangeStandardTitle: String
    val emailCurrentLabel: String
    val emailNewLabel: String
    val emailNotSet: String
    val emailPendingBadge: String // format: %s
    val emailVerificationSentTitle: String
    val emailChangeExplainerUnified: String
    val emailChangePendingTitle: String
    val emailChangePendingNotConfirmed: String
    val emailChangeCancelPending: String
    val emailChangeCheckNow: String
    val emailChangeCheckAndLinkGoogle: String
    val emailChangeConfirmPassword: String
    val emailChangeGoogleReauthInstruction: String
    val emailChangeConfirmAndChange: String
    val emailChangeUpdate: String

    // Group E — Password management
    val passwordManageTitleChange: String
    val passwordManageTitleCreate: String
    val passwordCurrentLabel: String
    val passwordNewLabel: String
    val passwordConfirmLabel: String
    val passwordCreateExplainer: String
    val passwordChangePrompt: String
    val passwordSave: String
    val passwordCreate: String
    val passwordChangeAction: String

    // Group F — Delete account
    val deleteAccountTitle: String
    val deleteAccountWarning: String
    val deleteAccountGoogleReauthHeader: String
    val deleteAccountGoogleReauthInstructions: String
    val deleteAccountPasswordReauthInstructions: String
    val deleteAccountConfirmGoogle: String
    val deleteAccountButton: String

    // Group G — Unified account & Google linking
    val emailConfirmedTitle: String
    val confirmGoogleLinkTitle: String
    val confirmGoogleLinkMessage: String
    val confirmGoogleLinkNewEmailLabel: String
    val unifiedEmailConfirmedLoginMessage: String
    val unifiedEmailConfirmedLoginAction: String

    // Group H — Google account unlinked dialog
    val googleUnlinkedTitle: String
    val googleUnlinkedMessage: String
    val googleUnlinkedCreate: String
    val googleUnlinkedCancel: String

    // Group I — Google replacement dialog
    val replaceGoogleTitle: String
    val replaceGoogleExplanation: String
    val replaceGoogleEmailWarning: String // format: %s
    val replaceGooglePasswordLabel: String
    val replaceGoogleInProgress: String
    val replaceGoogleContinue: String
    val replaceGoogleSuccess: String

    // Group J — Error & validation messages
    val errorEmailRequired: String
    val errorEmailInvalid: String
    val errorPasswordRequired: String
    val errorPasswordTooShort: String
    val errorPasswordMismatch: String
    val errorEmailInUse: String
    val errorWrongPassword: String
    val errorWeakPassword: String
    val errorOperationCancelled: String
    val errorGenericEmail: String
    val errorGenericAccountChange: String
    val errorGenericPassword: String
    val errorGenericDelete: String
    val errorGoogleSignInCancelled: String
    val errorGoogleSignInFailed: String
    val errorGoogleReplaceFailed: String

    // Group K — Success snackbars
    val successSyncComplete: String
    val successUnifiedChangeLinkSent: String
    val successEmailVerifiedSent: String
    val successEmailChanged: String
    val successEmailUpdated: String
    val successEmailConfirmedAndUpdated: String
    val successPasswordChanged: String
    val successPasswordCreated: String
    val successGoogleLinked: String
    val successAccountDeleted: String

    // Group L — Error snackbars
    val errorSyncFailed: String // format: %s
    val snackbarSyncDeferredRetry: String
    val errorSignInFailed: String
    val errorSignUpFailed: String
    val errorGenericAuth: String
    val errorUnifiedLinkFailed: String
    val errorTransactionDeleteFailed: String
    val debtErrorUnexpected: String
    val debtErrorFirstNameEmpty: String
    val debtErrorDuplicatePhone: String
    val debtErrorRecordNotFound: String
    val debtErrorAmountPositive: String
    val debtErrorPersonRequired: String
    val debtErrorAmountBelowRepaid: String
    val debtErrorMoveToArchivedOrDeleted: String
    val debtErrorRepaymentPositive: String
    val debtErrorTransactionNotFound: String
    val debtErrorRepaymentExceedsRemaining: String // format: %s

    // Group M — In-app banner & misc
    val bannerUnifiedAccountTitle: String
    val bannerEmailVerifiedMessage: String
    val bannerEmailUnverifiedMessage: String
    val bannerOpenVerificationFirst: String
    val bannerLinkGoogleOrVerify: String
    val bannerVerifyAndContinue: String

    // Group N — Multi-select & delete customer
    val multiSelectOne: String
    val multiSelectTwo: String
    val multiSelectMany: String // format: %d
    val deleteCustomerConfirmOne: String
    val deleteCustomerConfirmTwo: String
    val deleteCustomerConfirmMany: String // format: %d
    val deleteCustomerConsequenceOne: String
    val deleteCustomerConsequenceMany: String
    val changeEmailEditContentDescription: String
    val changePasswordEditContentDescription: String
    val createPasswordEditContentDescription: String

    // Group O — Email/password row titles in Settings
    val settingsEmailRowTitle: String
    val settingsPasswordRowTitle: String
    val settingsPasswordRowSubtitleChange: String
    val settingsPasswordRowSubtitleCreate: String
    val settingsEmailRowGoogleLinkedTitle: String

    // Group P — Customer archiving
    val archiveButton: String
    val restoreButton: String
    val archiveSelectedButton: String
    val archivedCustomersTitle: String
    val archiveCustomerDialogTitle: String
    val archiveConfirmSingle: String
    val archiveConfirmTwo: String
    val archiveConfirmMany: String // format: %d - consumer must use String.format(strings.archiveConfirmMany, count)
    val archiveConsequenceSingle: String
    val archiveConsequenceMany: String
    val successPersonArchived: String
    val successPersonRestored: String
    val successPeopleArchived: String
    val successPeopleRestored: String
    val errorArchiveFailed: String
    val errorRestoreFailed: String
    val archivedCustomersEmpty: String
    val archivedCustomersEmptyHint: String
    val restoreCustomerDialogTitle: String
    val restoreConfirmSingle: String
    val restoreConsequenceSingle: String

    // Group Q — In-app update
    val aboutSectionTitle: String
    val currentVersionLabel: String // format: %s - consumer must use String.format(strings.currentVersionLabel, version)
    val checkForUpdates: String
    val checkingForUpdates: String
    val appUpToDate: String
    val updateAvailable: String // format: %s - consumer must use String.format(strings.updateAvailable, version)
    val updateNow: String
    val downloadingUpdate: String // format: %d - consumer must use String.format(strings.downloadingUpdate, percent)
    val installUpdate: String
    val updateError: String
    val updateAvailableDialogTitle: String
    val updateAvailableDialogMessage: String // format: %s - consumer must use String.format(strings.updateAvailableDialogMessage, version)

    // Group R — App Lock
    val appLockScreenTitle: String
    val appLockEnterPinPrompt: String
    val appLockWrongPin: String // format: %d — consumer must use String.format(strings.appLockWrongPin, remainingAttempts)
    val appLockLockedOut: String // format: %d — consumer must use String.format(strings.appLockLockedOut, minutesRemaining)
    val appLockForgotPin: String
    val appLockResetViaAccount: String
    val appLockResetDialogBody: String
    val appLockResetConfirmButton: String
    val appLockSetPinTitle: String
    val appLockConfirmPinTitle: String
    val appLockEnterNewPin: String
    val appLockReenterPin: String
    val appLockPinMismatch: String
    val appLockPinTooSimple: String
    val appLockPinSetSuccess: String
    val appLockRecoveryTitle: String
    val appLockRecoveryPrompt: String
    val appLockRecoveryPasswordPrompt: String
    val appLockRecoveryGooglePrompt: String
    val appLockRecoveryFailed: String
    val appLockVerifyIdentity: String
    val appLockSectionTitle: String
    val appLockEnableLabel: String
    val appLockEnableSubtitle: String
    val appLockChangePin: String
    val appLockVerifyCurrentPin: String
    val appLockPinWrong: String

    // Group S — Privacy
    val privacyHideBalances: String
    val privacyShowBalances: String

    // Group T — Multi-Currency
    val currencyLabel: String
    val currencyDzd: String
    val currencyEur: String
    val currencyUsd: String

    // Group U — Accessibility contentDescriptions
    val duyuniLogoContentDescription: String
    val backspaceContentDescription: String
    val showPassword: String
    val hidePassword: String
    val moreOptions: String
    val appLockPinDigitsEntered: String // format: %1$d of %2$d

    // Group V — AuthManager localized error messages
    val authErrorFirebaseNotInitialized: String
    val authErrorNoActiveSession: String
    val authErrorNewEmailSameAsCurrent: String
    val authErrorGoogleOnlyAccountUseGoogle: String
    val authErrorEmailUpdateRequestFailed: String
    val authErrorRequiresRecentLogin: String
    val authErrorUserNotFound: String
    val authErrorTooManyRequests: String
    val authErrorOperationNotAllowed: String
    val authErrorNetworkError: String
    val authErrorEmailVerificationSendFailed: String // format: %s
    val authErrorUserReloadFailed: String
    val authErrorNoEmailAssociated: String
    val authErrorAccountCreationCancelled: String
    val authErrorAccountCancelledDeleteFailed: String // format: %s
    val authErrorPasswordConfirmationRequired: String
    val authErrorPasswordReauthFailed: String
    val authErrorNoPendingAccountChange: String
    val authErrorInvalidGoogleCredentialType: String
    val authErrorGooglePickerCancelled: String
    val authErrorGoogleCredentialFetchFailed: String // format: %s
    val authErrorGoogleCredentialBuildFailed: String // format: %s
    val authErrorUnifiedGoogleEmailMismatch: String // format: %1$s, %2$s
    val authErrorUnifiedUnlinkOldGoogleFailed: String // format: %s
    val authErrorInvalidUserSessionForUnlink: String
    val authErrorNoUserForLinking: String
    val authErrorUnifiedGoogleAlreadyLinkedToOther: String // format: %s
    val authErrorUnifiedNetworkLinkFailed: String
    val authErrorUnifiedLinkFailedDetail: String // format: %s
    val authErrorUnifiedUidMismatch: String
    val authErrorUnifiedGoogleProviderMissingAfterLink: String
    val authErrorUnifiedLinkedGoogleEmailMismatch: String // format: %1$s, %2$s
    val authErrorUnifiedOldGoogleStillLinked: String // format: %s
    val authErrorGoogleReplaceInProgress: String
    val authErrorPasswordRequiredBeforeGoogleReplace: String
    val authErrorGoogleProviderNotLinked: String
    val authErrorWrongPasswordCheckNewEmail: String
    val authErrorReplaceGoogleEmailMismatch: String // format: %1$s, %2$s
    val authErrorReplaceGoogleAlreadyInUse: String // format: %s
    val authErrorGoogleProviderAlreadyLinked: String
    val authErrorGoogleCredentialInvalidOrExpired: String
    val authErrorReplaceGoogleLinkFailedSafe: String // format: %s
    val authErrorDisplayNameEmpty: String
    val authErrorUnexpected: String
    val authErrorCloudWipedAuthDeleteFailed: String // format: %s
    val authErrorAccountCreationFailed: String
    val authErrorUnsupportedCredentialType: String // format: %s
    val authErrorGoogleSignInNullUser: String
    val authErrorGoogleSessionUnavailable: String
    val authErrorPasswordCannotBeEmpty: String
    val authErrorUserIdBlank: String
    val authErrorDeleteCloudDataTimeout: String
    val verifyEmailSendFailed: String
}

object AppStringsProvider {

    val Arabic: AppStrings = object : AppStrings {
        override val appName = "ديـــوني"
        override val brandArabic = "ديـــوني"
        override val brandLatin = "Duyuni"
        override val brandBilingual = "ديـــوني • Duyuni"
        override val privateAccount = "حساب خاص"
        override val signedInAs = "مسجل باسم"

        override val syncStatusSynced = "متزامن"
        override val syncStatusSyncing = "جارٍ المزامنة..."
        override val syncStatusOffline = "محلي (أوفلاين)"
        override val syncStatusError = "محلي (أوفلاين)"
        override val syncStatusDeferredTimeout = "تأجلت المزامنة (انتهت مهلة الشبكة)"
        override val syncNow = "مزامنة الآن"
        override val lastSynced = "آخر مزامنة: %s"

        override val netBalance = "الرصيد الصافي"
        override val owedToYou = "لك"
        override val youOwe = "عليك"
        override val activeDebtsCount = "ديون قائمة"
        override val overdueDebtsCount = "ديون متأخرة"
        override val netInYourFavor = "رصيد إيجابي لصالحك"
        override val netYouOwe = "رصيد مستحق عليك"
        override val netBalanced = "الرصيد متوازن (0 دج)"
        override val recordLent = "أعطيت"
        override val recordLentSub = "سجل مبلغاً أعطيته لشخص"
        override val recordBorrowed = "أخذت"
        override val recordBorrowedSub = "سجل مبلغاً أخذته من شخص"

        override val overdueSectionTitle = "تنبيه: ديون متأخرة السداد"
        override val upcomingSectionTitle = "سدادات قادمة قريباً"
        override val dueToday = "مستحق اليوم"
        override val dueTomorrow = "مستحق غداً"
        override val dueInDays = "مستحق بعد %d أيام"
        override val overdueByOneDay = "متأخر بيوم واحد"
        override val overdueByDays = "متأخر بـ %d أيام"
        override val noDueDateSet = "بدون تاريخ سداد"
        override val paidInFull = "مسدد بالكامل"

        override val searchPlaceholder = "بحث بالاسم أو برقم الهاتف..."
        override val clearSearch = "مسح البحث"
        override val peopleHeader = "العملاء"
        override val noPeopleFound = "لا يوجد عملاء بعد"
        override val noPeopleFoundDesc = "ابدأ بإضافة عميل أو استيراده من جهات الاتصال لتسجيل الديون بكل سهولة وأمان."
        override val searchNoResults = "لم يتم العثور على نتائج مطابقة للبحث"
        override val addPerson = "إضافة عميل"
        override val importFromContacts = "استيراد من جهات الاتصال"
        override val importContactSuccess = "تم استيراد جهة الاتصال بنجاح"
        override val contactsPermissionRationale = "اختر جهة اتصال لملء الاسم ورقم الهاتف تلقائياً."

        override val lentPersonTotal = "أعطيته"
        override val borrowedPersonTotal = "أخذت منه"
        override val netPersonBalance = "الرصيد الصافي"
        override val filterAll = "الكل"
        override val filterActive = "القائمة"
        override val filterPaid = "المسددة"
        override val callPerson = "اتصال"
        override val smsPerson = "رسالة قصيرة"
        override val editPerson = "تعديل العميل"
        override val deletePerson = "حذف العميل"
        override val confirmDeletePersonTitle = "حذف العميل"
        override val confirmDeletePersonMessage = "هل أنت متأكد من حذف هذا العميل؟ سيتم إخفاء بياناته وسجلاته بأمان من القائمة النشطة."
        override val delete = "حذف"
        override val back = "رجوع"
        override val addDebt = "إضافة دين"
        override val recordPayment = "تسجيل سداد"
        override val noTransactionsForPerson = "لا توجد معاملات مسجلة لهذا العميل"
        override val repaymentsHistory = "سجل السدادات"
        override val remainingAmount = "المتبقي"
        override val originalAmount = "المبلغ الأصلي"
        override val repaidAmount = "المسدد"
        override val paymentOn = "سداد بتاريخ %s"
        override val deleteTransactionConfirmTitle = "حذف المعاملة"
        override val deleteTransactionConfirmMessage = "هل أنت متأكد من حذف هذه المعاملة وجميع سدادها من السجل؟"
        override val editTransaction = "تعديل المعاملة"
        override val deleteTransaction = "حذف المعاملة"

        override val recordNewDebtTitle = "تسجيل دين جديد"
        override val editDebtTitle = "تعديل بيانات الدين"
        override val transactionType = "نوع العملية"
        override val typeLentOption = "أعطيت (شخص يدين لك بالمبلغ)"
        override val typeBorrowedOption = "أخذت (أنت تدين بالمبلغ لشخص)"
        override val selectPersonLabel = "العميل"
        override val selectPersonPrompt = "اختر عميلاً من القائمة"
        override val personNameLabel = "اسم العميل"
        override val orAddNewPerson = "أو أدخل اسماً جديداً"
        override val amountLabel = "المبلغ (دج)"
        override val amountPlaceholder = "مثال: 10000"
        override val transactionDateLabel = "تاريخ العملية"
        override val dueDateLabel = "تاريخ السداد (اختياري)"
        override val noDueDateOption = "بدون تاريخ سداد محدد"
        override val advanceReminderLabel = "تذكير محلي قبل الموعد"
        override val reminderNone = "بدون تذكير"
        override val reminderOneDay = "قبل يوم واحد"
        override val reminderThreeDays = "قبل 3 أيام"
        override val reminderSevenDays = "قبل 7 أيام"
        override val reminderFifteenDays = "قبل 15 يوماً"
        override val reminderCustom = "مخصص"
        override val reminderDaysUnit = "أيام"
        override val notesLabel = "ملاحظات (اختياري)"
        override val notesPlaceholder = "اكتب أي تفاصيل إضافية هنا..."
        override val validationAmountRequired = "يرجى إدخال مبلغ صحيح أكبر من 0"
        override val validationPersonRequired = "يرجى اختيار أو إدخال اسم العميل"
        override val validationOwnerUnavailable = "تعذر العثور على صاحب هذه المعاملة. يرجى إغلاق النافذة أو استعادة العميل."
        override val cancel = "إلغاء"
        override val save = "حفظ"

        override val addPersonTitle = "إضافة عميل"
        override val editPersonTitle = "تعديل بيانات العميل"
        override val firstNameLabel = "الاسم الأول *"
        override val lastNameLabel = "اسم العائلة (اختياري)"
        override val phoneNumberLabel = "رقم الهاتف"
        override val notesOptionalLabel = "ملاحظات (اختياري)"
        override val validationFirstNameRequired = "الاسم الأول مطلوب"
        override val duplicatePhoneWarning = "يوجد عميل مسجل بالفعل برقم الهاتف هذا"

        override val recordPaymentTitle = "تسجيل سداد"
        override val currentRemaining = "المبلغ المتبقي حالياً"
        override val paymentAmountLabel = "مبلغ السداد (دج)"
        override val paymentDateLabel = "تاريخ السداد"
        override val paymentNoteLabel = "ملاحظة السداد (اختياري)"
        override val confirmPayment = "تأكيد السداد"
        override val fullPaymentSettledBadge = "سداد كامل (تسوية الدين)"
        override val partialPaymentBadge = "سداد جزئي"
        override val validationPaymentAmountInvalid = "يرجى إدخال مبلغ سداد صحيح أكبر من 0"
        override val validationPaymentExceedsRemaining = "مبلغ السداد لا يمكن أن يتجاوز المبلغ المتبقي"
        override val overpaidIndicator = "مدفوع بالزيادة"

        override val settingsTitle = "الإعدادات والحساب"
        override val languageSectionTitle = "لغة التطبيق"
        override val langArabicOption = "العربية"
        override val langEnglishOption = "English"
        override val langFrenchOption = "Français"
        override val themeSectionTitle = "المظهر"
        override val themeLightMode = "الوضع النهاري"
        override val themeDarkMode = "الوضع الليلي"
        override val accountSectionTitle = "الحساب"
        override val userIdLabel = "معرف المستخدم:"
        override val signInForCloudSync = "تسجيل الدخول للمزامنة"
        override val signOut = "تسجيل الخروج"
        override val signOutConfirmTitle = "تأكيد تسجيل الخروج"
        override val signOutConfirmMessage = "هل أنت متأكد من رغبتك في تسجيل الخروج؟ سيؤدي تسجيل الخروج إلى إزالة رمز قفل التطبيق (PIN) من هذا الجهاز."
        override val synchronizationTitle = "المزامنة السحابية"
        override val done = "تم"
        override val editDisplayName = "تعديل الاسم"
        override val displayNameLabel = "الاسم في ديوني"
        override val nameUpdatedSuccess = "تم تحديث الاسم بنجاح"

        override val authTitleSignIn = "تسجيل الدخول"
        override val authTitleSignUp = "إنشاء حساب جديد"
        override val emailLabel = "البريد الإلكتروني"
        override val passwordLabel = "كلمة المرور"
        override val signInButton = "دخول"
        override val signUpButton = "إنشاء الحساب"
        override val needAccountPrompt = "ليس لديك حساب؟ أنشئ حساباً جديداً"
        override val alreadyHaveAccountPrompt = "لديك حساب بالفعل؟ سجل دخولك"
        override val validationEmailInvalid = "يرجى إدخال بريد إلكتروني صالح"
        override val validationPasswordShort = "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
        override val signInWithGoogle = "متابعة باستخدام Google"
        override val googleSignInFailed = "تعذر تسجيل الدخول عبر Google"
        override val googleSignInCancelled = "تم إلغاء تسجيل الدخول عبر Google"
        override val orDivider = "أو"

        override val verifyEmailTitle = "تأكيد البريد الإلكتروني"
        override val verifyEmailSubtitle = "لقد أرسلنا رابط تحقق إلى بريدك الإلكتروني:"
        override val verifyEmailInstructions = "يرجى فتح بريدك الإلكتروني والنقر على رابط التأكيد لتفعيل حسابك ومتابعة استخدام التطبيق."
        override val verifyEmailCheckButton = "تحديث حالة التحقق"
        override val verifyEmailResendButton = "إعادة إرسال رابط التأكيد"
        override val verifyEmailNotVerifiedYet = "لم يتم تأكيد البريد بعد. يرجى مراجعة صندوق الوارد والبريد غير الهام والنقر على الرابط."
        override val verifyEmailSentSuccess = "تم إرسال رابط التأكيد بنجاح إلى بريدك الإلكتروني."

        override val contactsPermissionDeniedTitle = "إذن جهات الاتصال مطلوب"
        override val contactsPermissionDeniedMessage = "يتطلب استيراد الاسم ورقم الهاتف إذناً للوصول إلى جهات الاتصال. يمكنك منح الإذن للمتابعة."
        override val openSettingsButton = "فتح إعدادات التطبيق"

        override val statusActive = "قائم"
        override val statusPartiallyPaid = "مسدد جزئيًا"
        override val statusPaid = "مسدد"

        override val snackbarPersonAdded = "تمت إضافة العميل بنجاح"
        override val snackbarPersonUpdated = "تم تحديث بيانات العميل بنجاح"
        override val snackbarPersonDeleted = "تم حذف العميل من السجلات النشطة"
        override val snackbarTxRecorded = "تم تسجيل العملية بنجاح"
        override val snackbarTxUpdated = "تم تحديث المعاملة بنجاح"
        override val snackbarTxDeleted = "تم حذف المعاملة"
        override val snackbarDebtNotFound = "هذا الدين لم يعد موجوداً"
        override val snackbarPaymentRecorded = "تم تسجيل السداد بنجاح"
        override val snackbarSignedOut = "تم تسجيل الخروج"
        override val snackbarSignedIn = "تم تسجيل الدخول بنجاح"
        override val snackbarAccountCreated = "تم إنشاء الحساب بنجاح!"

        override val notificationChannelName = "تذكيرات سداد الديون"
        override val notificationChannelDescription = "إشعارات محلية لمواعيد سداد الديون الشخصية القادمة"
        override val notificationDefaultContact = "جهة اتصال"
        override val notificationTitleBorrowed = "موعد سداد دين: %s"
        override val notificationTitleLent = "موعد استحقاق دين: %s"
        override val notificationBodyBorrowed = "أنت مدين بمبلغ %1\$s لصالح %2\$s، موعد السداد %3\$s."
        override val notificationBodyLent = "مستحق لك مبلغ %2\$s من %1\$s، موعد السداد %3\$s."

        // Group A — Font size section
        override val fontSizeSectionTitle = "حجم الخط"
        override val fontSizeSmall = "صغير"
        override val fontSizeMedium = "متوسط"
        override val fontSizeLarge = "كبير"

        // Group B — Guest mode & account required
        override val guestModeTitle = "وضع الضيف"
        override val guestModeSubtitle = "أنت تتصفح التطبيق حالياً بصفة ضيف"
        override val guestSignInOrCreate = "تسجيل الدخول أو إنشاء حساب"
        override val guestSyncUnavailable = "المزامنة السحابية غير متوفرة في وضع الضيف"
        override val guestSyncUnavailableShort = "غير متاح في وضع الضيف (سجل الدخول للمزامنة)"
        override val guestAccountRequiredTitle = "يلزم إنشاء حساب لحفظ البيانات"
        override val guestAccountRequiredMessage = "لحفظ بيانات الديون والمعاملات وجهات الاتصال ولضمان بقائها متاحة، يرجى تسجيل الدخول أو إنشاء حساب."

        // Group C — Common buttons
        override val buttonSignUp = "إنشاء حساب"
        override val buttonSignIn = "تسجيل الدخول"
        override val buttonSkipNow = "تخطي الآن"
        override val buttonEnterApp = "دخول إلى التطبيق"
        override val buttonOK = "حسناً"
        override val buttonLater = "لاحقًا"
        override val buttonLinkGoogle = "ربط حساب Google الجديد"

        // Group D — Email & password management
        override val emailChangeUnifiedTitle = "تغيير البريد وحساب Google المرتبط"
        override val emailChangeStandardTitle = "تغيير البريد الإلكتروني"
        override val emailCurrentLabel = "البريد الإلكتروني الحالي:"
        override val emailNewLabel = "البريد الإلكتروني الجديد"
        override val emailNotSet = "غير محدد"
        override val emailPendingBadge = "قيد تأكيد التحقق: %s"
        override val emailVerificationSentTitle = "تم إرسال رابط التأكيد"
        override val emailChangeExplainerUnified = "سيتم تغيير بريد تسجيل الدخول واستبدال حساب Google المرتبط معاً في عملية موحدة."
        override val emailChangePendingTitle = "يوجد طلب تأكيد قيد الانتظار"
        override val emailChangePendingNotConfirmed = "لم يتم تأكيد الرابط بعد في البريد الوارد. يرجى فتح الرابط أولاً ثم المحاولة مجدداً."
        override val emailChangeCancelPending = "إلغاء الطلب"
        override val emailChangeCheckNow = "تحقق الآن"
        override val emailChangeCheckAndLinkGoogle = "تحقق وأكمل ربط Google"
        override val emailChangeConfirmPassword = "لتأكيد تغيير البريد، يرجى إدخال كلمة المرور الحالية:"
        override val emailChangeGoogleReauthInstruction = "سيتم تأكيد هويتك عبر حساب Google المرتبط لإتمام تغيير البريد الإلكتروني."
        override val emailChangeConfirmAndChange = "تأكيد وتغيير الحساب"
        override val emailChangeUpdate = "تحديث البريد"

        // Group E — Password management
        override val passwordManageTitleChange = "تغيير كلمة المرور"
        override val passwordManageTitleCreate = "إنشاء كلمة مرور"
        override val passwordCurrentLabel = "كلمة المرور الحالية"
        override val passwordNewLabel = "كلمة المرور الجديدة (6 أحرف فأكثر)"
        override val passwordConfirmLabel = "تأكيد كلمة المرور الجديدة"
        override val passwordCreateExplainer = "أدخل كلمة مرور لحسابك لتتمكن من تسجيل الدخول بها بالإضافة إلى تسجيل الدخول عبر Google."
        override val passwordChangePrompt = "يرجى إدخال كلمة المرور الحالية وكلمة المرور الجديدة لحسابك:"
        override val passwordSave = "حفظ كلمة المرور"
        override val passwordCreate = "إنشاء كلمة المرور"
        override val passwordChangeAction = "تغيير كلمة المرور"

        // Group F — Delete account
        override val deleteAccountTitle = "حذف الحساب نهائياً"
        override val deleteAccountWarning = "سيتم حذف حسابك وجميع البيانات المرتبطة به نهائياً (جهات الاتصال، سجل الديون، والدفعات)."
        override val deleteAccountGoogleReauthHeader = "تأكيد الهوية باستخدام Google"
        override val deleteAccountGoogleReauthInstructions = "لحماية أمان حسابك، يلزم تأكيد الهوية عبر حساب Google الخاص بك للمتابعة."
        override val deleteAccountPasswordReauthInstructions = "لحماية أمان حسابك، يرجى إدخال كلمة المرور الخاصة بك لتأكيد حذف الحساب نهائياً:"
        override val deleteAccountConfirmGoogle = "تأكيد وحذف الحساب نهائياً"
        override val deleteAccountButton = "حذف الحساب"

        // Group G — Unified account & Google linking
        override val emailConfirmedTitle = "تم تأكيد البريد الإلكتروني"
        override val confirmGoogleLinkTitle = "تم تأكيد البريد الإلكتروني"
        override val confirmGoogleLinkMessage = "تم تأكيد بريدك الإلكتروني الجديد بنجاح. بقيت خطوة واحدة لإكمال تغيير الحساب: يجب الآن ربط حساب Duyuni بحساب Google الجديد."
        override val confirmGoogleLinkNewEmailLabel = "البريد الإلكتروني الجديد:"
        override val unifiedEmailConfirmedLoginMessage = "تم تحديث بريد حساب Duyuni بنجاح. لتكملة تغيير الحساب، سجّل الدخول باستخدام بريدك الإلكتروني الجديد."
        override val unifiedEmailConfirmedLoginAction = "تسجيل الدخول بالبريد الجديد"

        // Group H — Google account unlinked dialog
        override val googleUnlinkedTitle = "حساب Google غير مرتبط"
        override val googleUnlinkedMessage = "حساب Google هذا غير مرتبط بحساب Duyuni. هل تريد إنشاء حساب جديد؟"
        override val googleUnlinkedCreate = "إنشاء حساب"
        override val googleUnlinkedCancel = "إلغاء"

        // Group I — Google replacement dialog
        override val replaceGoogleTitle = "استبدال حساب Google المرتبط"
        override val replaceGoogleExplanation = "سيتم ربط حساب Google الجديد بنفس حسابك الحالي (نفس الـ UID) دون إنشاء حساب جديد."
        override val replaceGoogleEmailWarning = "البريد الإلكتروني المعتمد للحساب:\n%s\n\nيجب اختيار حساب Google المطابق لهذا البريد."
        override val replaceGooglePasswordLabel = "كلمة مرور الحساب الحالية"
        override val replaceGoogleInProgress = "جارٍ التحقق والربط..."
        override val replaceGoogleContinue = "متابعة واختيار حساب Google"
        override val replaceGoogleSuccess = "تم بنجاح"

        // Group J — Error & validation messages
        override val errorEmailRequired = "يرجى إدخال البريد الإلكتروني الجديد"
        override val errorEmailInvalid = "صيغة البريد الإلكتروني غير صحيحة"
        override val errorPasswordRequired = "يرجى إدخال كلمة المرور الحالية"
        override val errorPasswordTooShort = "يجب أن تتكون كلمة المرور الجديدة من 6 أحرف على الأقل"
        override val errorPasswordMismatch = "كلمتا المرور غير متطابقتين"
        override val errorEmailInUse = "هذا البريد الإلكتروني مستخدم بالفعل بحساب آخر"
        override val errorWrongPassword = "كلمة المرور الحالية غير صحيحة"
        override val errorWeakPassword = "كلمة المرور ضعيفة. يرجى اختيار كلمة مرور أقوى"
        override val errorOperationCancelled = "تم إلغاء العملية"
        override val errorGenericEmail = "حدث خطأ أثناء تحديث البريد الإلكتروني"
        override val errorGenericAccountChange = "حدث خطأ أثناء بدء تغيير الحساب"
        override val errorGenericPassword = "حدث خطأ أثناء حفظ كلمة المرور"
        override val errorGenericDelete = "حدث خطأ أثناء محاولة حذف الحساب. يرجى المحاولة مرة أخرى."
        override val errorGoogleSignInCancelled = "تم إلغاء تأكيد الهوية عبر Google ولم يتم حذف الحساب."
        override val errorGoogleSignInFailed = "فشل تأكيد الهوية عبر Google. يرجى المحاولة مرة أخرى."
        override val errorGoogleReplaceFailed = "فشلت عملية استبدال حساب Google"

        // Group K — Success snackbars
        override val successSyncComplete = "تمت المزامنة بنجاح"
        override val successUnifiedChangeLinkSent = "تم إرسال رابط تأكيد التغيير إلى بريدك الجديد"
        override val successEmailVerifiedSent = "تم إرسال رابط التحقق إلى البريد الجديد. بعد تأكيد الرابط، اضغط لمتابعة ربط Google."
        override val successEmailChanged = "تم تغيير البريد الإلكتروني وحساب Google بنجاح."
        override val successEmailUpdated = "تم تحديث البريد الإلكتروني بنجاح"
        override val successEmailConfirmedAndUpdated = "تم تأكيد وتحديث البريد الإلكتروني بنجاح"
        override val successPasswordChanged = "تم تغيير كلمة المرور بنجاح"
        override val successPasswordCreated = "تم إنشاء كلمة المرور بنجاح"
        override val successGoogleLinked = "تم ربط حساب Google الجديد بالحساب الحالي بنجاح"
        override val successAccountDeleted = "تم حذف الحساب نهائياً بنجاح"

        // Group L — Error snackbars
        override val errorSyncFailed = "تعذر إتمام المزامنة: %s"
        override val snackbarSyncDeferredRetry = "تأجلت المزامنة بسبب ضعف الشبكة. ستُعاد المحاولة تلقائياً."
        override val errorSignInFailed = "فشل تسجيل الدخول. يرجى التحقق من البيانات."
        override val errorSignUpFailed = "فشل إنشاء الحساب"
        override val errorGenericAuth = "حدث خطأ غير متوقع أثناء المصادقة. يرجى المحاولة مرة أخرى."
        override val errorUnifiedLinkFailed = "فشل استكمال ربط حساب Google الجديد"
        override val errorTransactionDeleteFailed = "فشل حذف المعاملة"
        override val debtErrorUnexpected = "حدث خطأ غير متوقع. يرجى المحاولة مرة أخرى."
        override val debtErrorFirstNameEmpty = "لا يمكن ترك الاسم الأول فارغاً."
        override val debtErrorDuplicatePhone = "يوجد شخص آخر بنفس رقم الهاتف في جهات اتصالك."
        override val debtErrorRecordNotFound = "السجل لم يعد موجوداً."
        override val debtErrorAmountPositive = "يجب أن يكون المبلغ أكبر من صفر."
        override val debtErrorPersonRequired = "يرجى اختيار شخص."
        override val debtErrorAmountBelowRepaid = "لا يمكن أن يكون المبلغ أقل من المبلغ المسدد بالفعل."
        override val debtErrorMoveToArchivedOrDeleted = "لا يمكن نقل المعاملة إلى عميل مؤرشف أو محذوف."
        override val debtErrorRepaymentPositive = "يجب أن يكون مبلغ الدفعة أكبر من صفر."
        override val debtErrorTransactionNotFound = "تعذر العثور على المعاملة."
        override val debtErrorRepaymentExceedsRemaining = "لا يمكن أن يتجاوز مبلغ الدفعة الرصيد المتبقي البالغ %s."

        // Group M — In-app banner & misc
        override val bannerUnifiedAccountTitle = "تغيير البريد وحساب Google المرتبط"
        override val bannerEmailVerifiedMessage = "تم تأكيد بريدك الجديد بنجاح. اضغط لإكمال ربط حساب Google الجديد."
        override val bannerEmailUnverifiedMessage = "تم إرسال رابط التحقق إلى البريد الجديد. بعد تأكيد الرابط، اضغط لمتابعة ربط Google."
        override val bannerOpenVerificationFirst = "يرجى فتح رابط التأكيد المرسل إلى بريدك الجديد أولاً."
        override val bannerLinkGoogleOrVerify = "ربط حساب Google"
        override val bannerVerifyAndContinue = "التحقق والمتابعة"

        // Group N — Multi-select & delete customer
        override val multiSelectOne = "تم تحديد عميل واحد"
        override val multiSelectTwo = "تم تحديد عميلين"
        override val multiSelectMany = "تم تحديد %d عملاء"
        override val deleteCustomerConfirmOne = "هل أنت متأكد من حذف هذا العميل؟"
        override val deleteCustomerConfirmTwo = "هل أنت متأكد من حذف عميلين؟"
        override val deleteCustomerConfirmMany = "هل أنت متأكد من حذف %d عملاء؟"
        override val deleteCustomerConsequenceOne = "سيؤدي حذف هذا العميل إلى حذف جميع المعاملات والدفعات المرتبطة به نهائياً."
        override val deleteCustomerConsequenceMany = "سيؤدي حذف العملاء المحددين إلى حذف جميع المعاملات والدفعات المرتبطة بهم نهائياً."
        override val changeEmailEditContentDescription = "تعديل البريد الإلكتروني"
        override val changePasswordEditContentDescription = "تغيير كلمة المرور"
        override val createPasswordEditContentDescription = "إنشاء كلمة مرور"

        // Group O — Email/password row titles in Settings
        override val settingsEmailRowTitle = "البريد الإلكتروني"
        override val settingsPasswordRowTitle = "كلمة المرور"
        override val settingsPasswordRowSubtitleChange = "تغيير كلمة المرور"
        override val settingsPasswordRowSubtitleCreate = "إنشاء كلمة مرور"
        override val settingsEmailRowGoogleLinkedTitle = "تغيير البريد وحساب Google المرتبط"

        // Group P — Customer archiving
        override val archiveButton = "أرشفة"
        override val restoreButton = "استعادة"
        override val archiveSelectedButton = "أرشفة المحددين"
        override val archivedCustomersTitle = "العملاء المؤرشفون"
        override val archiveCustomerDialogTitle = "أرشفة العميل"
        override val archiveConfirmSingle = "هل أنت متأكد من أرشفة هذا العميل؟"
        override val archiveConfirmTwo = "هل أنت متأكد من أرشفة عميلين؟"
        override val archiveConfirmMany = "هل أنت متأكد من أرشفة %d عملاء؟"
        override val archiveConsequenceSingle = "سيختفي هذا العميل من القائمة الرئيسية، لكن ديونه ورصيده سيبقى محسوبًا في الرصيد الصافي."
        override val archiveConsequenceMany = "سيختفي العملاء المحددون من القائمة الرئيسية، لكن ديونهم ورصيدهم سيبقى محسوبًا في الرصيد الصافي."
        override val successPersonArchived = "تم أرشفة العميل بنجاح"
        override val successPersonRestored = "تم استعادة العميل بنجاح"
        override val successPeopleArchived = "تم أرشفة العملاء المحددين بنجاح"
        override val successPeopleRestored = "تم استعادة العملاء المحددين بنجاح"
        override val errorArchiveFailed = "فشل أرشفة العميل"
        override val errorRestoreFailed = "فشل استعادة العميل"
        override val archivedCustomersEmpty = "لا يوجد عملاء مؤرشفون"
        override val archivedCustomersEmptyHint = "العملاء الذين تؤرشفهم سيظهرون هنا."
        override val restoreCustomerDialogTitle = "استعادة العميل"
        override val restoreConfirmSingle = "هل أنت متأكد من استعادة هذا العميل؟"
        override val restoreConsequenceSingle = "ستتم إعادة العميل وسجلاته إلى القوائم النشطة."

        // Group Q — In-app update
        override val aboutSectionTitle = "حول التطبيق"
        override val currentVersionLabel = "الإصدار: %s" // format: %s
        override val checkForUpdates = "التحقق من وجود تحديث"
        override val checkingForUpdates = "جارٍ التحقق..."
        override val appUpToDate = "التطبيق محدث إلى آخر إصدار"
        override val updateAvailable = "تحديث جديد متوفر: %s" // format: %s
        override val updateNow = "تحديث الآن"
        override val downloadingUpdate = "جارٍ التنزيل... (%d%%)" // format: %d
        override val installUpdate = "تثبيت التحديث"
        override val updateError = "تعذر التحقق أو التنزيل"
        override val updateAvailableDialogTitle = "تحديث جديد متوفر"
        override val updateAvailableDialogMessage = "الإصدار الجديد: %s\n\nهل تريد التحديث الآن؟"

        // Group R — App Lock
        override val appLockScreenTitle = "قفل التطبيق"
        override val appLockEnterPinPrompt = "أدخل الرمز المكون من 4 أرقام"
        override val appLockWrongPin = "رمز غير صحيح. المحاولات المتبقية: %d" // format: %d
        override val appLockLockedOut = "تم تجاوز عدد المحاولات. حاول بعد %d دقيقة، أو أعد التعيين عبر حسابك." // format: %d
        override val appLockForgotPin = "نسيت الرمز؟"
        override val appLockResetViaAccount = "إعادة التعيين عبر الحساب"
        override val appLockResetDialogBody = "لإعادة تعيين رمز قفل التطبيق، ستحتاج إلى تأكيد هويتك عبر حسابك. بعد التحقق يمكنك تعيين رمز PIN جديد."
        override val appLockResetConfirmButton = "تحقق من الحساب"
        override val appLockSetPinTitle = "تعيين رمز PIN"
        override val appLockConfirmPinTitle = "تأكيد رمز PIN"
        override val appLockEnterNewPin = "أدخل رمزًا جديدًا من 4 أرقام"
        override val appLockReenterPin = "أعد إدخال الرمز للتأكيد"
        override val appLockPinMismatch = "الرمزان غير متطابقين"
        override val appLockPinTooSimple = "هذا الرمز سهل التخمين. تجنّب الأرقام المتكررة أو المتسلسلة."
        override val appLockPinSetSuccess = "تم تعيين رمز PIN بنجاح"
        override val appLockRecoveryTitle = "استعادة رمز PIN"
        override val appLockRecoveryPrompt = "أعد تأكيد هويتك لتعيين رمز جديد"
        override val appLockRecoveryPasswordPrompt = "أدخل كلمة مرور حسابك لتأكيد هويتك :"
        override val appLockRecoveryGooglePrompt = "أعد المصادقة باستخدام حساب Google لتأكيد هويتك للمتابعة."
        override val appLockRecoveryFailed = "فشلت إعادة المصادقة. يرجى المحاولة مرة أخرى."
        override val appLockVerifyIdentity = "تأكيد الهوية"
        override val appLockSectionTitle = "قفل التطبيق"
        override val appLockEnableLabel = "تفعيل قفل التطبيق"
        override val appLockEnableSubtitle = "يُقفل التطبيق تلقائيًا بعد دقيقة من عدم الاستخدام"
        override val appLockChangePin = "تغيير الرمز"
        override val appLockVerifyCurrentPin = "أدخل الرمز الحالي"
        override val appLockPinWrong = "رمز غير صحيح"

        // Group S — Privacy
        override val privacyHideBalances = "إخفاء المبالغ"
        override val privacyShowBalances = "إظهار المبالغ"

        // Group T — Multi-Currency
        override val currencyLabel = "العملة"
        override val currencyDzd = "دج (دينار جزائري)"
        override val currencyEur = "EUR (يورو €)"
        override val currencyUsd = "USD (دولار $)"

        // Group U — Accessibility contentDescriptions
        override val duyuniLogoContentDescription = "شعار ديوني"
        override val backspaceContentDescription = "مسح"
        override val showPassword = "إظهار كلمة المرور"
        override val hidePassword = "إخفاء كلمة المرور"
        override val moreOptions = "خيارات إضافية"
        override val appLockPinDigitsEntered = "تم إدخال %1\$d من %2\$d أرقام"

        // Group V — AuthManager localized error messages
        override val authErrorFirebaseNotInitialized = "جلسة مصادقة Firebase غير متوفرة. يرجى تسجيل الدخول مجدداً."
        override val authErrorNoActiveSession = "لا توجد جلسة مستخدم نشطة"
        override val authErrorNewEmailSameAsCurrent = "البريد الإلكتروني الجديد مطابق للبريد الحالي"
        override val authErrorGoogleOnlyAccountUseGoogle = "هذا الحساب مسجل بواسطة Google ولا يحتوي على كلمة مرور. يرجى استخدام حساب Google لتحديث البريد."
        override val authErrorEmailUpdateRequestFailed = "فشل إرسال طلب تحديث البريد الإلكتروني"
        override val authErrorRequiresRecentLogin = "انتهت صلاحية الجلسة، يرجى إعادة تسجيل الدخول لتأكيد الهوية"
        override val authErrorUserNotFound = "لم يتم العثور على حساب المستخدم"
        override val authErrorTooManyRequests = "تم حظر الطلبات مؤقتاً بسبب كثرة المحاولات. يرجى الانتظار والمحاولة لاحقاً"
        override val authErrorOperationNotAllowed = "عملية تحديث البريد غير مفعلة في إعدادات Firebase Console"
        override val authErrorNetworkError = "تعذر الاتصال بالشبكة، يرجى التحقق من اتصالك بالإنترنت"
        override val authErrorEmailVerificationSendFailed = "فشل إرسال رابط تأكيد التحديث: %s"
        override val authErrorUserReloadFailed = "فشل تحديث بيانات المستخدم من الخادم"
        override val authErrorNoEmailAssociated = "لا يوجد بريد إلكتروني مرتبط بالحساب"
        override val authErrorAccountCreationCancelled = "تم إلغاء إنشاء حساب جديد"
        override val authErrorAccountCancelledDeleteFailed = "تم إلغاء إنشاء الحساب ولكن تعذر حذف حساب Firebase الجديد: %s"
        override val authErrorPasswordConfirmationRequired = "يرجى إدخال كلمة المرور لتأكيد الهوية"
        override val authErrorPasswordReauthFailed = "فشل تأكيد كلمة المرور الحالية"
        override val authErrorNoPendingAccountChange = "لا توجد عملية تغيير حساب قيد الانتظار"
        override val authErrorInvalidGoogleCredentialType = "نوع بيانات اعتماد Google غير صالح"
        override val authErrorGooglePickerCancelled = "تم إلغاء اختيار حساب Google من قبل المستخدم"
        override val authErrorGoogleCredentialFetchFailed = "تعذر الحصول على اعتماد Google: %s"
        override val authErrorGoogleCredentialBuildFailed = "فشل إنشاء بيانات اعتماد Google: %s"
        override val authErrorUnifiedGoogleEmailMismatch = "بريد حساب Google المختار (%1\$s) لا يطابق البريد المؤكد للعملية (%2\$s). يرجى اختيار حساب Google المطابق حصراً."
        override val authErrorUnifiedUnlinkOldGoogleFailed = "فشل فك ارتباط حساب Google القديم: %s"
        override val authErrorInvalidUserSessionForUnlink = "جلسة المستخدم غير صالحة لفك ارتباط Google"
        override val authErrorNoUserForLinking = "لا يتوفر كائن مستخدم لتنفيذ عملية الربط"
        override val authErrorUnifiedGoogleAlreadyLinkedToOther = "حساب Google المختار مرتبط بالفعل بحساب Duyuni آخر ولا يمكن دمجه. تم الإبقاء على حسابك بكلمة المرور بالبريد الجديد (%s)."
        override val authErrorUnifiedNetworkLinkFailed = "تعذر الاتصال بالشبكة لإتمام ربط حساب Google الجديد. حسابك متاح بكلمة المرور، ويمكنك إعادة المحاولة لاحقاً."
        override val authErrorUnifiedLinkFailedDetail = "تعذر إتمام ربط حساب Google: %s"
        override val authErrorUnifiedUidMismatch = "خطأ حرج: تغير معرّف الحساب بعد الربط"
        override val authErrorUnifiedGoogleProviderMissingAfterLink = "فشل التحقق: مزود Google غير موجود بعد عملية الربط"
        override val authErrorUnifiedLinkedGoogleEmailMismatch = "بريد مزود Google المرتبط (%1\$s) لا يطابق بريد حساب Google الجديد (%2\$s)"
        override val authErrorUnifiedOldGoogleStillLinked = "خطأ: مزود Google القديم (%s) ما زال مرتبطاً بالحساب!"
        override val authErrorGoogleReplaceInProgress = "عملية ربط حساب Google جارية بالفعل، يرجى الانتظار"
        override val authErrorPasswordRequiredBeforeGoogleReplace = "يجب تعيين كلمة مرور للحساب أولاً قبل استبدال حساب Google"
        override val authErrorGoogleProviderNotLinked = "الحساب الحالي غير مرتبط بحساب Google"
        override val authErrorWrongPasswordCheckNewEmail = "كلمة المرور غير صحيحة، يرجى التأكد من كلمة مرور البريد الجديد"
        override val authErrorReplaceGoogleEmailMismatch = "الحساب المختار (%1\$s) لا يطابق بريد الحساب الحالي (%2\$s). يجب اختيار حساب Google المطابق للبريد الجديد حصراً."
        override val authErrorReplaceGoogleAlreadyInUse = "حساب Google الجديد (%s) مرتبط بالفعل بحساب Firebase آخر في هذا المشروع ولا يمكن ربطه تلقائياً. تم الإبقاء على تسجيل الدخول عبر البريد وكلمة المرور."
        override val authErrorGoogleProviderAlreadyLinked = "مزود Google مرتبط بالفعل بهذا الحساب."
        override val authErrorGoogleCredentialInvalidOrExpired = "بيانات اعتماد Google غير صالحة أو منتهية الصلاحية، يرجى المحاولة مرة أخرى."
        override val authErrorReplaceGoogleLinkFailedSafe = "تعذر إتمام ربط حساب Google الجديد: %s. يمكنك الاستمرار في استخدام البريد وكلمة المرور بأمان."
        override val authErrorDisplayNameEmpty = "لا يمكن أن يكون الاسم فارغاً"
        override val authErrorUnexpected = "حدث خطأ غير متوقع"
        override val authErrorCloudWipedAuthDeleteFailed = "تم حذف بياناتك السحابية، لكن تعذر حذف حساب المصادقة: %s. تمت إعادة تفعيل مزامنة بياناتك المحلية لرفعها في المزامنة القادمة. يرجى المحاولة مرة أخرى."
        override val authErrorAccountCreationFailed = "فشل إنشاء الحساب"
        override val authErrorUnsupportedCredentialType = "نوع بيانات الاعتماد غير مدعوم: %s"
        override val authErrorGoogleSignInNullUser = "فشل تسجيل الدخول عبر Google: لم يتم استرجاع بيانات المستخدم"
        override val authErrorGoogleSessionUnavailable = "جلسة Google غير متوفرة. يرجى تسجيل الدخول مجدداً."
        override val authErrorPasswordCannotBeEmpty = "لا يمكن أن تكون كلمة المرور فارغة"
        override val authErrorUserIdBlank = "معرّف المستخدم غير صالح"
        override val authErrorDeleteCloudDataTimeout = "انتهت مهلة حذف البيانات السحابية. يرجى المحاولة مرة أخرى."
        override val verifyEmailSendFailed = "فشل إرسال رسالة التحقق"
    }

    val English: AppStrings = object : AppStrings {
        override val appName = "Duyuni"
        override val brandArabic = "ديـــوني"
        override val brandLatin = "Duyuni"
        override val brandBilingual = "ديـــوني • Duyuni"
        override val privateAccount = "Private Account"
        override val signedInAs = "Signed in as"

        override val syncStatusSynced = "Synced"
        override val syncStatusSyncing = "Syncing..."
        override val syncStatusOffline = "Offline"
        override val syncStatusError = "Offline"
        override val syncStatusDeferredTimeout = "Sync deferred (network timeout)"
        override val syncNow = "Sync Now"
        override val lastSynced = "Last synced: %s"

        override val netBalance = "Net Balance"
        override val owedToYou = "Owed to you"
        override val youOwe = "You owe"
        override val activeDebtsCount = "Active debts"
        override val overdueDebtsCount = "Overdue debts"
        override val netInYourFavor = "Net balance in your favor"
        override val netYouOwe = "Net balance you owe"
        override val netBalanced = "Balanced (0 DZD)"
        override val recordLent = "Lent"
        override val recordLentSub = "Record money you lent to someone"
        override val recordBorrowed = "Borrowed"
        override val recordBorrowedSub = "Record money you borrowed from someone"

        override val overdueSectionTitle = "Overdue Repayments Alert"
        override val upcomingSectionTitle = "Upcoming Repayments"
        override val dueToday = "Due Today"
        override val dueTomorrow = "Due tomorrow"
        override val dueInDays = "Due in %d days"
        override val overdueByOneDay = "Overdue by 1 day"
        override val overdueByDays = "Overdue by %d days"
        override val noDueDateSet = "No due date set"
        override val paidInFull = "Paid in Full"

        override val searchPlaceholder = "Search by name or phone number..."
        override val clearSearch = "Clear search"
        override val peopleHeader = "Customers"
        override val noPeopleFound = "No customers yet"
        override val noPeopleFoundDesc = "Add a customer or import one from contacts to start recording money borrowed or lent."
        override val searchNoResults = "No matching contacts found"
        override val addPerson = "Add Customer"
        override val importFromContacts = "Import from Contacts"
        override val importContactSuccess = "Contact imported successfully"
        override val contactsPermissionRationale = "Select a contact to fill name and phone number automatically."

        override val lentPersonTotal = "Lent"
        override val borrowedPersonTotal = "Borrowed"
        override val netPersonBalance = "Net Balance"
        override val filterAll = "All"
        override val filterActive = "Active"
        override val filterPaid = "Paid"
        override val callPerson = "Call"
        override val smsPerson = "SMS"
        override val editPerson = "Edit Customer"
        override val deletePerson = "Delete Customer"
        override val confirmDeletePersonTitle = "Delete Customer"
        override val confirmDeletePersonMessage = "Are you sure you want to delete this customer? Their active records will be safely archived."
        override val delete = "Delete"
        override val back = "Back"
        override val addDebt = "Add Debt"
        override val recordPayment = "Record Payment"
        override val noTransactionsForPerson = "No transactions recorded for this person yet"
        override val repaymentsHistory = "Repayment History"
        override val remainingAmount = "Remaining"
        override val originalAmount = "Original Amount"
        override val repaidAmount = "Repaid"
        override val paymentOn = "Payment on %s"
        override val deleteTransactionConfirmTitle = "Delete Transaction"
        override val deleteTransactionConfirmMessage = "Are you sure you want to delete this transaction and all associated repayments?"
        override val editTransaction = "Edit Transaction"
        override val deleteTransaction = "Delete Transaction"

        override val recordNewDebtTitle = "Record New Debt"
        override val editDebtTitle = "Edit Transaction"
        override val transactionType = "Transaction Type"
        override val typeLentOption = "Lent (They owe you money)"
        override val typeBorrowedOption = "Borrowed (You owe them money)"
        override val selectPersonLabel = "Person"
        override val selectPersonPrompt = "Select a person"
        override val personNameLabel = "Person Name"
        override val orAddNewPerson = "Or enter a new name"
        override val amountLabel = "Amount (DZD)"
        override val amountPlaceholder = "e.g. 10000"
        override val transactionDateLabel = "Transaction Date"
        override val dueDateLabel = "Due Date (Optional)"
        override val noDueDateOption = "No due date set"
        override val advanceReminderLabel = "Local Reminder Before Due Date"
        override val reminderNone = "No reminder"
        override val reminderOneDay = "1 day before"
        override val reminderThreeDays = "3 days before"
        override val reminderSevenDays = "7 days before"
        override val reminderFifteenDays = "15 days before"
        override val reminderCustom = "Custom"
        override val reminderDaysUnit = "days"
        override val notesLabel = "Notes (Optional)"
        override val notesPlaceholder = "Enter any notes or details..."
        override val validationAmountRequired = "Please enter a valid amount greater than 0"
        override val validationPersonRequired = "Please select or enter a person name"
        override val validationOwnerUnavailable = "Selected owner could not be found. Please reopen or restore this customer."
        override val cancel = "Cancel"
        override val save = "Save"

        override val addPersonTitle = "Add Person"
        override val editPersonTitle = "Edit Person"
        override val firstNameLabel = "First Name *"
        override val lastNameLabel = "Last Name (Optional)"
        override val phoneNumberLabel = "Phone Number"
        override val notesOptionalLabel = "Notes (Optional)"
        override val validationFirstNameRequired = "First name is required"
        override val duplicatePhoneWarning = "A contact with this phone number already exists"

        override val recordPaymentTitle = "Record Payment"
        override val currentRemaining = "Current Remaining Amount"
        override val paymentAmountLabel = "Payment Amount (DZD)"
        override val paymentDateLabel = "Payment Date"
        override val paymentNoteLabel = "Payment Note (Optional)"
        override val confirmPayment = "Confirm Payment"
        override val fullPaymentSettledBadge = "Full Payment (Settled)"
        override val partialPaymentBadge = "Partial Repayment"
        override val validationPaymentAmountInvalid = "Please enter a valid payment amount greater than 0"
        override val validationPaymentExceedsRemaining = "Payment amount cannot exceed the remaining balance"
        override val overpaidIndicator = "Overpaid"

        override val settingsTitle = "Settings & Account"
        override val languageSectionTitle = "Application Language"
        override val langArabicOption = "العربية"
        override val langEnglishOption = "English"
        override val langFrenchOption = "Français"
        override val themeSectionTitle = "Appearance"
        override val themeLightMode = "Light Mode"
        override val themeDarkMode = "Dark Mode"
        override val accountSectionTitle = "Account"
        override val userIdLabel = "User ID:"
        override val signInForCloudSync = "Sign In for Cloud Sync"
        override val signOut = "Sign Out"
        override val signOutConfirmTitle = "Sign out?"
        override val signOutConfirmMessage = "Are you sure you want to sign out? Signing out will remove your App Lock PIN from this device."
        override val synchronizationTitle = "Synchronization"
        override val done = "Done"
        override val editDisplayName = "Edit Name"
        override val displayNameLabel = "Duyuni Display Name"
        override val nameUpdatedSuccess = "Display name updated successfully"

        override val authTitleSignIn = "Sign In"
        override val authTitleSignUp = "Create Account"
        override val emailLabel = "Email"
        override val passwordLabel = "Password"
        override val signInButton = "Sign In"
        override val signUpButton = "Create Account"
        override val needAccountPrompt = "Don't have an account? Sign up"
        override val alreadyHaveAccountPrompt = "Already have an account? Sign in"
        override val validationEmailInvalid = "Please enter a valid email address"
        override val validationPasswordShort = "Password must be at least 6 characters"
        override val signInWithGoogle = "Continue with Google"
        override val googleSignInFailed = "Google Sign-In failed"
        override val googleSignInCancelled = "Google Sign-In was cancelled"
        override val orDivider = "OR"

        override val verifyEmailTitle = "Verify Your Email"
        override val verifyEmailSubtitle = "We've sent a verification email to:"
        override val verifyEmailInstructions = "Please check your inbox and click the verification link to activate your account and access the application."
        override val verifyEmailCheckButton = "Refresh Status"
        override val verifyEmailResendButton = "Resend Verification Email"
        override val verifyEmailNotVerifiedYet = "Email not verified yet. Please check your inbox or spam folder and tap the link."
        override val verifyEmailSentSuccess = "Verification email sent successfully."

        override val contactsPermissionDeniedTitle = "Contacts Permission Required"
        override val contactsPermissionDeniedMessage = "Permission to read contacts is required to choose a contact and auto-fill details. You can grant access to continue."
        override val openSettingsButton = "Open App Settings"

        override val statusActive = "Active"
        override val statusPartiallyPaid = "Partially Paid"
        override val statusPaid = "Paid"

        override val snackbarPersonAdded = "Person added successfully"
        override val snackbarPersonUpdated = "Person updated successfully"
        override val snackbarPersonDeleted = "Person removed from active records"
        override val snackbarTxRecorded = "Transaction recorded successfully"
        override val snackbarTxUpdated = "Transaction updated successfully"
        override val snackbarTxDeleted = "Transaction removed"
        override val snackbarDebtNotFound = "This debt no longer exists"
        override val snackbarPaymentRecorded = "Payment recorded successfully"
        override val snackbarSignedOut = "Signed out"
        override val snackbarSignedIn = "Signed in successfully"
        override val snackbarAccountCreated = "Account created successfully!"

        override val notificationChannelName = "Debt Repayment Reminders"
        override val notificationChannelDescription = "Local notifications for upcoming personal debt repayments"
        override val notificationDefaultContact = "Contact"
        override val notificationTitleBorrowed = "Payment Due: %s"
        override val notificationTitleLent = "Repayment Expected: %s"
        override val notificationBodyBorrowed = "You owe %1\$s to %2\$s, due on %3\$s."
        override val notificationBodyLent = "%1\$s owes you %2\$s, expected on %3\$s."

        // Group A — Font size section
        override val fontSizeSectionTitle = "Font size"
        override val fontSizeSmall = "Small"
        override val fontSizeMedium = "Medium"
        override val fontSizeLarge = "Large"

        // Group B — Guest mode & account required
        override val guestModeTitle = "Guest Mode"
        override val guestModeSubtitle = "You are currently browsing the app as a guest"
        override val guestSignInOrCreate = "Sign in or create account"
        override val guestSyncUnavailable = "Cloud sync is not available in guest mode"
        override val guestSyncUnavailableShort = "Not available in guest mode (sign in to sync)"
        override val guestAccountRequiredTitle = "An account is required to save data"
        override val guestAccountRequiredMessage = "To save your debts, transactions, and contacts and keep them available, please sign in or create an account."

        // Group C — Common buttons
        override val buttonSignUp = "Sign up"
        override val buttonSignIn = "Sign in"
        override val buttonSkipNow = "Skip for now"
        override val buttonEnterApp = "Enter the app"
        override val buttonOK = "OK"
        override val buttonLater = "Later"
        override val buttonLinkGoogle = "Link new Google account"

        // Group D — Email & password management
        override val emailChangeUnifiedTitle = "Change email and linked Google account"
        override val emailChangeStandardTitle = "Change email"
        override val emailCurrentLabel = "Current email:"
        override val emailNewLabel = "New email"
        override val emailNotSet = "Not set"
        override val emailPendingBadge = "Pending verification: %s"
        override val emailVerificationSentTitle = "Verification link sent"
        override val emailChangeExplainerUnified = "The sign-in email will be changed and the linked Google account will be replaced together in a unified process."
        override val emailChangePendingTitle = "A verification request is pending"
        override val emailChangePendingNotConfirmed = "The link has not been confirmed in your inbox yet. Please open the link first, then try again."
        override val emailChangeCancelPending = "Cancel request"
        override val emailChangeCheckNow = "Check now"
        override val emailChangeCheckAndLinkGoogle = "Check and complete Google linking"
        override val emailChangeConfirmPassword = "To confirm the email change, please enter your current password:"
        override val emailChangeGoogleReauthInstruction = "Your identity will be verified via the linked Google account to complete the email change."
        override val emailChangeConfirmAndChange = "Confirm and change account"
        override val emailChangeUpdate = "Update email"

        // Group E — Password management
        override val passwordManageTitleChange = "Change password"
        override val passwordManageTitleCreate = "Create password"
        override val passwordCurrentLabel = "Current password"
        override val passwordNewLabel = "New password (6+ characters)"
        override val passwordConfirmLabel = "Confirm new password"
        override val passwordCreateExplainer = "Set a password for your account so you can sign in with it in addition to Google Sign-In."
        override val passwordChangePrompt = "Please enter your current and new password for your account:"
        override val passwordSave = "Save password"
        override val passwordCreate = "Create password"
        override val passwordChangeAction = "Change password"

        // Group F — Delete account
        override val deleteAccountTitle = "Permanently delete account"
        override val deleteAccountWarning = "Your account and all related data will be permanently deleted (contacts, debt records, and payments)."
        override val deleteAccountGoogleReauthHeader = "Verify identity with Google"
        override val deleteAccountGoogleReauthInstructions = "To protect your account security, identity verification via your Google account is required to continue."
        override val deleteAccountPasswordReauthInstructions = "To protect your account security, please enter your password to confirm permanent account deletion:"
        override val deleteAccountConfirmGoogle = "Confirm and permanently delete account"
        override val deleteAccountButton = "Delete account"

        // Group G — Unified account & Google linking
        override val emailConfirmedTitle = "Email confirmed"
        override val confirmGoogleLinkTitle = "Email confirmed"
        override val confirmGoogleLinkMessage = "Your new email was successfully confirmed. One step remains to complete the account change: Duyuni must now be linked to the new Google account."
        override val confirmGoogleLinkNewEmailLabel = "New email:"
        override val unifiedEmailConfirmedLoginMessage = "Your Duyuni account email was successfully updated. To complete the account change, sign in using your new email."
        override val unifiedEmailConfirmedLoginAction = "Sign in with new email"

        // Group H — Google account unlinked dialog
        override val googleUnlinkedTitle = "Google account not linked"
        override val googleUnlinkedMessage = "This Google account is not linked to a Duyuni account. Do you want to create a new account?"
        override val googleUnlinkedCreate = "Create account"
        override val googleUnlinkedCancel = "Cancel"

        // Group I — Google replacement dialog
        override val replaceGoogleTitle = "Replace linked Google account"
        override val replaceGoogleExplanation = "The new Google account will be linked to your current account (same UID) without creating a new account."
        override val replaceGoogleEmailWarning = "Authorized email for the account:\n%s\n\nYou must select the Google account matching this email."
        override val replaceGooglePasswordLabel = "Current account password"
        override val replaceGoogleInProgress = "Verifying and linking..."
        override val replaceGoogleContinue = "Continue and select Google account"
        override val replaceGoogleSuccess = "Success"

        // Group J — Error & validation messages
        override val errorEmailRequired = "Please enter the new email"
        override val errorEmailInvalid = "Invalid email format"
        override val errorPasswordRequired = "Please enter your current password"
        override val errorPasswordTooShort = "New password must be at least 6 characters"
        override val errorPasswordMismatch = "Passwords do not match"
        override val errorEmailInUse = "This email is already used by another account"
        override val errorWrongPassword = "Current password is incorrect"
        override val errorWeakPassword = "Weak password. Please choose a stronger one"
        override val errorOperationCancelled = "Operation cancelled"
        override val errorGenericEmail = "An error occurred while updating the email"
        override val errorGenericAccountChange = "An error occurred while starting the account change"
        override val errorGenericPassword = "An error occurred while saving the password"
        override val errorGenericDelete = "An error occurred while trying to delete the account. Please try again."
        override val errorGoogleSignInCancelled = "Google identity verification was cancelled and the account was not deleted."
        override val errorGoogleSignInFailed = "Google identity verification failed. Please try again."
        override val errorGoogleReplaceFailed = "Failed to replace Google account"

        // Group K — Success snackbars
        override val successSyncComplete = "Sync completed successfully"
        override val successUnifiedChangeLinkSent = "A change-confirmation link was sent to your new email"
        override val successEmailVerifiedSent = "Verification link was sent to the new email. After confirming the link, tap to continue Google linking."
        override val successEmailChanged = "Email and Google account changed successfully."
        override val successEmailUpdated = "Email updated successfully"
        override val successEmailConfirmedAndUpdated = "Email confirmed and updated successfully"
        override val successPasswordChanged = "Password changed successfully"
        override val successPasswordCreated = "Password created successfully"
        override val successGoogleLinked = "New Google account linked to the current account successfully"
        override val successAccountDeleted = "Account permanently deleted successfully"

        // Group L — Error snackbars
        override val errorSyncFailed = "Sync failed: %s"
        override val snackbarSyncDeferredRetry = "Sync deferred due to network. Will retry."
        override val errorSignInFailed = "Sign-in failed. Please check your credentials."
        override val errorSignUpFailed = "Sign-up failed"
        override val errorGenericAuth = "An unexpected authentication error occurred. Please try again."
        override val errorUnifiedLinkFailed = "Failed to complete linking the new Google account"
        override val errorTransactionDeleteFailed = "Failed to delete transaction"
        override val debtErrorUnexpected = "An unexpected error occurred. Please try again."
        override val debtErrorFirstNameEmpty = "First name cannot be empty."
        override val debtErrorDuplicatePhone = "A person with this phone number already exists in your contacts."
        override val debtErrorRecordNotFound = "Record no longer exists."
        override val debtErrorAmountPositive = "Amount must be greater than zero."
        override val debtErrorPersonRequired = "Please select a person."
        override val debtErrorAmountBelowRepaid = "Amount cannot be less than already repaid amount."
        override val debtErrorMoveToArchivedOrDeleted = "Cannot move transaction to an archived or deleted person."
        override val debtErrorRepaymentPositive = "Repayment amount must be greater than zero."
        override val debtErrorTransactionNotFound = "Transaction not found."
        override val debtErrorRepaymentExceedsRemaining = "Repayment amount cannot exceed remaining balance of %s."

        // Group M — In-app banner & misc
        override val bannerUnifiedAccountTitle = "Change email and linked Google account"
        override val bannerEmailVerifiedMessage = "Your new email was confirmed successfully. Tap to complete linking the new Google account."
        override val bannerEmailUnverifiedMessage = "Verification link was sent to the new email. After confirming the link, tap to continue Google linking."
        override val bannerOpenVerificationFirst = "Please open the verification link sent to your new email first."
        override val bannerLinkGoogleOrVerify = "Link Google account"
        override val bannerVerifyAndContinue = "Verify and continue"

        // Group N — Multi-select & delete customer
        override val multiSelectOne = "1 customer selected"
        override val multiSelectTwo = "2 customers selected"
        override val multiSelectMany = "%d customers selected"
        override val deleteCustomerConfirmOne = "Are you sure you want to delete this customer?"
        override val deleteCustomerConfirmTwo = "Are you sure you want to delete 2 customers?"
        override val deleteCustomerConfirmMany = "Are you sure you want to delete %d customers?"
        override val deleteCustomerConsequenceOne = "Deleting this customer will permanently delete all associated transactions and payments."
        override val deleteCustomerConsequenceMany = "Deleting the selected customers will permanently delete all associated transactions and payments."
        override val changeEmailEditContentDescription = "Edit email"
        override val changePasswordEditContentDescription = "Change password"
        override val createPasswordEditContentDescription = "Create password"

        // Group O — Email/password row titles in Settings
        override val settingsEmailRowTitle = "Email"
        override val settingsPasswordRowTitle = "Password"
        override val settingsPasswordRowSubtitleChange = "Change password"
        override val settingsPasswordRowSubtitleCreate = "Create password"
        override val settingsEmailRowGoogleLinkedTitle = "Change email and linked Google account"

        // Group P — Customer archiving
        override val archiveButton = "Archive"
        override val restoreButton = "Restore"
        override val archiveSelectedButton = "Archive selected"
        override val archivedCustomersTitle = "Archived Customers"
        override val archiveCustomerDialogTitle = "Archive Customer"
        override val archiveConfirmSingle = "Are you sure you want to archive this customer?"
        override val archiveConfirmTwo = "Are you sure you want to archive 2 customers?"
        override val archiveConfirmMany = "Are you sure you want to archive %d customers?"
        override val archiveConsequenceSingle = "This customer will be hidden from the main list, but their debts and balance will still be counted in the net balance."
        override val archiveConsequenceMany = "The selected customers will be hidden from the main list, but their debts and balance will still be counted in the net balance."
        override val successPersonArchived = "Customer archived successfully"
        override val successPersonRestored = "Customer restored successfully"
        override val successPeopleArchived = "Selected customers archived successfully"
        override val successPeopleRestored = "Selected customers restored successfully"
        override val errorArchiveFailed = "Failed to archive customer"
        override val errorRestoreFailed = "Failed to restore customer"
        override val archivedCustomersEmpty = "No archived customers"
        override val archivedCustomersEmptyHint = "Customers you archive will appear here."
        override val restoreCustomerDialogTitle = "Restore Customer"
        override val restoreConfirmSingle = "Are you sure you want to restore this customer?"
        override val restoreConsequenceSingle = "The customer and their records will be restored to active lists."

        // Group Q — In-app update
        override val aboutSectionTitle = "About App"
        override val currentVersionLabel = "Version: %s" // format: %s
        override val checkForUpdates = "Check for updates"
        override val checkingForUpdates = "Checking for updates..."
        override val appUpToDate = "You are using the latest version"
        override val updateAvailable = "New version available: %s" // format: %s
        override val updateNow = "Update now"
        override val downloadingUpdate = "Downloading... (%d%%)" // format: %d
        override val installUpdate = "Install update"
        override val updateError = "Unable to check or download update"
        override val updateAvailableDialogTitle = "Update Available"
        override val updateAvailableDialogMessage = "New version: %s\n\nDo you want to update now?"

        // Group R — App Lock
        override val appLockScreenTitle = "App Lock"
        override val appLockEnterPinPrompt = "Enter your 4-digit PIN"
        override val appLockWrongPin = "Wrong PIN. Attempts remaining: %d" // format: %d
        override val appLockLockedOut = "Too many attempts. Try again in %d minutes, or reset via your account." // format: %d
        override val appLockForgotPin = "Forgot PIN?"
        override val appLockResetViaAccount = "Reset via account"
        override val appLockResetDialogBody = "To reset your App Lock PIN, verify your identity with your account. After verification, you can choose a new PIN."
        override val appLockResetConfirmButton = "Verify account"
        override val appLockSetPinTitle = "Set PIN"
        override val appLockConfirmPinTitle = "Confirm PIN"
        override val appLockEnterNewPin = "Enter a new 4-digit PIN"
        override val appLockReenterPin = "Re-enter the PIN to confirm"
        override val appLockPinMismatch = "PINs do not match"
        override val appLockPinTooSimple = "This PIN is too easy to guess. Avoid repeated or sequential digits."
        override val appLockPinSetSuccess = "PIN set successfully"
        override val appLockRecoveryTitle = "Recover PIN"
        override val appLockRecoveryPrompt = "Verify your identity to set a new PIN"
        override val appLockRecoveryPasswordPrompt = "Enter your account password to verify your identity:"
        override val appLockRecoveryGooglePrompt = "Re-authenticate with Google to verify your identity to continue."
        override val appLockRecoveryFailed = "Re-authentication failed. Please try again."
        override val appLockVerifyIdentity = "Verify Identity"
        override val appLockSectionTitle = "App Lock"
        override val appLockEnableLabel = "Enable App Lock"
        override val appLockEnableSubtitle = "Locks the app automatically after 1 minute in background"
        override val appLockChangePin = "Change PIN"
        override val appLockVerifyCurrentPin = "Enter current PIN"
        override val appLockPinWrong = "Wrong PIN"

        // Group S — Privacy
        override val privacyHideBalances = "Hide amounts"
        override val privacyShowBalances = "Show amounts"

        // Group T — Multi-Currency
        override val currencyLabel = "Currency"
        override val currencyDzd = "DZD (Algerian Dinar)"
        override val currencyEur = "EUR (Euro €)"
        override val currencyUsd = "USD (Dollar $)"

        // Group U — Accessibility contentDescriptions
        override val duyuniLogoContentDescription = "Duyuni Logo"
        override val backspaceContentDescription = "Backspace"
        override val showPassword = "Show password"
        override val hidePassword = "Hide password"
        override val moreOptions = "More options"
        override val appLockPinDigitsEntered = "%1\$d of %2\$d digits entered"

        // Group V — AuthManager localized error messages
        override val authErrorFirebaseNotInitialized = "Firebase authentication session unavailable. Please sign in again."
        override val authErrorNoActiveSession = "No active user session"
        override val authErrorNewEmailSameAsCurrent = "The new email matches your current email"
        override val authErrorGoogleOnlyAccountUseGoogle = "This account is signed in with Google and has no password. Please use Google to update your email."
        override val authErrorEmailUpdateRequestFailed = "Failed to send email update request"
        override val authErrorRequiresRecentLogin = "Your session expired. Please sign in again to verify your identity."
        override val authErrorUserNotFound = "User account not found"
        override val authErrorTooManyRequests = "Requests temporarily blocked due to too many attempts. Please wait and try again later."
        override val authErrorOperationNotAllowed = "Email update is not enabled in Firebase Console settings"
        override val authErrorNetworkError = "Network connection failed. Please check your internet connection."
        override val authErrorEmailVerificationSendFailed = "Failed to send verification link: %s"
        override val authErrorUserReloadFailed = "Failed to refresh user data from server"
        override val authErrorNoEmailAssociated = "No email address is associated with this account"
        override val authErrorAccountCreationCancelled = "New account creation cancelled"
        override val authErrorAccountCancelledDeleteFailed = "Account creation was cancelled, but deleting the new Firebase account failed: %s"
        override val authErrorPasswordConfirmationRequired = "Please enter your password to verify identity"
        override val authErrorPasswordReauthFailed = "Failed to verify current password"
        override val authErrorNoPendingAccountChange = "No pending account change operation"
        override val authErrorInvalidGoogleCredentialType = "Invalid Google credential type"
        override val authErrorGooglePickerCancelled = "Google account selection was cancelled"
        override val authErrorGoogleCredentialFetchFailed = "Could not obtain Google credential: %s"
        override val authErrorGoogleCredentialBuildFailed = "Failed to build Google credential: %s"
        override val authErrorUnifiedGoogleEmailMismatch = "Selected Google account (%1\$s) does not match the confirmed email (%2\$s). Please select only the matching Google account."
        override val authErrorUnifiedUnlinkOldGoogleFailed = "Failed to unlink old Google account: %s"
        override val authErrorInvalidUserSessionForUnlink = "Invalid user session for unlinking Google"
        override val authErrorNoUserForLinking = "No user available to perform linking"
        override val authErrorUnifiedGoogleAlreadyLinkedToOther = "Selected Google account is already linked to another Duyuni account and cannot be merged. Your account remains active with password on the new email (%s)."
        override val authErrorUnifiedNetworkLinkFailed = "Network connection failed while linking the new Google account. Your account remains accessible with password; try again later."
        override val authErrorUnifiedLinkFailedDetail = "Could not complete Google account linking: %s"
        override val authErrorUnifiedUidMismatch = "Critical error: Account UID changed after linking"
        override val authErrorUnifiedGoogleProviderMissingAfterLink = "Verification failed: Google provider is missing after linking"
        override val authErrorUnifiedLinkedGoogleEmailMismatch = "Linked Google provider email (%1\$s) does not match the new Google account (%2\$s)"
        override val authErrorUnifiedOldGoogleStillLinked = "Error: Old Google provider (%s) is still linked to the account!"
        override val authErrorGoogleReplaceInProgress = "Google account linking is already in progress, please wait"
        override val authErrorPasswordRequiredBeforeGoogleReplace = "Please set a password for this account before replacing the Google account"
        override val authErrorGoogleProviderNotLinked = "This account is not linked to a Google account"
        override val authErrorWrongPasswordCheckNewEmail = "Incorrect password. Please check the password for your new email."
        override val authErrorReplaceGoogleEmailMismatch = "Selected account (%1\$s) does not match current account email (%2\$s). You must select the Google account matching the new email only."
        override val authErrorReplaceGoogleAlreadyInUse = "The new Google account (%s) is already linked to another Firebase account and cannot be linked automatically. Email and password sign-in remains active."
        override val authErrorGoogleProviderAlreadyLinked = "Google provider is already linked to this account."
        override val authErrorGoogleCredentialInvalidOrExpired = "Google credentials are invalid or expired. Please try again."
        override val authErrorReplaceGoogleLinkFailedSafe = "Could not complete linking the new Google account: %s. You can safely continue using email and password."
        override val authErrorDisplayNameEmpty = "Display name cannot be empty"
        override val authErrorUnexpected = "An unexpected error occurred"
        override val authErrorCloudWipedAuthDeleteFailed = "Your cloud data was removed, but deleting your authentication account failed: %s. Your local data has been marked to re-upload on the next sync. Please try again."
        override val authErrorAccountCreationFailed = "Account creation failed"
        override val authErrorUnsupportedCredentialType = "Unsupported credential type: %s"
        override val authErrorGoogleSignInNullUser = "Google Sign-In did not return a user account"
        override val authErrorGoogleSessionUnavailable = "Google session is unavailable. Please sign in again."
        override val authErrorPasswordCannotBeEmpty = "Password cannot be empty"
        override val authErrorUserIdBlank = "User ID cannot be blank"
        override val authErrorDeleteCloudDataTimeout = "Timed out while deleting cloud data. Please try again."
        override val verifyEmailSendFailed = "Failed to send verification email"
    }

    val French: AppStrings = object : AppStrings {
        override val appName = "Duyuni"
        override val brandArabic = "ديـــوني"
        override val brandLatin = "Duyuni"
        override val brandBilingual = "ديـــوني • Duyuni"
        override val privateAccount = "Compte privé"
        override val signedInAs = "Connecté en tant que"

        override val syncStatusSynced = "Synchronisé"
        override val syncStatusSyncing = "Synchronisation..."
        override val syncStatusOffline = "Hors ligne"
        override val syncStatusError = "Hors ligne"
        override val syncStatusDeferredTimeout = "Synchronisation différée (délai réseau)"
        override val syncNow = "Synchroniser maintenant"
        override val lastSynced = "Dernière synchro : %s"

        override val netBalance = "Solde net"
        override val owedToYou = "On vous doit"
        override val youOwe = "Vous devez"
        override val activeDebtsCount = "Dettes actives"
        override val overdueDebtsCount = "Dettes en retard"
        override val netInYourFavor = "Solde en votre faveur"
        override val netYouOwe = "Solde que vous devez"
        override val netBalanced = "Équilibré (0 DZD)"
        override val recordLent = "Prêté"
        override val recordLentSub = "Enregistrer un prêt consenti à quelqu'un"
        override val recordBorrowed = "Emprunté"
        override val recordBorrowedSub = "Enregistrer un emprunt contracté auprès de quelqu'un"

        override val overdueSectionTitle = "Alerte : Dettes en retard"
        override val upcomingSectionTitle = "Remboursements à venir"
        override val dueToday = "Dû aujourd'hui"
        override val dueTomorrow = "Dû demain"
        override val dueInDays = "Dû dans %d jours"
        override val overdueByOneDay = "En retard de 1 jour"
        override val overdueByDays = "En retard de %d jours"
        override val noDueDateSet = "Aucune date d'échéance"
        override val paidInFull = "Payé en totalité"

        override val searchPlaceholder = "Rechercher par nom ou numéro de téléphone..."
        override val clearSearch = "Effacer la recherche"
        override val peopleHeader = "Clients"
        override val noPeopleFound = "Aucun client enregistré"
        override val noPeopleFoundDesc = "Ajoutez un client ou importez un contact pour enregistrer les sommes prêtées ou empruntées."
        override val searchNoResults = "Aucun contact correspondant trouvé"
        override val addPerson = "Ajouter un client"
        override val importFromContacts = "Importer des contacts"
        override val importContactSuccess = "Contact importé avec succès"
        override val contactsPermissionRationale = "Sélectionnez un contact pour remplir automatiquement le nom et le numéro."

        override val lentPersonTotal = "Prêté"
        override val borrowedPersonTotal = "Emprunté"
        override val netPersonBalance = "Solde net"
        override val filterAll = "Tous"
        override val filterActive = "En cours"
        override val filterPaid = "Soldés"
        override val callPerson = "Appeler"
        override val smsPerson = "SMS"
        override val editPerson = "Modifier le client"
        override val deletePerson = "Supprimer le client"
        override val confirmDeletePersonTitle = "Supprimer le client"
        override val confirmDeletePersonMessage = "Voulez-vous vraiment supprimer ce client ? Ses données seront masquées des listes actives."
        override val delete = "Supprimer"
        override val back = "Retour"
        override val addDebt = "Ajouter une dette"
        override val recordPayment = "Enregistrer un paiement"
        override val noTransactionsForPerson = "Aucune transaction pour cette personne"
        override val repaymentsHistory = "Historique des paiements"
        override val remainingAmount = "Reste dû"
        override val originalAmount = "Montant initial"
        override val repaidAmount = "Remboursé"
        override val paymentOn = "Paiement le %s"
        override val deleteTransactionConfirmTitle = "Supprimer la transaction"
        override val deleteTransactionConfirmMessage = "Êtes-vous sûr de vouloir supprimer cette transaction et ses remboursements ?"
        override val editTransaction = "Modifier la transaction"
        override val deleteTransaction = "Supprimer la transaction"

        override val recordNewDebtTitle = "Enregistrer une nouvelle dette"
        override val editDebtTitle = "Modifier la dette"
        override val transactionType = "Type de transaction"
        override val typeLentOption = "Prêté (La personne vous doit de l'argent)"
        override val typeBorrowedOption = "Emprunté (Vous devez de l'argent à la personne)"
        override val selectPersonLabel = "Personne"
        override val selectPersonPrompt = "Sélectionner une personne"
        override val personNameLabel = "Nom de la personne"
        override val orAddNewPerson = "Ou saisir un nouveau nom"
        override val amountLabel = "Montant (DZD)"
        override val amountPlaceholder = "ex : 10000"
        override val transactionDateLabel = "Date de la transaction"
        override val dueDateLabel = "Date d'échéance (Optionnel)"
        override val noDueDateOption = "Sans date d'échéance"
        override val advanceReminderLabel = "Rappel local avant échéance"
        override val reminderNone = "Aucun rappel"
        override val reminderOneDay = "1 jour avant"
        override val reminderThreeDays = "3 jours avant"
        override val reminderSevenDays = "7 jours avant"
        override val reminderFifteenDays = "15 jours avant"
        override val reminderCustom = "Personnalisé"
        override val reminderDaysUnit = "jours"
        override val notesLabel = "Notes (Optionnel)"
        override val notesPlaceholder = "Notes ou détails supplémentaires..."
        override val validationAmountRequired = "Veuillez entrer un montant valide supérieur à 0"
        override val validationPersonRequired = "Veuillez sélectionner ou entrer le nom de la personne"
        override val validationOwnerUnavailable = "Le propriétaire sélectionné est introuvable. Veuillez rouvrir ou restaurer ce client."
        override val cancel = "Annuler"
        override val save = "Enregistrer"

        override val addPersonTitle = "Ajouter une personne"
        override val editPersonTitle = "Modifier la personne"
        override val firstNameLabel = "Prénom *"
        override val lastNameLabel = "Nom de famille (Optionnel)"
        override val phoneNumberLabel = "Numéro de téléphone"
        override val notesOptionalLabel = "Notes (Optionnel)"
        override val validationFirstNameRequired = "Le prénom est obligatoire"
        override val duplicatePhoneWarning = "Un contact avec ce numéro de téléphone existe déjà"

        override val recordPaymentTitle = "Enregistrer un paiement"
        override val currentRemaining = "Reste dû actuel"
        override val paymentAmountLabel = "Montant du paiement (DZD)"
        override val paymentDateLabel = "Date du paiement"
        override val paymentNoteLabel = "Note de paiement (Optionnel)"
        override val confirmPayment = "Confirmer le paiement"
        override val fullPaymentSettledBadge = "Paiement total (Soldé)"
        override val partialPaymentBadge = "Remboursement partiel"
        override val validationPaymentAmountInvalid = "Veuillez entrer un montant de paiement valide supérieur à 0"
        override val validationPaymentExceedsRemaining = "Le montant du paiement ne peut pas dépasser le reste dû"
        override val overpaidIndicator = "Surpayé"

        override val settingsTitle = "Paramètres et compte"
        override val languageSectionTitle = "Langue de l'application"
        override val langArabicOption = "العربية"
        override val langEnglishOption = "English"
        override val langFrenchOption = "Français"
        override val themeSectionTitle = "Apparence"
        override val themeLightMode = "Mode clair"
        override val themeDarkMode = "Mode sombre"
        override val accountSectionTitle = "Compte"
        override val userIdLabel = "Identifiant utilisateur :"
        override val signInForCloudSync = "Connexion pour synchronisation"
        override val signOut = "Se déconnecter"
        override val signOutConfirmTitle = "Se déconnecter ?"
        override val signOutConfirmMessage = "Voulez-vous vraiment vous déconnecter ? La déconnexion supprimera votre code PIN de verrouillage de cet appareil."
        override val synchronizationTitle = "Synchronisation"
        override val done = "Terminé"
        override val editDisplayName = "Modifier le nom"
        override val displayNameLabel = "Nom d'affichage Duyuni"
        override val nameUpdatedSuccess = "Nom mis à jour avec succès"

        override val authTitleSignIn = "Connexion"
        override val authTitleSignUp = "Créer un compte"
        override val emailLabel = "E-mail"
        override val passwordLabel = "Mot de passe"
        override val signInButton = "Se connecter"
        override val signUpButton = "Créer le compte"
        override val needAccountPrompt = "Pas de compte ? Inscrivez-vous"
        override val alreadyHaveAccountPrompt = "Déjà un compte ? Connectez-vous"
        override val validationEmailInvalid = "Veuillez entrer une adresse e-mail valide"
        override val validationPasswordShort = "Le mot de passe doit comporter au moins 6 caractères"
        override val signInWithGoogle = "Continuer avec Google"
        override val googleSignInFailed = "Échec de la connexion avec Google"
        override val googleSignInCancelled = "Connexion avec Google annulée"
        override val orDivider = "OU"

        override val verifyEmailTitle = "Vérifiez votre e-mail"
        override val verifyEmailSubtitle = "Nous avons envoyé un e-mail de confirmation à :"
        override val verifyEmailInstructions = "Veuillez consulter votre boîte de réception et cliquer sur le lien pour activer votre compte et accéder à l'application."
        override val verifyEmailCheckButton = "Actualiser le statut"
        override val verifyEmailResendButton = "Renvoyer l'e-mail de confirmation"
        override val verifyEmailNotVerifiedYet = "E-mail non encore vérifié. Veuillez vérifier votre boîte de réception ou vos spams et cliquer sur le lien."
        override val verifyEmailSentSuccess = "E-mail de confirmation envoyé avec succès."

        override val contactsPermissionDeniedTitle = "Autorisation Contacts requise"
        override val contactsPermissionDeniedMessage = "L'autorisation d'accès aux contacts est nécessaire pour choisir un contact et pré-remplir ses informations. Vous pouvez l'autoriser pour continuer."
        override val openSettingsButton = "Ouvrir les paramètres"

        override val statusActive = "En cours"
        override val statusPartiallyPaid = "Partiellement payé"
        override val statusPaid = "Soldé"

        override val snackbarPersonAdded = "Personne ajoutée avec succès"
        override val snackbarPersonUpdated = "Personne mise à jour avec succès"
        override val snackbarPersonDeleted = "Personne supprimée des registres actifs"
        override val snackbarTxRecorded = "Transaction enregistrée avec succès"
        override val snackbarTxUpdated = "Transaction mise à jour avec succès"
        override val snackbarTxDeleted = "Transaction supprimée"
        override val snackbarDebtNotFound = "Cette dette n'existe plus"
        override val snackbarPaymentRecorded = "Paiement enregistré avec succès"
        override val snackbarSignedOut = "Déconnecté"
        override val snackbarSignedIn = "Connexion réussie"
        override val snackbarAccountCreated = "Compte créé avec succès !"

        override val notificationChannelName = "Rappels de remboursement"
        override val notificationChannelDescription = "Notifications locales pour les prochains remboursements de dettes personnelles"
        override val notificationDefaultContact = "Contact"
        override val notificationTitleBorrowed = "Échéance de paiement : %s"
        override val notificationTitleLent = "Remboursement attendu : %s"
        override val notificationBodyBorrowed = "Vous devez %1\$s à %2\$s, payable le %3\$s."
        override val notificationBodyLent = "%1\$s vous doit %2\$s, attendu le %3\$s."

        // Group A — Font size section
        override val fontSizeSectionTitle = "Taille du texte"
        override val fontSizeSmall = "Petit"
        override val fontSizeMedium = "Moyen"
        override val fontSizeLarge = "Grand"

        // Group B — Guest mode & account required
        override val guestModeTitle = "Mode invité"
        override val guestModeSubtitle = "Vous naviguez actuellement dans l'application en tant qu'invité"
        override val guestSignInOrCreate = "Se connecter ou créer un compte"
        override val guestSyncUnavailable = "La synchronisation cloud n'est pas disponible en mode invité"
        override val guestSyncUnavailableShort = "Non disponible en mode invité (connectez-vous pour synchroniser)"
        override val guestAccountRequiredTitle = "Un compte est requis pour enregistrer les données"
        override val guestAccountRequiredMessage = "Pour enregistrer vos dettes, transactions et contacts et les garder disponibles, veuillez vous connecter ou créer un compte."

        // Group C — Common buttons
        override val buttonSignUp = "S'inscrire"
        override val buttonSignIn = "Se connecter"
        override val buttonSkipNow = "Passer pour l'instant"
        override val buttonEnterApp = "Entrer dans l'application"
        override val buttonOK = "OK"
        override val buttonLater = "Plus tard"
        override val buttonLinkGoogle = "Lier un nouveau compte Google"

        // Group D — Email & password management
        override val emailChangeUnifiedTitle = "Changer l'e-mail et le compte Google lié"
        override val emailChangeStandardTitle = "Changer l'e-mail"
        override val emailCurrentLabel = "E-mail actuel :"
        override val emailNewLabel = "Nouvel e-mail"
        override val emailNotSet = "Non défini"
        override val emailPendingBadge = "Vérification en attente : %s"
        override val emailVerificationSentTitle = "Lien de vérification envoyé"
        override val emailChangeExplainerUnified = "L'e-mail de connexion sera modifié et le compte Google lié sera remplacé ensemble dans un processus unifié."
        override val emailChangePendingTitle = "Une demande de vérification est en attente"
        override val emailChangePendingNotConfirmed = "Le lien n'a pas encore été confirmé dans votre boîte de réception. Veuillez d'abord ouvrir le lien, puis réessayer."
        override val emailChangeCancelPending = "Annuler la demande"
        override val emailChangeCheckNow = "Vérifier maintenant"
        override val emailChangeCheckAndLinkGoogle = "Vérifier et terminer la liaison Google"
        override val emailChangeConfirmPassword = "Pour confirmer le changement d'e-mail, veuillez saisir votre mot de passe actuel :"
        override val emailChangeGoogleReauthInstruction = "Votre identité sera vérifiée via le compte Google lié pour terminer le changement d'e-mail."
        override val emailChangeConfirmAndChange = "Confirmer et changer le compte"
        override val emailChangeUpdate = "Mettre à jour l'e-mail"

        // Group E — Password management
        override val passwordManageTitleChange = "Changer le mot de passe"
        override val passwordManageTitleCreate = "Créer un mot de passe"
        override val passwordCurrentLabel = "Mot de passe actuel"
        override val passwordNewLabel = "Nouveau mot de passe (6 caractères ou plus)"
        override val passwordConfirmLabel = "Confirmer le nouveau mot de passe"
        override val passwordCreateExplainer = "Définissez un mot de passe pour votre compte afin de pouvoir vous connecter avec lui en plus de la connexion Google."
        override val passwordChangePrompt = "Veuillez saisir votre mot de passe actuel et votre nouveau mot de passe pour votre compte :"
        override val passwordSave = "Enregistrer le mot de passe"
        override val passwordCreate = "Créer le mot de passe"
        override val passwordChangeAction = "Changer le mot de passe"

        // Group F — Delete account
        override val deleteAccountTitle = "Supprimer définitivement le compte"
        override val deleteAccountWarning = "Votre compte et toutes les données associées seront définitivement supprimés (contacts, historique des dettes et paiements)."
        override val deleteAccountGoogleReauthHeader = "Vérifier l'identité avec Google"
        override val deleteAccountGoogleReauthInstructions = "Pour protéger la sécurité de votre compte, une vérification d'identité via votre compte Google est requise pour continuer."
        override val deleteAccountPasswordReauthInstructions = "Pour protéger la sécurité de votre compte, veuillez saisir votre mot de passe pour confirmer la suppression définitive du compte :"
        override val deleteAccountConfirmGoogle = "Confirmer et supprimer définitivement le compte"
        override val deleteAccountButton = "Supprimer le compte"

        // Group G — Unified account & Google linking
        override val emailConfirmedTitle = "E-mail confirmé"
        override val confirmGoogleLinkTitle = "E-mail confirmé"
        override val confirmGoogleLinkMessage = "Votre nouvel e-mail a été confirmé avec succès. Une étape reste pour terminer le changement de compte : Duyuni doit maintenant être lié au nouveau compte Google."
        override val confirmGoogleLinkNewEmailLabel = "Nouvel e-mail :"
        override val unifiedEmailConfirmedLoginMessage = "L'e-mail de votre compte Duyuni a été mis à jour avec succès. Pour terminer le changement de compte, connectez-vous avec votre nouvel e-mail."
        override val unifiedEmailConfirmedLoginAction = "Se connecter avec le nouvel e-mail"

        // Group H — Google account unlinked dialog
        override val googleUnlinkedTitle = "Compte Google non lié"
        override val googleUnlinkedMessage = "Ce compte Google n'est pas lié à un compte Duyuni. Voulez-vous créer un nouveau compte ?"
        override val googleUnlinkedCreate = "Créer un compte"
        override val googleUnlinkedCancel = "Annuler"

        // Group I — Google replacement dialog
        override val replaceGoogleTitle = "Remplacer le compte Google lié"
        override val replaceGoogleExplanation = "Le nouveau compte Google sera lié à votre compte actuel (même UID) sans créer de nouveau compte."
        override val replaceGoogleEmailWarning = "E-mail autorisé pour le compte :\n%s\n\nVous devez sélectionner le compte Google correspondant à cet e-mail."
        override val replaceGooglePasswordLabel = "Mot de passe actuel du compte"
        override val replaceGoogleInProgress = "Vérification et liaison en cours..."
        override val replaceGoogleContinue = "Continuer et sélectionner un compte Google"
        override val replaceGoogleSuccess = "Succès"

        // Group J — Error & validation messages
        override val errorEmailRequired = "Veuillez saisir le nouvel e-mail"
        override val errorEmailInvalid = "Format d'e-mail invalide"
        override val errorPasswordRequired = "Veuillez saisir votre mot de passe actuel"
        override val errorPasswordTooShort = "Le nouveau mot de passe doit comporter au moins 6 caractères"
        override val errorPasswordMismatch = "Les mots de passe ne correspondent pas"
        override val errorEmailInUse = "Cet e-mail est déjà utilisé par un autre compte"
        override val errorWrongPassword = "Le mot de passe actuel est incorrect"
        override val errorWeakPassword = "Mot de passe faible. Veuillez en choisir un plus fort"
        override val errorOperationCancelled = "Opération annulée"
        override val errorGenericEmail = "Une erreur s'est produite lors de la mise à jour de l'e-mail"
        override val errorGenericAccountChange = "Une erreur s'est produite lors du démarrage du changement de compte"
        override val errorGenericPassword = "Une erreur s'est produite lors de l'enregistrement du mot de passe"
        override val errorGenericDelete = "Une erreur s'est produite lors de la tentative de suppression du compte. Veuillez réessayer."
        override val errorGoogleSignInCancelled = "La vérification d'identité Google a été annulée et le compte n'a pas été supprimé."
        override val errorGoogleSignInFailed = "La vérification d'identité Google a échoué. Veuillez réessayer."
        override val errorGoogleReplaceFailed = "Échec du remplacement du compte Google"

        // Group K — Success snackbars
        override val successSyncComplete = "Synchronisation réussie"
        override val successUnifiedChangeLinkSent = "Un lien de confirmation du changement a été envoyé à votre nouvel e-mail"
        override val successEmailVerifiedSent = "Le lien de vérification a été envoyé au nouvel e-mail. Après avoir confirmé le lien, appuyez pour continuer la liaison Google."
        override val successEmailChanged = "E-mail et compte Google modifiés avec succès."
        override val successEmailUpdated = "E-mail mis à jour avec succès"
        override val successEmailConfirmedAndUpdated = "E-mail confirmé et mis à jour avec succès"
        override val successPasswordChanged = "Mot de passe modifié avec succès"
        override val successPasswordCreated = "Mot de passe créé avec succès"
        override val successGoogleLinked = "Nouveau compte Google lié au compte actuel avec succès"
        override val successAccountDeleted = "Compte définitivement supprimé avec succès"

        // Group L — Error snackbars
        override val errorSyncFailed = "Échec de la synchronisation : %s"
        override val snackbarSyncDeferredRetry = "Synchronisation différée en raison du réseau. Nouvelle tentative automatique."
        override val errorSignInFailed = "Échec de la connexion. Veuillez vérifier vos informations."
        override val errorSignUpFailed = "Échec de l'inscription"
        override val errorGenericAuth = "Une erreur d'authentification inattendue s'est produite. Veuillez réessayer."
        override val errorUnifiedLinkFailed = "Échec de la liaison du nouveau compte Google"
        override val errorTransactionDeleteFailed = "Échec de la suppression de la transaction"
        override val debtErrorUnexpected = "Une erreur inattendue s'est produite. Veuillez réessayer."
        override val debtErrorFirstNameEmpty = "Le prénom ne peut pas être vide."
        override val debtErrorDuplicatePhone = "Une personne avec ce numéro de téléphone existe déjà dans vos contacts."
        override val debtErrorRecordNotFound = "L'enregistrement n'existe plus."
        override val debtErrorAmountPositive = "Le montant doit être supérieur à zéro."
        override val debtErrorPersonRequired = "Veuillez sélectionner une personne."
        override val debtErrorAmountBelowRepaid = "Le montant ne peut pas être inférieur au montant déjà remboursé."
        override val debtErrorMoveToArchivedOrDeleted = "Impossible de déplacer la transaction vers une personne archivée ou supprimée."
        override val debtErrorRepaymentPositive = "Le montant du remboursement doit être supérieur à zéro."
        override val debtErrorTransactionNotFound = "Transaction introuvable."
        override val debtErrorRepaymentExceedsRemaining = "Le montant du remboursement ne peut pas dépasser le solde restant de %s."

        // Group M — In-app banner & misc
        override val bannerUnifiedAccountTitle = "Changer l'e-mail et le compte Google lié"
        override val bannerEmailVerifiedMessage = "Votre nouvel e-mail a été confirmé avec succès. Appuyez pour terminer la liaison du nouveau compte Google."
        override val bannerEmailUnverifiedMessage = "Le lien de vérification a été envoyé au nouvel e-mail. Après avoir confirmé le lien, appuyez pour continuer la liaison Google."
        override val bannerOpenVerificationFirst = "Veuillez d'abord ouvrir le lien de vérification envoyé à votre nouvel e-mail."
        override val bannerLinkGoogleOrVerify = "Lier un compte Google"
        override val bannerVerifyAndContinue = "Vérifier et continuer"

        // Group N — Multi-select & delete customer
        override val multiSelectOne = "1 client sélectionné"
        override val multiSelectTwo = "2 clients sélectionnés"
        override val multiSelectMany = "%d clients sélectionnés"
        override val deleteCustomerConfirmOne = "Êtes-vous sûr de vouloir supprimer ce client ?"
        override val deleteCustomerConfirmTwo = "Êtes-vous sûr de vouloir supprimer 2 clients ?"
        override val deleteCustomerConfirmMany = "Êtes-vous sûr de vouloir supprimer %d clients ?"
        override val deleteCustomerConsequenceOne = "La suppression de ce client supprimera définitivement toutes les transactions et paiements associés."
        override val deleteCustomerConsequenceMany = "La suppression des clients sélectionnés supprimera définitivement toutes les transactions et paiements associés."
        override val changeEmailEditContentDescription = "Modifier l'e-mail"
        override val changePasswordEditContentDescription = "Changer le mot de passe"
        override val createPasswordEditContentDescription = "Créer un mot de passe"

        // Group O — Email/password row titles in Settings
        override val settingsEmailRowTitle = "E-mail"
        override val settingsPasswordRowTitle = "Mot de passe"
        override val settingsPasswordRowSubtitleChange = "Changer le mot de passe"
        override val settingsPasswordRowSubtitleCreate = "Créer un mot de passe"
        override val settingsEmailRowGoogleLinkedTitle = "Changer l'e-mail et le compte Google lié"

        // Group P — Customer archiving
        override val archiveButton = "Archiver"
        override val restoreButton = "Restaurer"
        override val archiveSelectedButton = "Archiver la sélection"
        override val archivedCustomersTitle = "Clients archivés"
        override val archiveCustomerDialogTitle = "Archiver le client"
        override val archiveConfirmSingle = "Voulez-vous vraiment archiver ce client ?"
        override val archiveConfirmTwo = "Voulez-vous vraiment archiver 2 clients ?"
        override val archiveConfirmMany = "Voulez-vous vraiment archiver %d clients ?"
        override val archiveConsequenceSingle = "Ce client sera masqué de la liste principale, mais ses dettes et son solde resteront comptabilisés dans le solde net."
        override val archiveConsequenceMany = "Les clients sélectionnés seront masqués de la liste principale, mais leurs dettes et leur solde resteront comptabilisés dans le solde net."
        override val successPersonArchived = "Client archivé avec succès"
        override val successPersonRestored = "Client restauré avec succès"
        override val successPeopleArchived = "Clients sélectionnés archivés avec succès"
        override val successPeopleRestored = "Clients sélectionnés restaurés avec succès"
        override val errorArchiveFailed = "Échec de l'archivage du client"
        override val errorRestoreFailed = "Échec de la restauration du client"
        override val archivedCustomersEmpty = "Aucun client archivé"
        override val archivedCustomersEmptyHint = "Les clients que vous archivez apparaîtront ici."
        override val restoreCustomerDialogTitle = "Restaurer le client"
        override val restoreConfirmSingle = "Êtes-vous sûr de vouloir restaurer ce client ?"
        override val restoreConsequenceSingle = "Le client et ses enregistrements seront restaurés dans les listes actives."

        // Group Q — In-app update
        override val aboutSectionTitle = "À propos"
        override val currentVersionLabel = "Version : %s" // format: %s
        override val checkForUpdates = "Vérifier les mises à jour"
        override val checkingForUpdates = "Vérification en cours..."
        override val appUpToDate = "L'application est à jour"
        override val updateAvailable = "Nouvelle version disponible : %s" // format: %s
        override val updateNow = "Mettre à jour maintenant"
        override val downloadingUpdate = "Téléchargement... (%d%%)" // format: %d
        override val installUpdate = "Installer la mise à jour"
        override val updateError = "Échec de vérification ou de téléchargement"
        override val updateAvailableDialogTitle = "Mise à jour disponible"
        override val updateAvailableDialogMessage = "Nouvelle version : %s\n\nVoulez-vous mettre à jour maintenant ?"

        // Group R — App Lock
        override val appLockScreenTitle = "Verrouillage de l'application"
        override val appLockEnterPinPrompt = "Entrez votre code à 4 chiffres"
        override val appLockWrongPin = "Code incorrect. Tentatives restantes : %d" // format: %d
        override val appLockLockedOut = "Trop de tentatives. Réessayez dans %d minutes, ou réinitialisez via votre compte." // format: %d
        override val appLockForgotPin = "Code oublié ?"
        override val appLockResetViaAccount = "Réinitialiser via le compte"
        override val appLockResetDialogBody = "Pour réinitialiser votre code PIN, vérifiez votre identité avec votre compte. Vous pourrez ensuite définir un nouveau code."
        override val appLockResetConfirmButton = "Vérifier le compte"
        override val appLockSetPinTitle = "Définir le code"
        override val appLockConfirmPinTitle = "Confirmer le code"
        override val appLockEnterNewPin = "Entrez un nouveau code à 4 chiffres"
        override val appLockReenterPin = "Ré-entrez le code pour confirmer"
        override val appLockPinMismatch = "Les codes ne correspondent pas"
        override val appLockPinTooSimple = "Ce code PIN est trop facile à deviner. Évitez les chiffres identiques ou consécutifs."
        override val appLockPinSetSuccess = "Code PIN défini avec succès"
        override val appLockRecoveryTitle = "Récupérer le code"
        override val appLockRecoveryPrompt = "Vérifiez votre identité pour définir un nouveau code"
        override val appLockRecoveryPasswordPrompt = "Entrez le mot de passe de votre compte pour vérifier votre identité :"
        override val appLockRecoveryGooglePrompt = "Réauthentifiez-vous avec Google pour vérifier votre identité pour continuer."
        override val appLockRecoveryFailed = "Échec de la réauthentification. Veuillez réessayer."
        override val appLockVerifyIdentity = "Vérifier l'identité"
        override val appLockSectionTitle = "Verrouillage de l'application"
        override val appLockEnableLabel = "Activer le verrouillage"
        override val appLockEnableSubtitle = "Verrouille l'application après 1 minute en arrière-plan"
        override val appLockChangePin = "Changer le code"
        override val appLockVerifyCurrentPin = "Entrez le code actuel"
        override val appLockPinWrong = "Code incorrect"

        // Group S — Privacy
        override val privacyHideBalances = "Masquer les montants"
        override val privacyShowBalances = "Afficher les montants"

        // Group T — Multi-Currency
        override val currencyLabel = "Devise"
        override val currencyDzd = "DZD (Dinar algérien)"
        override val currencyEur = "EUR (Euro €)"
        override val currencyUsd = "USD (Dollar $)"

        // Group U — Accessibility contentDescriptions
        override val duyuniLogoContentDescription = "Logo Duyuni"
        override val backspaceContentDescription = "Effacer"
        override val showPassword = "Afficher le mot de passe"
        override val hidePassword = "Masquer le mot de passe"
        override val moreOptions = "Plus d'options"
        override val appLockPinDigitsEntered = "%1\$d chiffres sur %2\$d saisis"

        // Group V — AuthManager localized error messages
        override val authErrorFirebaseNotInitialized = "Session d'authentification Firebase indisponible. Veuillez vous reconnecter."
        override val authErrorNoActiveSession = "Aucune session utilisateur active"
        override val authErrorNewEmailSameAsCurrent = "Le nouvel e-mail est identique à l'e-mail actuel"
        override val authErrorGoogleOnlyAccountUseGoogle = "Ce compte utilise Google et n'a pas de mot de passe. Veuillez utiliser Google pour modifier votre e-mail."
        override val authErrorEmailUpdateRequestFailed = "Échec de l'envoi de la demande de mise à jour de l'e-mail"
        override val authErrorRequiresRecentLogin = "Session expirée. Veuillez vous reconnecter pour confirmer votre identité."
        override val authErrorUserNotFound = "Compte utilisateur introuvable"
        override val authErrorTooManyRequests = "Requêtes temporairement bloquées suite à trop de tentatives. Veuillez réessayer plus tard."
        override val authErrorOperationNotAllowed = "La modification d'e-mail n'est pas activée dans les paramètres Firebase Console"
        override val authErrorNetworkError = "Échec de la connexion réseau. Veuillez vérifier votre connexion Internet."
        override val authErrorEmailVerificationSendFailed = "Échec de l'envoi du lien de confirmation : %s"
        override val authErrorUserReloadFailed = "Échec de l'actualisation des données utilisateur depuis le serveur"
        override val authErrorNoEmailAssociated = "Aucune adresse e-mail associée à ce compte"
        override val authErrorAccountCreationCancelled = "Création du nouveau compte annulée"
        override val authErrorAccountCancelledDeleteFailed = "Création annulée, mais la suppression du nouveau compte Firebase a échoué : %s"
        override val authErrorPasswordConfirmationRequired = "Veuillez saisir votre mot de passe pour confirmer votre identité"
        override val authErrorPasswordReauthFailed = "Échec de la vérification du mot de passe actuel"
        override val authErrorNoPendingAccountChange = "Aucune opération de changement de compte en attente"
        override val authErrorInvalidGoogleCredentialType = "Type d'identifiant Google invalide"
        override val authErrorGooglePickerCancelled = "Sélection du compte Google annulée par l'utilisateur"
        override val authErrorGoogleCredentialFetchFailed = "Impossible d'obtenir l'identifiant Google : %s"
        override val authErrorGoogleCredentialBuildFailed = "Échec de la création de l'identifiant Google : %s"
        override val authErrorUnifiedGoogleEmailMismatch = "Le compte Google sélectionné (%1\$s) ne correspond pas à l'e-mail confirmé (%2\$s). Veuillez choisir uniquement le compte correspondant."
        override val authErrorUnifiedUnlinkOldGoogleFailed = "Échec de la dissociation de l'ancien compte Google : %s"
        override val authErrorInvalidUserSessionForUnlink = "Session utilisateur invalide pour dissocier Google"
        override val authErrorNoUserForLinking = "Aucun utilisateur disponible pour effectuer la liaison"
        override val authErrorUnifiedGoogleAlreadyLinkedToOther = "Le compte Google sélectionné est déjà lié à un autre compte Duyuni et ne peut pas être fusionné. Votre compte reste actif avec mot de passe sur le nouvel e-mail (%s)."
        override val authErrorUnifiedNetworkLinkFailed = "Échec réseau lors de la liaison du nouveau compte Google. Votre compte reste accessible par mot de passe ; réessayez plus tard."
        override val authErrorUnifiedLinkFailedDetail = "Impossible de finaliser la liaison Google : %s"
        override val authErrorUnifiedUidMismatch = "Erreur critique : l'UID du compte a changé après la liaison"
        override val authErrorUnifiedGoogleProviderMissingAfterLink = "Échec de vérification : le fournisseur Google est absent après la liaison"
        override val authErrorUnifiedLinkedGoogleEmailMismatch = "L'e-mail Google lié (%1\$s) ne correspond pas au nouveau compte Google (%2\$s)"
        override val authErrorUnifiedOldGoogleStillLinked = "Erreur : l'ancien fournisseur Google (%s) est toujours lié au compte !"
        override val authErrorGoogleReplaceInProgress = "Le remplacement du compte Google est déjà en cours, veuillez patienter"
        override val authErrorPasswordRequiredBeforeGoogleReplace = "Veuillez définir un mot de passe avant de remplacer le compte Google"
        override val authErrorGoogleProviderNotLinked = "Ce compte n'est pas lié à un compte Google"
        override val authErrorWrongPasswordCheckNewEmail = "Mot de passe incorrect. Veuillez vérifier le mot de passe du nouvel e-mail."
        override val authErrorReplaceGoogleEmailMismatch = "Le compte sélectionné (%1\$s) ne correspond pas à l'e-mail actuel (%2\$s). Vous devez choisir le compte Google correspondant au nouvel e-mail."
        override val authErrorReplaceGoogleAlreadyInUse = "Le nouveau compte Google (%s) est déjà lié à un autre compte Firebase et ne peut pas être lié automatiquement. La connexion par e-mail et mot de passe reste active."
        override val authErrorGoogleProviderAlreadyLinked = "Le fournisseur Google est déjà lié à ce compte."
        override val authErrorGoogleCredentialInvalidOrExpired = "Les identifiants Google sont invalides ou expirés. Veuillez réessayer."
        override val authErrorReplaceGoogleLinkFailedSafe = "Impossible de finaliser la liaison du nouveau compte Google : %s. Vous pouvez continuer à utiliser votre e-mail et mot de passe en toute sécurité."
        override val authErrorDisplayNameEmpty = "Le nom d'affichage ne peut pas être vide"
        override val authErrorUnexpected = "Une erreur inattendue s'est produite"
        override val authErrorCloudWipedAuthDeleteFailed = "Vos données cloud ont été supprimées, mais la suppression du compte d'authentification a échoué : %s. Vos données locales ont été marquées pour être renvoyées lors de la prochaine synchronisation. Veuillez réessayer."
        override val authErrorAccountCreationFailed = "Échec de la création du compte"
        override val authErrorUnsupportedCredentialType = "Type d'identifiant non pris en charge : %s"
        override val authErrorGoogleSignInNullUser = "La connexion Google n'a renvoyé aucun utilisateur"
        override val authErrorGoogleSessionUnavailable = "La session Google est indisponible. Veuillez vous reconnecter."
        override val authErrorPasswordCannotBeEmpty = "Le mot de passe ne peut pas être vide"
        override val authErrorUserIdBlank = "L'identifiant utilisateur ne peut pas être vide"
        override val authErrorDeleteCloudDataTimeout = "Délai dépassé lors de la suppression des données cloud. Veuillez réessayer."
        override val verifyEmailSendFailed = "Échec de l'envoi de l'e-mail de vérification"
    }

    fun get(langCode: String): AppStrings {
        return when (langCode.lowercase()) {
            AppLanguageManager.LANG_ENGLISH -> English
            AppLanguageManager.LANG_FRENCH -> French
            else -> Arabic
        }
    }
}

val LocalStrings = staticCompositionLocalOf { AppStringsProvider.Arabic }
