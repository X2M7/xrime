/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.osfans.trime.data.prefs

import com.osfans.trime.core.RimeApi
import com.osfans.trime.core.RimeConfig
import com.osfans.trime.core.RimeSchema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber

enum class InputLayout { T9, FULL_PINYIN }

enum class ChineseVariant { SIMPLIFIED, TRADITIONAL }

data class InputSetupSelection(val layout: InputLayout, val variant: ChineseVariant)

data class InputSetupState(
    val schemaId: String,
    val schemaName: String,
    val selection: InputSetupSelection?,
)

enum class InputSetupFailure { UNAVAILABLE_SCHEMA, UNSUPPORTED_CONFIGURATION, PENDING_INPUT, APPLY_FAILED }

class InputSetupException(
    val reason: InputSetupFailure,
    val previousRestored: Boolean = true,
    cause: Throwable? = null,
) : IllegalStateException(reason.name, cause)

internal data class InputSetupEngineState(
    val schemaId: String,
    val schemaName: String,
    val t9: Boolean,
    val keyboard: String,
    val switches: Set<String>,
    val simplifierOption: String?,
)

internal interface InputSetupEngine {
    suspend fun state(): InputSetupEngineState

    suspend fun enabledSchemas(): Set<String>

    suspend fun isEmpty(): Boolean

    suspend fun selectSchema(id: String): Boolean

    suspend fun getOption(name: String): Boolean

    suspend fun setOption(name: String, value: Boolean)

    suspend fun clearPrediction()

    fun preferredFullSchema(): String

    fun rememberFullSchema(id: String)
}

internal fun readInputSchemaState(schema: RimeSchema, name: String = ""): InputSetupEngineState {
    val id = schema.schemaId
    return InputSetupEngineState(
        id,
        name,
        schema.isPinyinT9,
        schema.keyboard,
        schema.switches.flatMap { if (it.name.isEmpty()) it.options else listOf(it.name) }.toSet(),
        if (id in setOf("luna_pinyin", "luna_pinyin_simp", "luna_pinyin_t9")) {
            RimeConfig.openSchema(id).use { config ->
                val filters = config.getList("engine/filters", RimeConfig::getString)
                val conversion = config.getString("simplifier/opencc_config").orEmpty().ifEmpty { "t2s.json" }
                if ("simplifier" in filters && conversion == "t2s.json") {
                    config.getString("simplifier/option_name").orEmpty().ifEmpty { "simplification" }
                } else {
                    null
                }
            }
        } else {
            null
        },
    )
}

internal class RimeInputSetupEngine(private val rime: RimeApi) : InputSetupEngine {
    override suspend fun state() = readInputSchemaState(rime.currentSchema(), rime.statusCached.schemaName)

    override suspend fun enabledSchemas() = rime.selectedSchemata().map { it.id }.toSet()

    override suspend fun isEmpty() = rime.getRawInput().isEmpty() &&
        (!rime.statusCached.isComposing || rime.candidateSnapshotCached.isPrediction)

    override suspend fun selectSchema(id: String) = rime.selectSchema(id)

    override suspend fun getOption(name: String) = rime.getRuntimeOption(name)

    override suspend fun setOption(name: String, value: Boolean) = rime.setRuntimeOption(name, value)

    override suspend fun clearPrediction() = rime.clearPredictionContext()

    override fun preferredFullSchema(): String = AppPrefs.defaultInstance().general.lastFullPinyinSchema.getValue()

    override fun rememberFullSchema(id: String) {
        try {
            val preference = AppPrefs.defaultInstance().general.lastFullPinyinSchema
            if (preference.getValue() != id) preference.setValue(id)
        } catch (failure: Exception) {
            // The native change already succeeded; a failed preference write must not
            // falsely report that it was rolled back.
            Timber.e(failure, "Unable to remember the full-pinyin schema")
        }
    }
}

/** Settings and onboarding use the same native schema/option selection, without deployment. */
object InputSetupController {
    suspend fun inspect(rime: RimeApi): InputSetupState = rime.inspectInputSetup()

    suspend fun apply(rime: RimeApi, selection: InputSetupSelection): InputSetupState = rime.configureInput(selection)

    internal suspend fun inspect(engine: InputSetupEngine): InputSetupState {
        val state = engine.state()
        val option = variantOption(state)
        return InputSetupState(
            state.schemaId,
            state.schemaName,
            option?.let {
                InputSetupSelection(
                    if (state.t9) InputLayout.T9 else InputLayout.FULL_PINYIN,
                    if (engine.getOption(it)) ChineseVariant.SIMPLIFIED else ChineseVariant.TRADITIONAL,
                )
            },
        )
    }

