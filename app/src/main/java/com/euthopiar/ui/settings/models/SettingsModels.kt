package com.euthopiar.ui.settings.models

import androidx.compose.material.icons.Icons
import com.euthopiar.ui.icons.LucideIcons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.euthopiar.data.profile.UserProfile

enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val description: String
) {
    Account(
        title = "Account & Profile",
        icon = androidx.compose.material.icons.Icons.Outlined.AccountCircle,
        description = "Switch active profile and manage account details"
    ),
    General(
        title = "General",
        icon = androidx.compose.material.icons.Icons.Outlined.Settings,
        description = "Playback controls, subtitles, and appearance"
    ),
    Ecosystem(
        title = "Ecosystem & Plugins",
        icon = androidx.compose.material.icons.Icons.Outlined.Extension,
        description = "External scrapers, stream addons, and sync integrations"
    ),
    Advanced(
        title = "Advanced",
        icon = androidx.compose.material.icons.Icons.Outlined.Storage,
        description = "Storage management, cache clearance, and backup"
    ),
    About(
        title = "About",
        icon = androidx.compose.material.icons.Icons.Outlined.Info,
        description = "Version, licenses, GitHub repository, and attributions"
    )
}

enum class SettingsPage(
    val route: String,
    val title: String,
    val subtitle: String,
    val category: SettingsCategory,
    val icon: ImageVector
) {
    Playback(
        route = "settings/playback",
        title = "Playback",
        subtitle = "Quality, auto-skip, buffer and captions",
        category = SettingsCategory.General,
        icon = LucideIcons.Play
    ),
    Appearance(
        route = "settings/appearance",
        title = "Appearance",
        subtitle = "Card scale, top 10 look, long-press sheets",
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.Tune
    ),
    Addons(
        route = "settings/addons",
        title = "Add-on Manager",
        subtitle = "Install & manage third-party Stremio-compatible addons",
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension
    ),
    Integrations(
        route = "settings/integrations",
        title = "Integrations",
        subtitle = "Trakt, Simkl, Real-Debrid, AllDebrid",
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Cable
    ),
    Plugins(
        route = "settings/plugins",
        title = "Plugins & Scrapers",
        subtitle = "Repositories, sources, live tester",
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension
    ),
    Nuvio(
        route = "settings/nuvio",
        title = "All-in-One-Nuvio",
        subtitle = "Nuvio scrapers, status & diagnostics",
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.CloudSync
    ),
    FilmSnaps(
        route = "settings/filmsnaps",
        title = "FilmSnaps Providers",
        subtitle = "20-Provider audit status, health & toggles",
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.MovieFilter
    ),
    HDHub4u(
        route = "settings/hdhub4u",
        title = "HDHub4u Provider",
        subtitle = "Catalog search, status & security audit",
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Layers
    ),
    Storage(
        route = "settings/storage",
        title = "Storage & cache",
        subtitle = "Caches, downloads and config backup",
        category = SettingsCategory.Advanced,
        icon = androidx.compose.material.icons.Icons.Outlined.Storage
    ),
    Updates(
        route = "settings/updates",
        title = "Application Updates",
        subtitle = "Check for updates, changelog and release channel",
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.SystemUpdateAlt
    ),
    About(
        route = "settings/about",
        title = "About MOVIE HUB",
        subtitle = "Build info, licenses and project links",
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.Info
    );

    companion object {
        fun fromRoute(route: String?): SettingsPage? = entries.firstOrNull { it.route == route }
    }
}

fun SettingsPage.isVisibleFor(@Suppress("UNUSED_PARAMETER") profile: UserProfile): Boolean {
    if (!com.euthopiar.data.update.AppUpdateConfig.IS_UPDATE_SYSTEM_ENABLED && this == SettingsPage.Updates) {
        return false
    }
    return this != SettingsPage.Integrations &&
           this != SettingsPage.Plugins &&
           this != SettingsPage.Nuvio &&
           this != SettingsPage.FilmSnaps &&
           this != SettingsPage.HDHub4u
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val page: SettingsPage,
    val keywords: List<String>,
    val icon: ImageVector
) {
    val searchableText: String = (listOf(title, description, category.title, page.title) + keywords)
        .joinToString(" ")
        .lowercase()
}
