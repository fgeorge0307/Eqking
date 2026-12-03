package com.geofelixprimesolution.eqking.audio

import java.util.Locale
import kotlin.math.ln

/**
 * Parsed EQ preset ready to apply to Eqking's 8-band DSP engine and optionally save to Room.
 *
 * All [bands] are normalized in `[-1f, 1f]` (representing `-15 dB .. +15 dB`),
 * and [masterGain] is normalized in `[-1f, 1f]` (representing `-15 dB .. +15 dB`).
 */
data class ImportedEqPreset(
    val name: String,
    val bands: List<Float>,
    val masterGain: Float,
    val isSpatialAudioEnabled: Boolean,
    val sourceFormat: String
)

/**
 * Pure-Kotlin, zero-reflection, R8-safe and JVM-test-safe exporter/importer for EQ presets.
 *
 * Supported formats:
 * - **AutoEQ GraphicEQ** (`GraphicEQ: f1 g1; f2 g2; ...`) with optional Eqking metadata headers
 *   (`# Eqking Preset:`, `# SpatialAudio:`, `# MasterGainDb:`) and/or `Preamp: X dB`.
 *   Multi-band AutoEQ curves (10-band, 127-band, etc.) are interpolated onto Eqking's 8 center
 *   frequencies using logarithmic frequency interpolation.
 * - **Equalizer APO Parametric / FixedBand** (`Filter N: ON PK Fc <freq> Hz Gain <gain> dB`).
 * - **Eqking JSON** (`{"format":"eqking-v1","name":...,"bandsDb":[...]}`).
 */
object EqPresetTransfer {

    /** Eqking's 8 graphic EQ center frequencies in Hz. */
    val CENTER_FREQUENCIES_HZ: DoubleArray = doubleArrayOf(
        62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0
    )

    private const val MAX_GAIN_DB = 15.0

    /**
     * Exports a preset in universal AutoEQ `GraphicEQ:` format with Eqking metadata comments.
     * Compatible with Wavelet, AutoEQ, Equalizer APO, Peace EQ, and re-importing into Eqking.
     */
    fun exportAsGraphicEq(
        name: String,
        bands: List<Float>,
        masterGain: Float = 0f,
        isSpatialAudioEnabled: Boolean = false
    ): String {
        val cleanName = name.replace("\n", " ").replace("\r", " ").trim().ifEmpty { "Custom Wave" }
        val gainDb = (masterGain.coerceIn(-1f, 1f) * MAX_GAIN_DB)
        val pairs = CENTER_FREQUENCIES_HZ.indices.joinToString(separator = "; ") { idx ->
            val hz = CENTER_FREQUENCIES_HZ[idx].toInt()
            val db = bands.getOrElse(idx) { 0f }.coerceIn(-1f, 1f) * MAX_GAIN_DB
            String.format(Locale.US, "%d %.1f", hz, db)
        }
        return buildString {
            appendLine("# Eqking Preset: $cleanName")
            appendLine("# SpatialAudio: $isSpatialAudioEnabled")
            appendLine(String.format(Locale.US, "# MasterGainDb: %.1f", gainDb))
            append("GraphicEQ: ")
            append(pairs)
        }
    }

    /** Exports a preset in clean, human-readable Eqking JSON (`eqking-v1`) without reflection. */
    fun exportAsJson(
        name: String,
        bands: List<Float>,
        masterGain: Float = 0f,
        isSpatialAudioEnabled: Boolean = false
    ): String {
        val cleanName = escapeJson(name.trim().ifEmpty { "Custom Wave" })
        val gainDb = (masterGain.coerceIn(-1f, 1f) * MAX_GAIN_DB)
        val dbArray = CENTER_FREQUENCIES_HZ.indices.joinToString(separator = ", ") { idx ->
            val db = bands.getOrElse(idx) { 0f }.coerceIn(-1f, 1f) * MAX_GAIN_DB
            String.format(Locale.US, "%.1f", db)
        }
        return buildString {
            appendLine("{")
            appendLine("  \"format\": \"eqking-v1\",")
            appendLine("  \"name\": \"$cleanName\",")
            appendLine("  \"spatialAudio\": $isSpatialAudioEnabled,")
            appendLine(String.format(Locale.US, "  \"masterGainDb\": %.1f,", gainDb))
            appendLine("  \"bandsDb\": [$dbArray]")
            append("}")
        }
    }

