package com.duyuni.app.ui.dialogs

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.duyuni.app.ui.components.DuyuniTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.duyuni.app.model.Person
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.LocalStrings

@Composable
fun AddEditPersonDialog(
    personToEdit: Person? = null,
    externalError: String? = null,
    onClearExternalError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (firstName: String, lastName: String, phone: String, notes: String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current

    var firstName by rememberSaveable { mutableStateOf(personToEdit?.firstName ?: "") }
    var lastName by rememberSaveable { mutableStateOf(personToEdit?.lastName ?: "") }
    var phoneNumber by rememberSaveable { mutableStateOf(personToEdit?.phoneNumber ?: "") }
    var notes by rememberSaveable { mutableStateOf(personToEdit?.notes ?: "") }
    var firstNameError by rememberSaveable { mutableStateOf<String?>(null) }
    var showPermissionDeniedDialog by rememberSaveable { mutableStateOf(false) }

    // Contact Picker Launcher (Method 1 - Individual contact pick)
    // Only imports the single contact selected by the user, preserving privacy.
    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { contactUri: Uri? ->
        if (contactUri != null) {
            extractContactDetails(context, contactUri) { name, phone ->
                val nameParts = name.trim().split(" ", limit = 2)
                firstName = nameParts.getOrNull(0) ?: ""
                lastName = nameParts.getOrNull(1) ?: ""
                if (phone.isNotBlank()) {
                    phoneNumber = Formatters.normalizePhoneNumber(phone)
                }
                firstNameError = null
                onClearExternalError()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            contactPickerLauncher.launch(null)
        } else {
            showPermissionDeniedDialog = true
        }
    }

    AlertDialog(
        onDismissRequest = {
            onClearExternalError()
            onDismiss()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = if (personToEdit == null) strings.addPersonTitle else strings.editPersonTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!externalError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("person_dialog_error")
                    ) {
                        Text(
                            text = externalError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (personToEdit == null) {
                    // Contact picker button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.importFromContacts,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = strings.contactsPermissionRationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val hasPermission = ContextCompat.checkSelfPermission(
                                        context,
                                        android.Manifest.permission.READ_CONTACTS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPermission) {
                                        contactPickerLauncher.launch(null)
                                    } else {
                                        permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                modifier = Modifier.testTag("pick_contact_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.importFromContacts.take(8))
                            }
                        }
                    }
                    Text(
                        text = "— ${strings.orAddNewPerson} —",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                // First name
                DuyuniTextField(
                    value = firstName,
                    onValueChange = {
                        firstName = it
                        if (it.isNotBlank()) firstNameError = null
                        onClearExternalError()
                    },
                    label = { Text("${strings.firstNameLabel} *") },
                    isError = firstNameError != null,
                    supportingText = firstNameError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("first_name_input")
                )

                // Last name
                DuyuniTextField(
                    value = lastName,
                    onValueChange = {
                        lastName = it
                        onClearExternalError()
                    },
                    label = { Text(strings.lastNameLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("last_name_input")
                )

                // Phone number (with LTR direction)
                DuyuniTextField(
                    value = phoneNumber,
                    onValueChange = {
                        phoneNumber = it
                        onClearExternalError()
                    },
                    label = { Text(strings.phoneNumberLabel) },
                    leadingIcon = {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                    },
                    placeholder = {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text("0550 12 34 56")
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_number_input")
                )

                // Notes
                DuyuniTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                        onClearExternalError()
                    },
                    label = { Text(strings.notesOptionalLabel) },
                    placeholder = { Text(strings.notesPlaceholder) },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (firstName.trim().isBlank()) {
                        firstNameError = strings.validationFirstNameRequired
                        return@Button
                    }
                    onSave(firstName.trim(), lastName.trim(), phoneNumber.trim(), notes.trim())
                },
                modifier = Modifier.testTag("save_person_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onClearExternalError()
                    onDismiss()
                },
                modifier = Modifier.testTag("cancel_person_button")
            ) {
                Text(strings.cancel)
            }
        }
    )

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            title = {
                Text(
                    text = strings.contactsPermissionDeniedTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = strings.contactsPermissionDeniedMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                ) {
                    Text(strings.openSettingsButton)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionDeniedDialog = false }
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

private fun extractContactDetails(
    context: Context,
    contactUri: Uri,
    onResult: (name: String, phone: String) -> Unit
) {
    try {
        var contactName = ""
        var contactPhone = ""

        val cr = context.contentResolver
        val cursor = cr.query(contactUri, null, null, null, null)
        cursor?.use { c ->
            if (c.moveToFirst()) {
                val idIndex = c.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIndex = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val hasPhoneIndex = c.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)

                val contactId = if (idIndex != -1) c.getString(idIndex) else null
                contactName = if (nameIndex != -1) c.getString(nameIndex) ?: "" else ""
                val hasPhone = if (hasPhoneIndex != -1) c.getInt(hasPhoneIndex) > 0 else false

                if (hasPhone && contactId != null) {
                    val phoneCursor = cr.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        null,
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId),
                        null
                    )
                    phoneCursor?.use { pCursor ->
                        if (pCursor.moveToFirst()) {
                            val phoneIndex = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            if (phoneIndex != -1) {
                                contactPhone = pCursor.getString(phoneIndex) ?: ""
                            }
                        }
                    }
                }
            }
        }
        onResult(contactName, contactPhone)
    } catch (_: Exception) {
        onResult("", "")
    }
}
