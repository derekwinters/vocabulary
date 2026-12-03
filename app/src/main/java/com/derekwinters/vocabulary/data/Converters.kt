package com.derekwinters.vocabulary.data

import androidx.room.TypeConverter
import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Instant
import java.time.LocalDate

/**
 * Room column types. Local dates are ISO `yyyy-MM-dd` text (so they sort and compare as dates,
 * REVIEW-007), instants are epoch milliseconds, and lists and maps are JSON text. Room applies
 * these non-null converters to nullable columns too, with its own null checks.
 *
 * The class shows Room only plain types: the JSON serializers live in [ColumnJson], outside Room's
 * view, because KSP runs before the serialization plugin generates `serializer()` and cannot
 * resolve anything typed by it.
 */
class Converters {
    @TypeConverter
    fun localDateToText(date: LocalDate): String = date.toString()

    @TypeConverter
    fun textToLocalDate(text: String): LocalDate = LocalDate.parse(text)

    @TypeConverter
    fun instantToMillis(instant: Instant): Long = instant.toEpochMilli()

    @TypeConverter
    fun millisToInstant(millis: Long): Instant = Instant.ofEpochMilli(millis)

    @TypeConverter
    fun stringsToJson(list: List<String>): String = ColumnJson.json.encodeToString(ColumnJson.strings, list)

    @TypeConverter
    fun jsonToStrings(text: String): List<String> = ColumnJson.json.decodeFromString(ColumnJson.strings, text)

    @TypeConverter
    fun examplesToJson(list: List<Example>): String = ColumnJson.json.encodeToString(ColumnJson.examples, list)

    @TypeConverter
    fun jsonToExamples(text: String): List<Example> = ColumnJson.json.decodeFromString(ColumnJson.examples, text)

    @TypeConverter
    fun snapshotsToJson(list: List<WordSnapshot>): String = ColumnJson.json.encodeToString(ColumnJson.snapshots, list)

    @TypeConverter
    fun jsonToSnapshots(text: String): List<WordSnapshot> = ColumnJson.json.decodeFromString(ColumnJson.snapshots, text)

    @TypeConverter
    fun tagWeightUsesToJson(list: List<TagWeightUse>): String = ColumnJson.json.encodeToString(ColumnJson.tagWeightUses, list)

    @TypeConverter
    fun jsonToTagWeightUses(text: String): List<TagWeightUse> = ColumnJson.json.decodeFromString(ColumnJson.tagWeightUses, text)

    @TypeConverter
    fun weightsToJson(map: Map<String, Double>): String = ColumnJson.json.encodeToString(ColumnJson.weights, map)

    @TypeConverter
    fun jsonToWeights(text: String): Map<String, Double> = ColumnJson.json.decodeFromString(ColumnJson.weights, text)

    @TypeConverter
    fun registerUsesToJson(list: List<RegisterUse>): String = ColumnJson.json.encodeToString(ColumnJson.registerUses, list)

    @TypeConverter
    fun jsonToRegisterUses(text: String): List<RegisterUse> = ColumnJson.json.decodeFromString(ColumnJson.registerUses, text)
}
