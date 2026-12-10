package com.euthopiar.ads

import com.google.android.gms.ads.AdRequest

/**
 * Debug-variant AdMob environment configuration.
 * Ensures development and debug testing always use Google's official test ad unit and emulator test device ID.
 */
internal object AdMobEnvironment {
    const val IS_TEST_MODE: Boolean = true
    const val BANNER_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/9214589741"
    val TEST_DEVICE_HASHED_IDS: List<String> = listOf(AdRequest.DEVICE_ID_EMULATOR)
}
