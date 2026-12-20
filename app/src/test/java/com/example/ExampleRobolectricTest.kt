package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.BrstiTools
import com.example.data.local.OwnerVoiceProfile
import com.example.data.local.SettingsRepository
import com.example.permissions.PermissionManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Brsti Ai`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Brsti Ai", appName)
    }

    @Test
    fun `tools declaration list includes required device control tools`() {
        val tools = BrstiTools.buildAllTools()
        val coreTools = BrstiTools.buildCoreTools()
        assertTrue(tools.isNotEmpty())
        assertTrue(coreTools.isNotEmpty())
    }

    @Test
    fun `initial permission snapshot reports audio ungranted in fresh test context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = PermissionManager.captureSnapshot(context)
        assertFalse(snapshot.recordAudioGranted)
        assertFalse(snapshot.cameraGranted)
    }

    @Test
    fun `saveOwnerVoiceProfile persists and reloads cleanly via SettingsRepository`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        val profile = OwnerVoiceProfile(
            pitchMeanHz = 148.0f,
            pitchStdHz = 12.0f,
            spectralCentroidHz = 1320.0f,
            zcrMean = 0.08f,
            melBands = listOf(0.2f, 0.35f, -0.15f),
            enrolledAtEpochMs = 123456789L
        )
        repo.saveOwnerVoiceProfile(profile)
        val snapshot = repo.getSnapshot()
        assertNotNull(snapshot.ownerVoiceProfile)
        assertEquals(profile, snapshot.ownerVoiceProfile)

        repo.saveOwnerVoiceProfile(null)
        val cleared = repo.getSnapshot()
        assertEquals(null, cleared.ownerVoiceProfile)
    }
}
