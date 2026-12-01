package com.derekwinters.vocabulary.data

import androidx.room.TypeConverter
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/**
 * Room column types. Local dates are ISO `yyyy-MM-dd` text (so they sort and compare as dates,
 * REVIEW-007), instants are epoch milliseconds, and lists and maps are JSON text. Room applies
 * these non-null converters to nullable columns too, with its own null checks.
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
    fun stringsToJson(list: List<String>): String = json.encodeToString(strings, list)

    @TypeConverter
    fun jsonToStrings(text: String): List<String> = json.decodeFromString(strings, text)

    @TypeConverter
    fun examplesToJson(list: List<Example>): String = json.encodeToString(examples, list)

    @TypeConverter
    fun jsonToExamples(text: String): List<Example> = json.decodeFromString(examples, text)

    @TypeConverter
    fun snapshotsToJson(list: List<WordSnapshot>): String = json.encodeToString(snapshots, list)

    @TypeConverter
    fun jsonToSnapshots(text: String): List<WordSnapshot> = json.decodeFromString(snapshots, text)

    @TypeConverter
    fun tagWeightUsesToJson(list: List<TagWeightUse>): String = json.encodeToString(tagWeightUses, list)

    @TypeConverter
    fun jsonToTagWeightUses(text: String): List<TagWeightUse> = json.decodeFromString(tagWeightUses, text)

    @TypeConverter
    fun weightsToJson(map: Map<String, Double>): String = json.encodeToString(weights, map)

    @TypeConverter
    fun jsonToWeights(text: String): Map<String, Double> = json.decodeFromString(weights, text)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val strings = ListSerializer(String.serializer())
        val examples = ListSerializer(Example.serializer())
        val snapshots = ListSerializer(WordSnapshot.serializer())
        val tagWeightUses = ListSerializer(TagWeightUse.serializer())
        val weights = MapSerializer(String.serializer(), Double.serializer())
    }
}
