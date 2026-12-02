package com.jonkryl.binarygarden

import android.widget.ScrollView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import org.junit.Assert.*
import org.junit.Test

class LargeFontTest {
    @Test fun realLargeFontKeepsActionsReachableAndGridDescriptionsPresent() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {a ->
                assertTrue(a.resources.configuration.fontScale>=1.9f)
                for(i in 0 until 36) {
                    val v=a.findViewById<android.view.View>(a.resources.getIdentifier("cell_$i","id",a.packageName))
                    assertNotNull(v);assertFalse(v.contentDescription.isNullOrBlank())
                }
            }
            touchAfterScrolling(R.id.rules)
            onView(withText(android.R.string.ok)).perform(click())
            touchAfterScrolling(R.id.more)
        }
    }

    private fun touchAfterScrolling(id: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val name = instrumentation.targetContext.resources.getResourceName(id)
        val selector = UiSelector().resourceId(name)
        val scroller = UiScrollable(UiSelector().className(ScrollView::class.java.name).scrollable(true))
        scroller.setAsVerticalList()
        assertTrue("Scroll to $name", scroller.scrollIntoView(selector))
        assertTrue("Tap $name", device.findObject(selector).click())
    }
}
