package app.opentv

import android.app.Activity
import android.view.WindowManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class PlaybackScreenAwakeTest {
    private val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

    @Test fun replacementPlayerKeepsWindowAwakeUntilLastOwnerLeaves() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val window = controller.get().window
        val mini = PlaybackScreenAwake.acquire(window)
        val fullscreen = PlaybackScreenAwake.acquire(window)
        mini()
        mini() // Cleanup is idempotent.
        assertTrue(window.attributes.flags and flag != 0)
        fullscreen()
        assertFalse(window.attributes.flags and flag != 0)
        controller.pause().stop().destroy()
    }

    @Test fun preservesExistingWindowFlag() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val window = controller.get().window
        window.addFlags(flag)
        PlaybackScreenAwake.acquire(window)()
        assertTrue(window.attributes.flags and flag != 0)
        controller.pause().stop().destroy()
    }
}
