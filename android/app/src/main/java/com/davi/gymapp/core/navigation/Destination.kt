package com.davi.gymapp.core.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import com.davi.gymapp.R
import kotlinx.serialization.Serializable

@Serializable
data object Home : NavKey

@Serializable
data object Plans : NavKey

@Serializable
data object History : NavKey

@Serializable
data object Profile : NavKey

@Serializable
data object Catalog : NavKey

@Serializable
data object AdminCatalog : NavKey

@Serializable
data object AdminPlans : NavKey

@Serializable
data object Execution : NavKey

@Serializable
data object Settings : NavKey

@Serializable
data object ReminderSettings : NavKey

@Serializable
data object MotivationalMessages : NavKey

data class Destination(
    val key: NavKey,
    @StringRes val label: Int,
    val icon: ImageVector,
)

val mainDestinations =
    listOf(
        Destination(Home, R.string.nav_home, Icons.Default.Home),
        Destination(Plans, R.string.nav_plans, Icons.AutoMirrored.Filled.List),
        Destination(History, R.string.nav_history, Icons.Default.DateRange),
        Destination(Profile, R.string.nav_profile, Icons.Default.Person),
    )
