package com.derekwinters.vocabulary.data

import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The JSON format of Room's list and map columns ([Converters]). Kept out of the converter class,
 * with explicit types, so Room's KSP processor never has to resolve a plugin-generated serializer.
 */
internal object ColumnJson {
    val json: Json = Json { ignoreUnknownKeys = true }
    val strings: KSerializer<List<String>> = ListSerializer(String.serializer())
    val examples: KSerializer<List<Example>> = ListSerializer(Example.serializer())
    val snapshots: KSerializer<List<WordSnapshot>> = ListSerializer(WordSnapshot.serializer())
    val tagWeightUses: KSerializer<List<TagWeightUse>> = ListSerializer(TagWeightUse.serializer())
    val weights: KSerializer<Map<String, Double>> = MapSerializer(String.serializer(), Double.serializer())
    val registerUses: KSerializer<List<RegisterUse>> = ListSerializer(RegisterUse.serializer())
}
