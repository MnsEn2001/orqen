package com.orqen.harness

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.view.View
import com.orqen.harness.runtime.RuntimeExecutionService
import com.orqen.harness.ui.AppStrings
import com.orqen.harness.ui.LocaleHelper
import com.orqen.harness.ui.theme.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HarnessLocalizationTest {
    private fun setLanguage(context: Context, code: String) {
        context.getSharedPreferences("orqen_preferences", Context.MODE_PRIVATE)
            .edit().putString("language_code", code).commit()
    }

    @Test fun supportedLocalesResolveFormattedResourcesAndDirectionWithoutChangingGlobalLocale() {
        val context = RuntimeEnvironment.getApplication()
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.CANADA_FRENCH)
            val english = LocaleHelper.applyLanguage(context, "en", updateDefaultLocale = false)
                .getString(R.string.ai_status_history_page, 2, 9)
            for (language in AppLanguage.entries.filter { it != AppLanguage.SYSTEM }) {
                setLanguage(context, language.code)
                val localized = AppStrings.context(context)
                assertEquals(language.code, localized.resources.configuration.locales[0].language)
                val label = localized.getString(R.string.ai_status_history_page, 2, 9)
                assertTrue(label.isNotBlank())
                assertTrue(label.any { it.digitToIntOrNull() == 2 })
                assertTrue(label.any { it.digitToIntOrNull() == 9 })
                if (language != AppLanguage.ENGLISH) assertNotEquals(english, label)
                assertEquals(
                    if (language == AppLanguage.ARABIC) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR,
                    localized.resources.configuration.layoutDirection,
                )
                assertEquals(Locale.CANADA_FRENCH, Locale.getDefault())
            }
        } finally {
            setLanguage(context, "system")
            Locale.setDefault(saved)
        }
    }

    @Test fun changingLanguageRefreshesTheSameRunningNotification() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        val service = controller.get()
        try {
            setLanguage(service, "th")
            shadowOf(service.getSystemService(PowerManager::class.java)).setIsInteractive(true)
            assertEquals(Service.START_STICKY,
                service.onStartCommand(Intent(RuntimeExecutionService.ACTION_START), 0, 1))
            val first = requireNotNull(shadowOf(service).lastForegroundNotification)
            assertEquals(AppStrings.get(service, R.string.rt_notice_active_short),
                first.extras.getCharSequence(Notification.EXTRA_TITLE).toString())

            setLanguage(service, "ru")
            shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            val later = requireNotNull(manager.getNotification(41))
            assertEquals(AppStrings.get(service, R.string.rt_notice_active_short),
                later.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertNotEquals(first.extras.getCharSequence(Notification.EXTRA_TITLE),
                later.extras.getCharSequence(Notification.EXTRA_TITLE))
            assertEquals(first.`when`, later.`when`)
            assertTrue(later.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertNull(later.extras.getCharSequence(Notification.EXTRA_TEXT))
        } finally {
            setLanguage(service, "system")
            controller.destroy()
        }
    }
}
