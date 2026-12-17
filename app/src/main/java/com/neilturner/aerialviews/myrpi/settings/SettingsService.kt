package com.neilturner.aerialviews.myrpi.settings

import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

/** Where the values live. The Android one wraps SharedPreferences; tests use a map. */
interface SettingsStore {
    /** Current values by preference key: Boolean, String or Set<String>. Unset keys are missing. */
    fun read(): Map<String, Any>

    /** Saves every entry or none. Returns false if it could not. */
    fun commit(values: Map<String, Any>): Boolean
}

sealed interface WriteResult {
    data class Saved(
        val count: Int,
    ) : WriteResult

    /** Nothing was saved. Each message names the entry that is wrong. */
    data class Rejected(
        val errors: List<String>,
    ) : WriteResult
}

/** Reads and changes the allow-listed settings in upstream's export format. Free of Android. */
class SettingsService(
    private val store: SettingsStore,
    private val allowList: Map<String, Setting> = SettingsAllowList.byFileKey,
) {
    private val separator = "|||"

    /** The listed settings that are set, one `type_key=value` per line, sorted. */
    fun read(): String {
        val values = store.read()
        return allowList.values
            .sortedBy { it.fileKey }
            .mapNotNull { setting ->
                val text = render(setting, values[setting.key]) ?: return@mapNotNull null
                "${setting.fileKey}=${escape(text)}"
            }.joinToString("\n", postfix = "\n")
    }

    /** Checks [text] and returns what would be saved, or the errors. */
    fun validate(text: String): Pair<Map<String, Any>, List<String>> {
        val properties = Properties()
        try {
            properties.load(StringReader(text))
        } catch (e: IllegalArgumentException) {
            return emptyMap<String, Any>() to listOf("the file is not readable: ${e.message}")
        }
        val values = linkedMapOf<String, Any>()
        val errors = mutableListOf<String>()
        for (name in properties.stringPropertyNames().sorted()) {
            val raw = properties.getProperty(name)
            val setting = allowList[name]
            if (setting == null) {
                errors += "$name: unknown setting"
                continue
            }
            when (val parsed = parse(setting, raw)) {
                is Parsed.Ok -> values[setting.key] = parsed.value
                is Parsed.Bad -> errors += "$name: ${parsed.message}"
            }
        }
        return values to errors
    }

    fun check(text: String): WriteResult {
        val (values, errors) = validate(text)
        return if (errors.isEmpty()) WriteResult.Saved(values.size) else WriteResult.Rejected(errors)
    }

    fun write(text: String): WriteResult {
        val (values, errors) = validate(text)
        if (errors.isNotEmpty()) return WriteResult.Rejected(errors)
        if (!store.commit(values)) return WriteResult.Rejected(listOf("could not save the settings"))
        return WriteResult.Saved(values.size)
    }

    private sealed interface Parsed {
        data class Ok(
            val value: Any,
        ) : Parsed

        data class Bad(
            val message: String,
        ) : Parsed
    }

    private fun parse(
        setting: Setting,
        raw: String,
    ): Parsed =
        when (setting.kind) {
            Kind.BOOL -> {
                when (raw) {
                    "true" -> Parsed.Ok(true)
                    "false" -> Parsed.Ok(false)
                    else -> Parsed.Bad("'$raw' is not true or false")
                }
            }

            Kind.STRING -> {
                setting.check(raw)?.let { Parsed.Bad(it) } ?: Parsed.Ok(raw)
            }

            Kind.STRING_SET -> {
                val items = if (raw.isEmpty()) emptyList() else raw.split(separator)
                val pattern = setting.elementPattern
                val unknown =
                    items.firstOrNull { if (pattern != null) !pattern.matches(it) else it !in setting.elements }
                if (unknown != null && pattern != null) {
                    Parsed.Bad("'$unknown' is not a source id (1 to 32 of a-z, 0-9 and _)")
                } else if (unknown != null) {
                    Parsed.Bad("'$unknown' is not one of ${setting.elements.sorted().joinToString(", ")}")
                } else {
                    Parsed.Ok(items.toSet())
                }
            }
        }

    /** Null when unset or stored as another type, so a wrong stored type is never returned. */
    private fun render(
        setting: Setting,
        value: Any?,
    ): String? =
        when (setting.kind) {
            Kind.BOOL -> (value as? Boolean)?.toString()
            Kind.STRING -> value as? String
            Kind.STRING_SET -> (value as? Set<*>)?.filterIsInstance<String>()?.sorted()?.joinToString(separator)
        }

    /** Same escaping as java.util.Properties.store, so upstream's importer reads it back. */
    private fun escape(value: String): String {
        val out = StringWriter()
        val p = Properties()
        p.setProperty("k", value)
        p.store(out, null)
        return out
            .toString()
            .lineSequence()
            .first { it.startsWith("k=") }
            .removePrefix("k=")
    }
}
