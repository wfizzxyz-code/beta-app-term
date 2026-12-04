package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BackdropStyle
import com.example.model.CursorStyle
import com.example.model.GlassThemeConfig
import com.example.model.UserProfileConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aetherDataStore: DataStore<Preferences> by preferencesDataStore(name = "aether_shell_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val PRESET_ID = stringPreferencesKey("preset_id")
        val ACCENT_ARGB = longPreferencesKey("accent_argb")
        val SECONDARY_ARGB = longPreferencesKey("secondary_argb")
        val GLASS_ALPHA = floatPreferencesKey("glass_alpha")
        val BORDER_GLOW = floatPreferencesKey("border_glow")
        val BLUR_INTENSITY = floatPreferencesKey("blur_intensity")
        val BACKDROP_STYLE = stringPreferencesKey("backdrop_style")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val WALLPAPER_DIM_ALPHA = floatPreferencesKey("wallpaper_dim_alpha")
        val WALLPAPER_REVISION = longPreferencesKey("wallpaper_revision")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val CURSOR_STYLE = stringPreferencesKey("cursor_style")
        val INSTALLED_PACKAGES = stringSetPreferencesKey("installed_packages")
        val MOUNTED_SAF_URIS = stringSetPreferencesKey("mounted_saf_uris")

        val PROFILE_USERNAME = stringPreferencesKey("profile_username")
        val PROFILE_HOSTNAME = stringPreferencesKey("profile_hostname")
        val PROFILE_ROLE = stringPreferencesKey("profile_role")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
    }

    val themeConfigFlow: Flow<GlassThemeConfig> = context.aetherDataStore.data.map { prefs ->
        val default = GlassThemeConfig()
        val backdropName = prefs[Keys.BACKDROP_STYLE]
        val cursorName = prefs[Keys.CURSOR_STYLE]
        GlassThemeConfig(
            presetId = prefs[Keys.PRESET_ID] ?: default.presetId,
            accentColorArgb = prefs[Keys.ACCENT_ARGB] ?: default.accentColorArgb,
            secondaryColorArgb = prefs[Keys.SECONDARY_ARGB] ?: default.secondaryColorArgb,
            glassAlpha = prefs[Keys.GLASS_ALPHA] ?: default.glassAlpha,
            borderGlowAlpha = prefs[Keys.BORDER_GLOW] ?: default.borderGlowAlpha,
            blurIntensity = prefs[Keys.BLUR_INTENSITY] ?: default.blurIntensity,
            backdropStyle = backdropName?.let { runCatching { BackdropStyle.valueOf(it) }.getOrNull() } ?: default.backdropStyle,
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH]?.takeIf { it.isNotBlank() },
            wallpaperDimAlpha = prefs[Keys.WALLPAPER_DIM_ALPHA] ?: default.wallpaperDimAlpha,
            wallpaperRevision = prefs[Keys.WALLPAPER_REVISION] ?: 0L,
            terminalFontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: default.terminalFontSizeSp,
            cursorStyle = cursorName?.let { runCatching { CursorStyle.valueOf(it) }.getOrNull() } ?: default.cursorStyle
        )
    }

    val userProfileFlow: Flow<UserProfileConfig> = context.aetherDataStore.data.map { prefs ->
        val default = UserProfileConfig()
        UserProfileConfig(
            username = prefs[Keys.PROFILE_USERNAME] ?: default.username,
            hostname = prefs[Keys.PROFILE_HOSTNAME] ?: default.hostname,
            roleTitle = prefs[Keys.PROFILE_ROLE] ?: default.roleTitle,
            bio = prefs[Keys.PROFILE_BIO] ?: default.bio
        )
    }

    val installedPackagesFlow: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.INSTALLED_PACKAGES] ?: PackageCatalog.allPackages.map { it.id }.toSet()
    }

    val mountedSafUrisFlow: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.MOUNTED_SAF_URIS] ?: emptySet()
    }

    suspend fun saveThemeConfig(config: GlassThemeConfig) {
        context.aetherDataStore.edit { prefs ->
            prefs[Keys.PRESET_ID] = config.presetId
            prefs[Keys.ACCENT_ARGB] = config.accentColorArgb
            prefs[Keys.SECONDARY_ARGB] = config.secondaryColorArgb
            prefs[Keys.GLASS_ALPHA] = config.glassAlpha
            prefs[Keys.BORDER_GLOW] = config.borderGlowAlpha
            prefs[Keys.BLUR_INTENSITY] = config.blurIntensity
            prefs[Keys.BACKDROP_STYLE] = config.backdropStyle.name
            prefs[Keys.CUSTOM_WALLPAPER_PATH] = config.customWallpaperPath.orEmpty()
            prefs[Keys.WALLPAPER_DIM_ALPHA] = config.wallpaperDimAlpha
            prefs[Keys.WALLPAPER_REVISION] = config.wallpaperRevision
            prefs[Keys.FONT_SIZE_SP] = config.terminalFontSizeSp
            prefs[Keys.CURSOR_STYLE] = config.cursorStyle.name
        }
    }

    suspend fun saveUserProfile(profile: UserProfileConfig) {
        context.aetherDataStore.edit { prefs ->
            prefs[Keys.PROFILE_USERNAME] = profile.username
            prefs[Keys.PROFILE_HOSTNAME] = profile.hostname
            prefs[Keys.PROFILE_ROLE] = profile.roleTitle
            prefs[Keys.PROFILE_BIO] = profile.bio
        }
    }

    suspend fun setPackageInstalled(packageId: String, installed: Boolean) {
        context.aetherDataStore.edit { prefs ->
            val current = prefs[Keys.INSTALLED_PACKAGES]?.toMutableSet()
                ?: PackageCatalog.allPackages.map { it.id }.toMutableSet()
            if (installed) current.add(packageId) else current.remove(packageId)
            prefs[Keys.INSTALLED_PACKAGES] = current
        }
    }

    suspend fun addMountedSafUri(uriString: String) {
        context.aetherDataStore.edit { prefs ->
            val current = prefs[Keys.MOUNTED_SAF_URIS]?.toMutableSet() ?: mutableSetOf()
            current.add(uriString)
            prefs[Keys.MOUNTED_SAF_URIS] = current
        }
    }

    suspend fun removeMountedSafUri(uriString: String) {
        context.aetherDataStore.edit { prefs ->
            val current = prefs[Keys.MOUNTED_SAF_URIS]?.toMutableSet() ?: mutableSetOf()
            current.remove(uriString)
            prefs[Keys.MOUNTED_SAF_URIS] = current
        }
    }
}
