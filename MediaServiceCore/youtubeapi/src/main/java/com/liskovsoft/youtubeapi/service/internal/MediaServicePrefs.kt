package com.liskovsoft.youtubeapi.service.internal

import android.annotation.SuppressLint
import com.liskovsoft.sharedutils.helpers.FileHelpers
import java.io.File
import com.liskovsoft.mediaserviceinterfaces.SignInService.OnAccountChange
import com.liskovsoft.mediaserviceinterfaces.oauth.Account
import com.liskovsoft.sharedutils.misc.WeakHashSet
import com.liskovsoft.sharedutils.prefs.SharedPreferencesBase
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.service.YouTubeSignInService

private const val PREF_NAME = "yt_service_prefs"

/** Listeners may flush pending writes before the generation advances and reload after the profile switch. */
@SuppressLint("StaticFieldLeak")
internal object MediaServicePrefs: SharedPreferencesBase(AppService.instance().context, PREF_NAME), OnAccountChange {
    private const val ANONYMOUS_PROFILE_NAME = "anonymous"
    private val mListeners = WeakHashSet<ProfileChangeListener>()
    private var mProfileName = ANONYMOUS_PROFILE_NAME
    private var legacyProfile: String? = null
    private val reserved = Regex("yt2_[0-9a-f]{64}")

    interface ProfileChangeListener {
        fun beforeProfileChange() {}
        fun onProfileChanged()
    }

    init {
        val signInService = YouTubeSignInService.instance()
        setProfileName(signInService.selectedAccount)
        signInService.addOnAccountChange(this)
    }

    @Volatile var generation = 0L
        private set

    @Synchronized
    override fun onAccountChanged(account: Account?) {
        mListeners.forEach { it.beforeProfileChange() }
        generation++
        setProfileName(account)
        notifyListeners()
    }

    private fun notifyListeners() {
        mListeners.forEach { it.onProfileChanged() }
    }

    @Synchronized
    private fun setProfileName(account: Account?) {
        legacyProfile = null
        if (account == null || account.isEmpty) {
            mProfileName = ANONYMOUS_PROFILE_NAME
            return
        }
        mProfileName = account.profileKey
        val legacy = account.name?.replace(' ', '_') ?: return
        if (legacy.isEmpty() || legacy == ANONYMOUS_PROFILE_NAME || reserved.matches(legacy) ||
            '/' in legacy || '\\' in legacy || '\u0000' in legacy) return

        val ownerKey = "yt_owner_$legacy"
        val owner = getString(ownerKey, null)
        if (owner == null) {
            // A shared display name cannot identify the owner of pre-upgrade data.
            val ambiguous = YouTubeSignInService.instance().accounts.any {
                it.name?.replace(' ', '_') == legacy && it.profileKey != mProfileName
            }
            putString(ownerKey, if (ambiguous) "" else mProfileName)
            if (ambiguous) return
        } else if (owner != mProfileName) return
        legacyProfile = legacy
    }

    fun addListener(listener: ProfileChangeListener) {
        mListeners.add(listener)
    }

    @Synchronized
    fun getProfileData(key: String): String? {
        val target = mProfileName + "_" + key
        getData(target)?.let { return it }
        val legacy = legacyProfile ?: return null
        if (getBoolean("yt_migrated_$target", false)) return null

        // Read the old file or XML value without getData's destructive XML migration.
        val oldKey = legacy + "_" + key
        val oldFile = File(FileHelpers.getFilesDir(context), "$PREF_NAME/$oldKey")
        val data = FileHelpers.getFileContents(oldFile) ?: getString(oldKey, null) ?: return null
        setData(target, data)
        if (getData(target) == data) putBoolean("yt_migrated_$target", true)
        return data
    }

    @Synchronized
    fun setProfileData(key: String, data: String?) {
        val target = mProfileName + "_" + key
        // An explicit clear must never resurrect the legacy copy.
        if (setData(target, data) && legacyProfile != null) putBoolean("yt_migrated_$target", true)
    }

    override fun getPrefsDir(): String = PREF_NAME
}