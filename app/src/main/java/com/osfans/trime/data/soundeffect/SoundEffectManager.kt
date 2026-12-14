/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.data.soundeffect

import android.os.ParcelFileDescriptor
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.osfans.trime.core.data.DataManager
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.ime.keyboard.InputFeedbackManager
import com.osfans.trime.util.DEFAULT_YAML_CODE_POINT_LIMIT
import com.osfans.trime.util.FileUtils
import com.osfans.trime.util.readTextAtMostCodePoints
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromString
import timber.log.Timber
import java.io.File

object SoundEffectManager {
    private val selectionLock = Any()

    private val userDir: File?
        get() {
            val parent = DataManager.resolvedUserDataDir() ?: return null
            val dest = File(parent, "soundeffect")
            return FileUtils.rename(File(parent, "sound"), dest.name).getOrElse {
                dest.apply { mkdirs() }
            }
        }

    /**
     * Descriptors are standalone files with their own key spelling (`inOrder`,
     * `keyset`), so unlike [com.osfans.trime.data.theme.ThemeYaml] no naming
     * strategy applies and unknown keys are ignored.
     */
    private val yaml = Yaml(
        configuration = YamlConfiguration(
            strictMode = false,
        ),
    )

    internal fun sounds(root: File?): Sequence<SoundEffect> {
        if (root == null) return emptySequence()
        var invalidLogged = false
        return SoundFileAccess.configNames(root).mapNotNull { name ->
            try {
                val fd = SoundFileAccess.open(root, "", name) ?: return@mapNotNull null
                val text = ParcelFileDescriptor.AutoCloseInputStream(fd).reader().use {
                    readTextAtMostCodePoints(it, DEFAULT_YAML_CODE_POINT_LIMIT, name)
                }
                val effect = yaml.decodeFromString<SoundEffect>(text)
                if (effect.name.isEmpty()) effect.copy(name = name.substringBefore('.')) else effect
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!invalidLogged) {
                    Timber.w("Key sound failure stage=CONFIG_INVALID")
                    invalidLogged = true
                }
                null
            }
        }
    }

    /** Immutable data read off-main; reading never changes the installed selection. */
    internal data class SelectionSnapshot(val name: String, val root: File, val effect: SoundEffect?)

    internal fun readSelection(name: String): SelectionSnapshot {
        // The playback worker reports a read failure separately from an unknown effect.
        val root = checkNotNull(userDir) { "Sound directory unavailable" }
        return SelectionSnapshot(name, root, getEffect(name, root))
    }

    /** Publish only the latest preference on the owner thread. */
    internal fun installSelection(snapshot: SelectionSnapshot): Boolean = synchronized(selectionLock) {
        if (soundEffectPref != snapshot.name) return@synchronized false
        activeSoundEffect = snapshot.effect
        true
    }

    private fun getEffect(name: String, root: File? = userDir) = if (name.isEmpty()) null else sounds(root).find { it.name == name }

    private var soundEffectPref by AppPrefs.defaultInstance().keyboard.customSoundEffect

    fun switchEffect(name: String) {
        val effect = getEffect(name)
        if (effect == null) {
            Timber.w("Key sound failure stage=CONFIG_UNKNOWN")
            return
        }
        switchEffect(effect)
    }

    fun switchEffect(effect: SoundEffect) {
        synchronized(selectionLock) {
            activeSoundEffect = effect
            soundEffectPref = effect.name
        }
        InputFeedbackManager.reloadSoundEffects()
    }

    fun init() {
        val selected = synchronized(selectionLock) { soundEffectPref }
        val loaded = if (selected.isEmpty()) null else getEffect(selected)
        synchronized(selectionLock) {
            if (selected == soundEffectPref) activeSoundEffect = loaded
        }
    }

    @Volatile
    var activeSoundEffect: SoundEffect? = null
        private set

    fun getAllSoundEffects(): List<SoundEffect> = sounds(userDir).toList()
}
