package com.euthopiar.ads

/**
 * Release-variant AdMob environment configuration.
 * Contains only the verified production Banner Ad Unit ID and zero test-mode or test-device IDs.
 */
internal object AdMobEnvironment {
    const val IS_TEST_MODE: Boolean = false
    const val BANNER_AD_UNIT_ID: String = "ca-app-pub-8573041393512064/5973307869"
    val TEST_DEVICE_HASHED_IDS: List<String> = emptyList()
}
