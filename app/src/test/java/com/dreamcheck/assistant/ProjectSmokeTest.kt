package com.dreamcheck.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProjectSmokeTest {
    @Test
    fun applicationNameMatchesTheNewIdentity() {
        assertEquals("此刻真实吗", AppIdentity.displayName)
    }

    @Test
    fun launcherAndRoundLauncherUseTheUserProvidedResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val applicationInfo = context.applicationInfo

        assertEquals(R.mipmap.ic_launcher, applicationInfo.icon)
        assertEquals(
            R.mipmap.ic_launcher_round,
            context.resources.getIdentifier("ic_launcher_round", "mipmap", context.packageName),
        )

        val manifest = sequenceOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).first(File::isFile).readText()
        assertTrue(manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""))

        val source = sequenceOf(
            File("src/main/res/drawable-nodpi/launcher_icon_source.png"),
            File("app/src/main/res/drawable-nodpi/launcher_icon_source.png"),
        ).first(File::isFile)
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(source.readBytes())
            .joinToString("") { byte -> "%02X".format(byte) }
        assertEquals("713D2027AAA7889D2A8F7655D144A57213CA009537B7B58A4926C4A50E6C861D", sha256)
    }
}
