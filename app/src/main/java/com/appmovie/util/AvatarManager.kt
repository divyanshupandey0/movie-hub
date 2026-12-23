package com.appmovie.util

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.appmovie.R

data class AnimeAvatarOption(
    val id: String,
    val label: String,
    val isFemale: Boolean,
    @DrawableRes val resId: Int
)

object AvatarManager {
    private const val PREFS_NAME = "moviehub_profile_prefs"
    private const val KEY_AVATAR_ID = "selected_avatar_id"
    private const val KEY_LOCAL_NICKNAME = "local_profile_nickname"

    val maleAvatars: List<AnimeAvatarOption> = listOf(
        AnimeAvatarOption("male_01", "Male 1", false, R.drawable.avatar_male_01),
        AnimeAvatarOption("male_02", "Male 2", false, R.drawable.avatar_male_02),
        AnimeAvatarOption("male_03", "Male 3", false, R.drawable.avatar_male_03),
        AnimeAvatarOption("male_04", "Male 4", false, R.drawable.avatar_male_04),
        AnimeAvatarOption("male_05", "Male 5", false, R.drawable.avatar_male_05),
        AnimeAvatarOption("male_06", "Male 6", false, R.drawable.avatar_male_06),
        AnimeAvatarOption("male_07", "Male 7", false, R.drawable.avatar_male_07),
        AnimeAvatarOption("male_08", "Male 8", false, R.drawable.avatar_male_08),
        AnimeAvatarOption("male_09", "Male 9", false, R.drawable.avatar_male_09),
        AnimeAvatarOption("male_10", "Male 10", false, R.drawable.avatar_male_10)
    )

    val femaleAvatars: List<AnimeAvatarOption> = listOf(
        AnimeAvatarOption("female_01", "Female 1", true, R.drawable.avatar_female_01),
        AnimeAvatarOption("female_02", "Female 2", true, R.drawable.avatar_female_02),
        AnimeAvatarOption("female_03", "Female 3", true, R.drawable.avatar_female_03),
        AnimeAvatarOption("female_04", "Female 4", true, R.drawable.avatar_female_04),
        AnimeAvatarOption("female_05", "Female 5", true, R.drawable.avatar_female_05),
        AnimeAvatarOption("female_06", "Female 6", true, R.drawable.avatar_female_06),
        AnimeAvatarOption("female_07", "Female 7", true, R.drawable.avatar_female_07),
        AnimeAvatarOption("female_08", "Female 8", true, R.drawable.avatar_female_08),
        AnimeAvatarOption("female_09", "Female 9", true, R.drawable.avatar_female_09),
        AnimeAvatarOption("female_10", "Female 10", true, R.drawable.avatar_female_10)
    )

    val allAvatars: List<AnimeAvatarOption> = maleAvatars + femaleAvatars

    var currentAvatarIdState by mutableStateOf<String?>(null)
        private set

    var currentNicknameState by mutableStateOf<String?>(null)
        private set

    fun getSelectedAvatarId(context: Context): String {
        val cached = currentAvatarIdState
        if (cached != null) return cached
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_AVATAR_ID, "male_01")
            ?.takeIf { id -> allAvatars.any { it.id == id } }
            ?: "male_01"
        currentAvatarIdState = saved
        return saved
    }

    fun setSelectedAvatarId(context: Context, avatarId: String) {
        val valid = allAvatars.firstOrNull { it.id == avatarId }?.id ?: "male_01"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AVATAR_ID, valid)
            .apply()
        currentAvatarIdState = valid
    }

    @DrawableRes
    fun getSelectedAvatarRes(context: Context): Int {
        val id = getSelectedAvatarId(context)
        return allAvatars.firstOrNull { it.id == id }?.resId ?: R.drawable.avatar_male_01
    }

    @DrawableRes
    fun getAvatarResById(avatarId: String): Int {
        return allAvatars.firstOrNull { it.id == avatarId }?.resId ?: R.drawable.avatar_male_01
    }

    fun getLocalNickname(context: Context): String {
        val cached = currentNicknameState
        if (cached != null) return cached
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOCAL_NICKNAME, "Cinephile")
            ?.takeIf { it.isNotBlank() }
            ?: "Cinephile"
        currentNicknameState = saved
        return saved
    }

    fun setLocalNickname(context: Context, nickname: String) {
        val clean = nickname.trim().ifBlank { "Cinephile" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCAL_NICKNAME, clean)
            .apply()
        currentNicknameState = clean
    }
}
