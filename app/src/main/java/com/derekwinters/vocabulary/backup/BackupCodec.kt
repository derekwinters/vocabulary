package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.words.LevelScale
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** The result of reading a backup file (BACKUP-002, BACKUP-005). */
sealed interface BackupDecode {
    /** Fully validated; nothing has been changed yet. */
    data class Valid(val file: BackupFile) : BackupDecode

    /** BACKUP-005: not a backup this app can read. [reason] is for tests and logs, never shown. */
    data class Invalid(val reason: String) : BackupDecode

    /** BACKUP-002: a backup from a newer format version. */
    data object TooNew : BackupDecode
}

/**
 * Reads and writes the backup file (BACKUP-001, BACKUP-002, BACKUP-005). Pure Kotlin: no Android
 * type and no clock; the caller supplies every date-time.
 */
object BackupCodec {
    const val FORMAT = "simple-vocabulary-backup"
    /** BACKUP-001, BACKUP-012: 2 is the 15-level scale. */
    const val FORMAT_VERSION = 2

    /** BACKUP-012: the first format version on the 15-level scale; older files are remapped. */
    const val LEVEL_SCALE_FORMAT_VERSION = 2

    /** BACKUP-005: files over 20 MB are refused. */
    const val MAX_BYTES: Long = 20L * 1024 * 1024

    const val MIME_TYPE = "application/json"

    /** BACKUP-005: the picker's types; some providers mislabel JSON. */
    val OPEN_MIME_TYPES: Array<String> = arrayOf(MIME_TYPE, "*/*")

    /** BACKUP-005. */
    const val INVALID_MESSAGE = "This file isn't a Simple Vocabulary backup"

    /** BACKUP-002. */
    const val TOO_NEW_MESSAGE = "This backup was made by a newer version of Simple Vocabulary. Update the app, then try again."

    /**
     * Unknown fields are ignored at every level (BACKUP-002) and nulls are left out, so `traces`
     * is absent when not included (BACKUP-004). Written indented, so a person can read it.
     */
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
    }

    /** BACKUP-001: the file's text. */
    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** The message BACKUP-002 or BACKUP-005 shows for a refused file; null for a valid one. */
    fun message(decode: BackupDecode): String? = when (decode) {
        is BackupDecode.Valid -> null
        is BackupDecode.Invalid -> INVALID_MESSAGE
        BackupDecode.TooNew -> TOO_NEW_MESSAGE
    }

    /**
     * BACKUP-005: reads at most [MAX_BYTES] + 1 bytes of [input] (refusing a longer file without
     * reading the rest), decodes it as UTF-8 and validates it fully. The caller closes [input].
     */
    fun read(input: InputStream, maxBytes: Long = MAX_BYTES): BackupDecode {
        val bytes = readAtMost(input, maxBytes + 1)
        if (bytes.size > maxBytes) return BackupDecode.Invalid("larger than $maxBytes bytes")
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            return BackupDecode.Invalid("not UTF-8")
        }
        return decode(text.removePrefix("﻿"))
    }

    /**
     * BACKUP-002, BACKUP-005: `format` and `formatVersion` are checked first, so a newer file is
     * refused as newer however its other fields look; then every field, type, date and word
     * reference is checked ([BackupValidator]).
     */
    fun decode(text: String): BackupDecode {
        val root = try {
            json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            return BackupDecode.Invalid("not JSON")
        }
        if (root !is JsonObject) return BackupDecode.Invalid("not a JSON object")
        val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != FORMAT) return BackupDecode.Invalid("format is not $FORMAT")
        val version = (root["formatVersion"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()
            ?: return BackupDecode.Invalid("formatVersion is not an integer")
        if (version < 1) return BackupDecode.Invalid("formatVersion $version")
        if (version > FORMAT_VERSION) return BackupDecode.TooNew
        val file = try {
            json.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (e: RuntimeException) {
            // SerializationException for a missing field or wrong shape; NumberFormatException or
            // IllegalStateException for a primitive of the wrong type.
            return BackupDecode.Invalid("fields: ${e.message}")
        }
        val problem = BackupValidator.firstProblem(file)
        if (problem != null) return BackupDecode.Invalid(problem)
        return BackupDecode.Valid(if (version < LEVEL_SCALE_FORMAT_VERSION) remapLevelScale(file) else file)
    }

    /**
     * BACKUP-012, WORD-014: a file from the 12-level scale with its level, score and level events
     * remapped; word references, placements and traces stay as written. Decided by
     * `formatVersion` alone, never by the values (BACKUP-012 invariant).
     */
    private fun remapLevelScale(file: BackupFile): BackupFile {
        val level = LevelScale.level(file.level.level)
        return file.copy(
            level = file.level.copy(level = level, score = LevelScale.score(file.level.score, level)),
            levelEvents = file.levelEvents.map { e ->
                val before = LevelScale.level(e.levelBefore)
                val after = LevelScale.level(e.levelAfter)
                e.copy(
                    levelBefore = before,
                    levelAfter = after,
                    scoreBefore = LevelScale.score(e.scoreBefore, before),
                    scoreAfter = LevelScale.score(e.scoreAfter, after),
                )
            },
        )
    }

    private fun readAtMost(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (total < limit) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), limit - total).toInt())
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toByteArray()
    }
}
