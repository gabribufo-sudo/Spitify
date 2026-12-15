package com.gabribu.spitify.data.local

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.gabribu.spitify.R

enum class AppIcon(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val componentName: String,
    @DrawableRes val logoRes: Int,
    @ColorRes val backgroundRes: Int,
) {
    ORIGINAL(
        id = "original",
        titleRes = R.string.app_icon_original,
        subtitleRes = R.string.app_icon_original_sub,
        componentName = "com.gabribu.spitify.MainActivity",
        logoRes = R.drawable.ic_launcher_logo_original,
        backgroundRes = R.color.ic_launcher_background_original,
    ),
    LIQUID_GLASS(
        id = "liquid_glass",
        titleRes = R.string.app_icon_liquid_glass,
        subtitleRes = R.string.app_icon_liquid_glass_sub,
        componentName = "com.gabribu.spitify.MainActivityLiquidGlass",
        logoRes = R.drawable.ic_launcher_logo_liquid_glass,
        backgroundRes = R.color.ic_launcher_background_liquid_glass,
    ),
    CRIMSON(
        id = "crimson",
        titleRes = R.string.app_icon_crimson,
        subtitleRes = R.string.app_icon_crimson_sub,
        componentName = "com.gabribu.spitify.MainActivityCrimson",
        logoRes = R.drawable.ic_launcher_logo_crimson,
        backgroundRes = R.color.ic_launcher_background_crimson,
    ),
    LIGHT(
        id = "light",
        titleRes = R.string.app_icon_light,
        subtitleRes = R.string.app_icon_light_sub,
        componentName = "com.gabribu.spitify.MainActivityLight",
        logoRes = R.drawable.ic_launcher_logo_light,
        backgroundRes = R.color.ic_launcher_background_light,
    );

    companion object {
        fun fromId(id: String?): AppIcon =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}