    internal suspend fun apply(engine: InputSetupEngine, selection: InputSetupSelection): InputSetupState {
        if (!engine.isEmpty()) throw InputSetupException(InputSetupFailure.PENDING_INPUT)
        val previous = engine.state()
        // Rime may reset named switches on a schema change. Restore them on failure as well.
        // The prediction setter represents a global preference, so it is deliberately excluded.
        val previousOptions = mutableMapOf<String, Boolean>()
        (previous.switches + "ascii_mode").filter { it.isNotEmpty() && it != "prediction" }.forEach {
            previousOptions[it] = engine.getOption(it)
        }
        val enabled = engine.enabledSchemas()
        val preferredFull = engine.preferredFullSchema()
        val target = when (selection.layout) {
            InputLayout.T9 -> "luna_pinyin_t9"
            // Existing users of the simplified schema keep its customizations.
            // Fresh installations use one full-pinyin schema for both variants.
            InputLayout.FULL_PINYIN -> when {
                previous.schemaId == "luna_pinyin_simp" && "luna_pinyin_simp" in enabled -> "luna_pinyin_simp"
                previous.schemaId == "luna_pinyin" && "luna_pinyin" in enabled -> "luna_pinyin"
                preferredFull in setOf("luna_pinyin", "luna_pinyin_simp") && preferredFull in enabled -> preferredFull
                "luna_pinyin" in enabled -> "luna_pinyin"
                else -> "luna_pinyin_simp"
            }
        }
        if (target !in enabled) throw InputSetupException(InputSetupFailure.UNAVAILABLE_SCHEMA)
        var changed = false
        try {
            if (target != previous.schemaId) {
                changed = true
                engine.clearPrediction()
                if (!engine.selectSchema(target)) throw InputSetupException(InputSetupFailure.APPLY_FAILED)
            }
            val current = engine.state()
            if (current.schemaId != target) throw InputSetupException(InputSetupFailure.APPLY_FAILED)
            val option = variantOption(current)
                ?: throw InputSetupException(InputSetupFailure.UNSUPPORTED_CONFIGURATION)
            val simplified = selection.variant == ChineseVariant.SIMPLIFIED
            if (engine.getOption(option) != simplified) {
                changed = true
                engine.clearPrediction()
                engine.setOption(option, simplified)
            }
            val confirmed = inspect(engine)
            if (confirmed.schemaId != target || confirmed.selection != selection) {
                throw InputSetupException(InputSetupFailure.APPLY_FAILED)
            }
            val fullSchema = if (previous.schemaId in setOf("luna_pinyin", "luna_pinyin_simp") && variantOption(previous) != null) {
                previous.schemaId
            } else {
                target.takeIf { it in setOf("luna_pinyin", "luna_pinyin_simp") }
            }
            fullSchema?.let(engine::rememberFullSchema)
            return confirmed
        } catch (failure: Exception) {
            val restored = if (!changed) {
                true
            } else {
                withContext(NonCancellable) {
                    runCatching {
                        if (engine.state().schemaId != previous.schemaId && !engine.selectSchema(previous.schemaId)) {
                            return@runCatching false
                        }
                        previousOptions.forEach { (name, value) -> engine.setOption(name, value) }
                        engine.state().schemaId == previous.schemaId &&
                            previousOptions.all { (name, value) -> engine.getOption(name) == value }
                    }.getOrDefault(false)
                }
            }
            if (failure is CancellationException) {
                if (!restored) failure.addSuppressed(InputSetupException(InputSetupFailure.APPLY_FAILED, previousRestored = false))
                throw failure
            }
            throw InputSetupException(
                (failure as? InputSetupException)?.reason ?: InputSetupFailure.APPLY_FAILED,
                restored,
                failure,
            )
        }
    }

    // Rime runtime switches can reset when Android terminates the process. Only
    // restore an explicit choice, using the same schema checks as the picker.
    internal fun rememberVariant(state: InputSetupState) {
        val variant = state.selection?.variant ?: return
        val preference = AppPrefs.defaultInstance().general.pinyinVariant
        if (preference.getValue() != variant.name) preference.setValue(variant.name)
    }

    internal fun restoredVariant(state: InputSetupEngineState, saved: String): Pair<String, Boolean>? {
        val variant = ChineseVariant.entries.firstOrNull { it.name == saved } ?: return null
        val option = variantOption(state) ?: return null
        return option to (variant == ChineseVariant.SIMPLIFIED)
    }

    private fun variantOption(state: InputSetupEngineState): String? {
        val option = when (state.schemaId) {
            "luna_pinyin_t9" -> {
                if (!state.t9 || state.keyboard != "luna_pinyin_t9") return null
                "simplification"
            }

            "luna_pinyin" -> {
                if (state.t9 || state.keyboard == "luna_pinyin_t9") return null
                "simplification"
            }

            "luna_pinyin_simp" -> {
                if (state.t9 || state.keyboard == "luna_pinyin_t9") return null
                "zh_simp"
            }

            else -> return null
        }
        return option.takeIf { it in state.switches && it == state.simplifierOption }
    }
}
