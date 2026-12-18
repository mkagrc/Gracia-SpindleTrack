package com.example.spindletrack_android.ui.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Wash
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.SlateMuted

private enum class OwnerMoreTarget {
    NONE,
    CATALOG,
    STAFF,
    REGISTRATION,
    PROFILE
}

private data class OwnerMoreEntry(
    val icon: ImageVector,
    val titleRes: Int,
    val bodyRes: Int,
    val target: OwnerMoreTarget = OwnerMoreTarget.NONE
)

private val ownerMoreEntries = listOf(
    OwnerMoreEntry(
        Icons.Filled.Wash,
        R.string.owner_more_services_title,
        R.string.owner_more_services_body,
        target = OwnerMoreTarget.CATALOG
    ),
    OwnerMoreEntry(
        Icons.Filled.Badge,
        R.string.owner_more_staff_title,
        R.string.owner_more_staff_body,
        target = OwnerMoreTarget.STAFF
    ),
    OwnerMoreEntry(Icons.Filled.Assessment, R.string.owner_more_reports_title, R.string.owner_more_reports_body),
    OwnerMoreEntry(
        Icons.Filled.Description,
        R.string.owner_more_registration_title,
        R.string.owner_more_registration_body,
        target = OwnerMoreTarget.REGISTRATION
    ),
    OwnerMoreEntry(
        Icons.Filled.Storefront,
        R.string.owner_more_profile_title,
        R.string.owner_more_profile_body,
        target = OwnerMoreTarget.PROFILE
    )
)

@Composable
fun OwnerMoreTab(
    onOpenCatalog: () -> Unit,
    onOpenStaff: () -> Unit,
    onOpenRegistrationStatus: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.owner_more_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.owner_more_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(ownerMoreEntries.size, key = { ownerMoreEntries[it].titleRes }) { index ->
            val entry = ownerMoreEntries[index]
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            when (entry.target) {
                                OwnerMoreTarget.CATALOG -> Modifier.clickable(onClick = onOpenCatalog)
                                OwnerMoreTarget.STAFF -> Modifier.clickable(onClick = onOpenStaff)
                                OwnerMoreTarget.REGISTRATION -> Modifier.clickable(onClick = onOpenRegistrationStatus)
                                OwnerMoreTarget.PROFILE -> Modifier.clickable(onClick = onOpenProfile)
                                OwnerMoreTarget.NONE -> Modifier
                            }
                        )
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandBlueLight
                    ) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(entry.titleRes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(entry.bodyRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                    if (entry.target != OwnerMoreTarget.NONE) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = SlateMuted,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.owner_more_coming_next),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