    /**
     * Parses an imported preset from AutoEQ GraphicEQ `.txt`, Equalizer APO parametric `.txt`,
     * or Eqking JSON text.
     */
    fun parseImport(
        rawText: String,
        fallbackName: String = "Imported Wave"
    ): Result<ImportedEqPreset> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Preset text is empty."))
        }

        // 1. Try Eqking JSON
        if (trimmed.startsWith("{")) {
            val jsonResult = parseJson(trimmed, fallbackName)
            if (jsonResult != null) return Result.success(jsonResult)
        }

        // 2. Try AutoEQ GraphicEQ line(s)
        val graphicEqResult = parseGraphicEq(trimmed, fallbackName)
        if (graphicEqResult != null) return Result.success(graphicEqResult)

        // 3. Try Equalizer APO Parametric / FixedBand filter lines
        val parametricResult = parseParametricApo(trimmed, fallbackName)
        if (parametricResult != null) return Result.success(parametricResult)

        return Result.failure(
            IllegalArgumentException("Unsupported format. Paste an AutoEQ GraphicEQ, Equalizer APO, or Eqking JSON preset.")
        )
    }

    private fun parseGraphicEq(text: String, fallbackName: String): ImportedEqPreset? {
        val graphicLineRegex = Regex("""(?im)^GraphicEQ\s*:\s*(.+)$""")
        val match = graphicLineRegex.find(text) ?: return null
        val payload = match.groupValues[1]

        val points = payload.split(';')
            .mapNotNull { entry ->
                val tokens = entry.trim().split(Regex("""\s+"""))
                if (tokens.size < 2) return@mapNotNull null
                val freq = tokens[0].toDoubleOrNull() ?: return@mapNotNull null
                val db = tokens[1].toDoubleOrNull() ?: return@mapNotNull null
                if (!freq.isFinite() || freq <= 0.0 || !db.isFinite()) return@mapNotNull null
                freq to db
            }
            .sortedBy { it.first }

        if (points.isEmpty()) return null

        val headerName = extractCommentValue(text, "Eqking Preset")
        val spatial = extractCommentValue(text, "SpatialAudio")?.toBooleanStrictOrNull() ?: false
        val gainDb = extractCommentValue(text, "MasterGainDb")?.toDoubleOrNull()
            ?: extractPreampDb(text)
            ?: 0.0

        val bands = resampleToEightBands(points)
        val normalizedGain = dbToNormalized(gainDb)
        val resolvedName = headerName?.ifBlank { null } ?: fallbackName.ifBlank { "Imported Wave" }

        return ImportedEqPreset(
            name = resolvedName,
            bands = bands,
            masterGain = normalizedGain,
            isSpatialAudioEnabled = spatial,
            sourceFormat = if (headerName != null) "Eqking GraphicEQ" else "AutoEQ GraphicEQ"
        )
    }

    private fun parseParametricApo(text: String, fallbackName: String): ImportedEqPreset? {
        val filterRegex = Regex(
            """(?i)Filter\s+\d+\s*:\s*ON\s+\w+\s+Fc\s+([0-9]+(?:\.[0-9]+)?)\s*Hz\s+Gain\s+([+-]?[0-9]+(?:\.[0-9]+)?)\s*dB"""
        )
        val points = filterRegex.findAll(text)
            .mapNotNull { match ->
                val freq = match.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
                val db = match.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
                if (!freq.isFinite() || freq <= 0.0 || !db.isFinite()) return@mapNotNull null
                freq to db
            }
            .toList()
            .sortedBy { it.first }

        if (points.isEmpty()) return null

        val gainDb = extractPreampDb(text) ?: 0.0
        val headerName = extractCommentValue(text, "Eqking Preset")
        val resolvedName = headerName?.ifBlank { null } ?: fallbackName.ifBlank { "AutoEQ Parametric" }

        return ImportedEqPreset(
            name = resolvedName,
            bands = resampleToEightBands(points),
            masterGain = dbToNormalized(gainDb),
            isSpatialAudioEnabled = false,
            sourceFormat = "Equalizer APO"
        )
    }

    private fun parseJson(text: String, fallbackName: String): ImportedEqPreset? {
        val bandsDbMatch = Regex(""""bandsDb"\s*:\s*\[([^]]+)]""").find(text)
        val bandsNormMatch = if (bandsDbMatch == null) {
            Regex(""""bands"\s*:\s*\[([^]]+)]""").find(text)
        } else null

        val rawArray = (bandsDbMatch ?: bandsNormMatch)?.groupValues?.get(1) ?: return null
        val values = rawArray.split(',')
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it.isFinite() }

        if (values.size != CENTER_FREQUENCIES_HZ.size) return null

        val normalizedBands = if (bandsDbMatch != null) {
            values.map { dbToNormalized(it) }
        } else {
            values.map { it.toFloat().coerceIn(-1f, 1f) }
        }

        val nameMatch = Regex(""""name"\s*:\s*"((?:\\.|[^"\\])*)"""").find(text)
        val parsedName = nameMatch?.groupValues?.get(1)?.let { unescapeJson(it) }?.trim()
        val spatialMatch = Regex(""""spatialAudio"\s*:\s*(true|false)""").find(text)
        val spatial = spatialMatch?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: false
        val gainDbMatch = Regex(""""masterGainDb"\s*:\s*([+-]?[0-9]+(?:\.[0-9]+)?)""").find(text)
        val gainDb = gainDbMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

        return ImportedEqPreset(
            name = parsedName?.ifBlank { null } ?: fallbackName.ifBlank { "Imported Wave" },
            bands = normalizedBands,
            masterGain = dbToNormalized(gainDb),
            isSpatialAudioEnabled = spatial,
            sourceFormat = "Eqking JSON"
        )
    }

    /**
     * Resamples an arbitrary list of `(frequencyHz, gainDb)` control points onto Eqking's
     * 8 center frequencies using logarithmic frequency interpolation (`ln(f)`), matching
     * human pitch perception and AutoEQ's interpolation curve.
     */
    internal fun resampleToEightBands(sortedPoints: List<Pair<Double, Double>>): List<Float> {
        // Merge duplicate frequencies by averaging
        val merged = sortedPoints
            .groupBy { it.first }
            .entries
            .sortedBy { it.key }
            .map { (freq, entries) -> freq to entries.map { it.second }.average() }

        return CENTER_FREQUENCIES_HZ.map { targetHz ->
            val interpolatedDb = when {
                merged.size == 1 -> merged[0].second
                targetHz <= merged.first().first -> merged.first().second
                targetHz >= merged.last().first -> merged.last().second
                else -> {
                    var idx = 0
                    while (idx < merged.size - 2 && merged[idx + 1].first < targetHz) {
                        idx++
                    }
                    val (f0, g0) = merged[idx]
                    val (f1, g1) = merged[idx + 1]
                    val logSpan = ln(f1) - ln(f0)
                    if (logSpan <= 0.0) {
                        g0
                    } else {
                        val t = ((ln(targetHz) - ln(f0)) / logSpan).coerceIn(0.0, 1.0)
                        g0 + (g1 - g0) * t
                    }
                }
            }
            dbToNormalized(interpolatedDb)
        }
    }

    private fun dbToNormalized(db: Double): Float {
        if (!db.isFinite()) return 0f
        return (db / MAX_GAIN_DB).toFloat().coerceIn(-1f, 1f)
    }

    private fun extractCommentValue(text: String, key: String): String? {
        val regex = Regex("""(?im)^#\s*${Regex.escape(key)}\s*:\s*(.+)$""")
        return regex.find(text)?.groupValues?.get(1)?.trim()
    }

    private fun extractPreampDb(text: String): Double? {
        val regex = Regex("""(?im)^Preamp\s*:\s*([+-]?[0-9]+(?:\.[0-9]+)?)\s*dB""")
        return regex.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun escapeJson(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescapeJson(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    '\\' -> append('\\')
                    '"' -> append('"')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}
