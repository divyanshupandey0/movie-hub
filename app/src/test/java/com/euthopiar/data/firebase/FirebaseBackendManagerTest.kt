package com.euthopiar.data.firebase

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.euthopiar.core.firebase.FirebaseProviderRegistryBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirebaseBackendManagerTest {

    @Test
    fun initializeAsyncIsSafeInGuestModeAndOfflineEnvironment() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val manager = FirebaseBackendManager.getInstance(ctx)
        assertNotNull(manager)

        manager.initializeAsync()
        // Bridge remains usable with valid defaults even without network/Play Services
        val flags = FirebaseProviderRegistryBridge.getFlags()
        assertEquals(900L, flags.fastStartDiscoveryWindowMs)
    }
}
