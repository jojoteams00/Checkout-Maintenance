package com.example.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOut
import com.example.data.InspectionRepository
import com.example.ui.viewmodel.InspectionsViewModel
import com.example.ui.viewmodel.TemplateViewModel
import com.example.ui.viewmodel.TenancyDetailViewModel

private enum class ShellTab(val labelRes: Int) {
    INSPECTIONS(R.string.nav_inspections),
    TEMPLATE(R.string.nav_template)
}

@Composable
fun MainShellScreen(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?,
    repository: InspectionRepository,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var selectedTab by rememberSaveable(currentUserId) { mutableStateOf(ShellTab.INSPECTIONS) }
    var openedTenancyId by rememberSaveable(currentUserId) { mutableStateOf<String?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }

    val inspectionsVm: InspectionsViewModel = viewModel(
        key = "inspections_$currentUserId",
        factory = viewModelFactory {
            initializer { InspectionsViewModel(repository) }
        }
    )

    val templateVm: TemplateViewModel = viewModel(
        key = "template_$currentUserId",
        factory = viewModelFactory {
            initializer { TemplateViewModel(repository) }
        }
    )

    val activeTenancyId = openedTenancyId
    if (activeTenancyId != null) {
        val detailVm: TenancyDetailViewModel = viewModel(
            key = "detail_${currentUserId}_$activeTenancyId",
            factory = viewModelFactory {
                initializer { TenancyDetailViewModel(activeTenancyId, repository) }
            }
        )
        TenancyDetailScreen(
            viewModel = detailVm,
            onBack = { openedTenancyId = null }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(Modifier.height(16.dp))
                    ShellTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = when (tab) {
                                        ShellTab.INSPECTIONS -> if (selected) Icons.Rounded.HomeWork else Icons.Outlined.HomeWork
                                        ShellTab.TEMPLATE -> if (selected) Icons.Rounded.Checklist else Icons.Outlined.Checklist
                                    },
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }
                when (selectedTab) {
                    ShellTab.INSPECTIONS -> InspectionsHomeScreen(
                        viewModel = inspectionsVm,
                        userEmail = userEmail,
                        onOpenTenancy = { openedTenancyId = it },
                        onOpenAccount = { showAccountDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    ShellTab.TEMPLATE -> TemplateManagerScreen(
                        viewModel = templateVm,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        ShellTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            ShellTab.INSPECTIONS -> if (selected) Icons.Rounded.HomeWork else Icons.Outlined.HomeWork
                                            ShellTab.TEMPLATE -> if (selected) Icons.Rounded.Checklist else Icons.Outlined.Checklist
                                        },
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { navPadding ->
                val contentMod = Modifier
                    .fillMaxSize()
                    .padding(bottom = navPadding.calculateBottomPadding())
                when (selectedTab) {
                    ShellTab.INSPECTIONS -> InspectionsHomeScreen(
                        viewModel = inspectionsVm,
                        userEmail = userEmail,
                        onOpenTenancy = { openedTenancyId = it },
                        onOpenAccount = { showAccountDialog = true },
                        modifier = contentMod
                    )
                    ShellTab.TEMPLATE -> TemplateManagerScreen(
                        viewModel = templateVm,
                        modifier = contentMod
                    )
                }
            }
        }
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text(userDisplayName?.takeIf { it.isNotBlank() } ?: "Account") },
            text = {
                Column {
                    Text(
                        text = userEmail ?: "Signed in with Google",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "All inspections, templates, photos, and signatures sync privately to this Google account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountDialog = false
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignedOut
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.height(48.dp).testTag("sign_out_confirm_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Sign out")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccountDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }
}
