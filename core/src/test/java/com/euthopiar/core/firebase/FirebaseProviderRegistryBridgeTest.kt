package com.euthopiar.core.firebase

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FirebaseProviderRegistryBridgeTest {

    @Before
    fun setUp() {
        FirebaseProviderRegistryBridge.resetForTesting()
    }

    @After
    fun tearDown() {
        FirebaseProviderRegistryBridge.resetForTesting()
    }

    @Test
    fun providerConfigsDriveEnabledPriorityAndBoundedTimeouts() {
        FirebaseProviderRegistryBridge.applyProviderConfigs(
            listOf(
                RemoteProviderConfig(
                    id = "com.stremio.torrentio.addon",
                    name = "Torrentio",
                    enabled = true,
                    priority = 300,
                    timeoutMs = 12_000L
                ),
                RemoteProviderConfig(
                    id = "broken_provider",
                    name = "Broken",
                    enabled = false,
                    priority = 10,
                    timeoutMs = 500L // clamped to min 3000ms
                )
            )
        )

        assertFalse(FirebaseProviderRegistryBridge.isProviderRemotelyDisabled("com.stremio.torrentio.addon"))
        assertTrue(FirebaseProviderRegistryBridge.isProviderRemotelyDisabled("broken_provider"))
        assertEquals(300, FirebaseProviderRegistryBridge.resolvePriority("com.stremio.torrentio.addon", 100))
        assertEquals(12_000L, FirebaseProviderRegistryBridge.resolveTimeoutMs("com.stremio.torrentio.addon", 8_000L))
        assertEquals(3_000L, FirebaseProviderRegistryBridge.resolveTimeoutMs("broken_provider", 8_000L))
    }

    @Test
    fun featureFlagsUpdateFastStartWindowAndPrefetchSettings() {
        FirebaseProviderRegistryBridge.applyFeatureFlags(
            FirebaseFeatureFlags(
                enableFirebaseProviderSync = true,
                enableNextEpisodePrefetch = true,
                fastStartDiscoveryWindowMs = 750L,
                maxConcurrentProviders = 8
            )
        )

        val flags = FirebaseProviderRegistryBridge.getFlags()
        assertEquals(750L, flags.fastStartDiscoveryWindowMs)
        assertEquals(8, flags.maxConcurrentProviders)
        assertTrue(flags.enableNextEpisodePrefetch)
    }
}
