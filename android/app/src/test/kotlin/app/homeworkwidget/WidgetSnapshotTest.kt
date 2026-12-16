package app.homeworkwidget

import app.homeworkwidget.core.Strings
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.FrameLayout
import android.content.Context
import android.view.View
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.homeworkwidget.core.StoredState
import app.homeworkwidget.core.WidgetModel
import app.homeworkwidget.core.widgetModel
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.ZoneId

private val items = widgetModel(true, StoredState("ok", null), demoSnapshot(), SHOT_NOW, ZoneId.of("Asia/Hong_Kong"))
private val stale = widgetModel(
    true, StoredState("stale", null), demoSnapshot().let { it.copy(fetchedAt = it.fetchedAt - 3 * 3600) },
    SHOT_NOW, ZoneId.of("Asia/Hong_Kong"),
)

/** The three attributes Android Studio's preview passes to GlanceAppWidgetViewAdapter. */
private fun attrs(function: String, w: Int, h: Int): AttributeSet =
    Proxy.newProxyInstance(AttributeSet::class.java.classLoader, arrayOf(AttributeSet::class.java)) { _, m, a ->
        when {
            m.name == "getAttributeValue" && a?.size == 2 -> when (a[1]) {
                "composableName" -> "app.homeworkwidget.WidgetPreviewsKt.$function"
                "layout_width" -> "${w}dp"
                "layout_height" -> "${h}dp"
                else -> null
            }
            m.returnType == Int::class.javaPrimitiveType -> 0
            m.returnType == Boolean::class.javaPrimitiveType -> false
            m.returnType == Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as AttributeSet

abstract class WidgetShots(night: Boolean) {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = if (night) DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT) else DeviceConfig.PIXEL_5,
        theme = if (night) "android:Theme.Material.NoActionBar" else "android:Theme.Material.Light.NoActionBar",
    )

    protected fun shot(big: Boolean, model: WidgetModel, w: Int = if (big) 374 else 179, h: Int = 204, strings: Strings = Strings.CHINESE) {
        PreviewModel.current = model
        PreviewModel.strings = strings
        // Kotlin-internal class meant for Android Studio previews; built the same way Studio does, by reflection.
        val view = Class.forName("androidx.glance.appwidget.preview.GlanceAppWidgetViewAdapter")
            .getConstructor(Context::class.java, AttributeSet::class.java)
            .newInstance(paparazzi.context, attrs(if (big) "ListWidgetPreview" else "NextDuePreview", w, h)) as View
        val d = paparazzi.context.resources.displayMetrics.density
        val frame = FrameLayout(paparazzi.context).apply { setPadding(24, 24, 24, 24) }
        frame.addView(view, ViewGroup.LayoutParams((w * d).toInt(), (h * d).toInt()))
        paparazzi.snapshot(frame)
    }
}

class WidgetLightTest : WidgetShots(false) {
    @Test fun listItems() = shot(true, items)
    @Test fun listTall() = shot(true, items, h = 419)
    @Test fun listStale() = shot(true, stale)
    @Test fun listNoToken() = shot(true, WidgetModel.NoToken)
    @Test fun listAllDone() = shot(true, WidgetModel.AllDone)
    @Test fun nextItems() = shot(false, items)
    @Test fun nextTokenInvalid() = shot(false, WidgetModel.TokenInvalid)
    @Test fun nextAllDone() = shot(false, WidgetModel.AllDone)
}

private val itemsEn = widgetModel(true, StoredState("ok", null), demoSnapshot(), SHOT_NOW, ZoneId.of("Asia/Hong_Kong"), Strings.ENGLISH)
private val staleEn = widgetModel(
    true, StoredState("stale", null), demoSnapshot().let { it.copy(fetchedAt = it.fetchedAt - 3 * 3600) },
    SHOT_NOW, ZoneId.of("Asia/Hong_Kong"), Strings.ENGLISH,
)

/** The same widgets on a phone set to English. */
class WidgetEnglishTest : WidgetShots(false) {
    @Test fun listItems() = shot(true, itemsEn, strings = Strings.ENGLISH)
    @Test fun listStale() = shot(true, staleEn, strings = Strings.ENGLISH)
    @Test fun listNoToken() = shot(true, WidgetModel.NoToken, strings = Strings.ENGLISH)
    @Test fun nextItems() = shot(false, itemsEn, strings = Strings.ENGLISH)
    @Test fun nextTokenInvalid() = shot(false, WidgetModel.TokenInvalid, strings = Strings.ENGLISH)
    @Test fun nextAllDone() = shot(false, WidgetModel.AllDone, strings = Strings.ENGLISH)
}

class WidgetDarkTest : WidgetShots(true) {
    @Test fun listItems() = shot(true, items)
    @Test fun nextItems() = shot(false, items)
}
