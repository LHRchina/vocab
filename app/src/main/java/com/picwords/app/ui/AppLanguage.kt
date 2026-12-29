package com.picwords.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.picwords.app.data.Settings
import java.util.Locale

/**
 * Lets the UI run in a language other than the system's, by handing composables a context configured for
 * that locale. "system" passes the context through unchanged.
 *
 * The providers are always present, whichever language is active, so that switching language only changes
 * the provided values. Otherwise Compose would rebuild the whole tree and lose navigation and screen state.
 *
 * AndroidX looks for the activity's result registry and back dispatcher in the context when nobody provides
 * them, and a context configured for another language is not an activity. So they are provided here, taken
 * from the activity the context leads to; without them, picking a picture or handling Back would crash
 * in every other language than the system's.
 */
@Composable
fun AppLanguage(language: String, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val system = LocalConfiguration.current
    val followSystem = language == Settings.LANGUAGE_SYSTEM
    // Built from the live configuration so rotation and font-scale changes still come through.
    val configuration = if (followSystem) system else Configuration(system).apply { setLocale(Locale.forLanguageTag(language)) }
    val localized = remember(base, language, system) {
        if (followSystem) base else base.createConfigurationContext(configuration)
    }
    val activity = remember(base) { base.findActivity() }

    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides configuration,
    ) {
        val registry = activity as? ActivityResultRegistryOwner
        val back = activity as? OnBackPressedDispatcherOwner
        if (registry != null && back != null) {
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides registry,
                LocalOnBackPressedDispatcherOwner provides back,
                content = content,
            )
        } else {
            content()
        }
    }
}

/** The activity at the end of a chain of wrapper contexts, or null if the context is not tied to one. */
private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (true) {
        if (context is Activity) return context
        context = (context as? ContextWrapper)?.baseContext ?: return null
    }
}

/**
 * This context set up for [language], for strings that are shown outside composition, as a notification's
 * are; "system" leaves it as it is. See [AppLanguage] for the same thing inside composition.
 */
fun Context.inAppLanguage(language: String): Context {
    if (language == Settings.LANGUAGE_SYSTEM) return this
    val configuration = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
    return createConfigurationContext(configuration)
}
