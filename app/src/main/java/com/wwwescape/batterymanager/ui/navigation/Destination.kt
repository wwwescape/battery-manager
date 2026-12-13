package com.wwwescape.batterymanager.ui.navigation

import com.wwwescape.batterymanager.R

/** Every screen reachable from the app's own navigation. [App] takes a package name. */
enum class Destination(val route: String, val titleRes: Int) {
    Overview("overview", R.string.app_name),
    Apps("apps", R.string.title_apps),
    Fixes("fixes", R.string.title_fixes),
    Health("health", R.string.title_health),
    App("app/{package}", R.string.title_apps),
    Detailed("detailed", R.string.title_detailed),
    Settings("settings", R.string.title_settings),
    Licenses("licenses", R.string.section_open_source_licenses);

    companion object {
        const val PACKAGE_ARG = "package"

        fun fromRoute(route: String?): Destination = entries.find { it.route == route } ?: Overview

        fun appRoute(packageName: String): String = "app/$packageName"
    }
}
