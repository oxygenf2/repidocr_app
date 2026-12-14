package io.github.oxygenf2.repidocr_app

import android.os.Bundle
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.SideEffect
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.oxygenf2.repidocr_app.data.AppLanguage
import io.github.oxygenf2.repidocr_app.data.ThemeMode
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.AppNavHost
import io.github.oxygenf2.repidocr_app.ui.theme.FieldNotesTheme

/**
 * Single-activity Compose host. AppCompat base is required for per-app locales
 * (AppCompatDelegate.setApplicationLocales); theme resolution stays in Compose.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        setContent {
            val vm: AppViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            // Per-app locale follows the persisted preference (device/en/fr/de/zh/…).
            val locales = when (settings.language) {
                AppLanguage.DEVICE -> LocaleListCompat.getEmptyLocaleList()
                AppLanguage.EN -> LocaleListCompat.forLanguageTags("en")
                AppLanguage.ZH -> LocaleListCompat.forLanguageTags("zh-Hans")
                AppLanguage.ZH_HANT -> LocaleListCompat.forLanguageTags("zh-Hant")
                AppLanguage.FR -> LocaleListCompat.forLanguageTags("fr")
                AppLanguage.DE -> LocaleListCompat.forLanguageTags("de")
                AppLanguage.JA -> LocaleListCompat.forLanguageTags("ja")
            }
            val themeMode = when (settings.theme) {
                ThemeMode.SYSTEM -> io.github.oxygenf2.repidocr_app.ui.theme.resolveSystemMode()
                ThemeMode.LIGHT -> ThemeMode.LIGHT
                ThemeMode.DARK -> ThemeMode.DARK
            }
            if (AppCompatDelegate.getApplicationLocales() != locales) {
                AppCompatDelegate.setApplicationLocales(locales)
            }

            FieldNotesTheme(
                themeMode = themeMode,
            ) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    val lightBars = themeMode != ThemeMode.DARK
                    controller.isAppearanceLightStatusBars = lightBars
                    controller.isAppearanceLightNavigationBars = lightBars
                }
                AppNavHost(vm)
            }
        }
    }

}
