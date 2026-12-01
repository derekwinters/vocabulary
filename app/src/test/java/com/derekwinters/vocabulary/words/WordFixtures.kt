package com.derekwinters.vocabulary.words

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * The test word list, `src/test/resources/vocabulary/words-fixture.json`, cut from the generated
 * dataset: ten placement-eligible words a level. It is smaller than WORD-005 asks of the shipped
 * list, so tests load it with [LIMITS].
 */
object WordFixtures {
    val LIMITS = DatasetLimits(minWordsPerLevel = 10, minPlacementEligiblePerLevel = 10)

    val text: String by lazy {
        checkNotNull(WordFixtures::class.java.getResource("/vocabulary/words-fixture.json")) {
            "words-fixture.json not on the test classpath"
        }.readText(Charsets.UTF_8)
    }

    val dataset: Dataset by lazy { load(text) }

    val words: List<Word> get() = dataset.words

    val index: WordIndex by lazy { WordIndex(dataset.words) }

    fun word(id: String): Word = checkNotNull(index.byId(id)) { "no fixture word $id" }

    /** Loads [json] strictly with [LIMITS]. */
    fun load(json: String): Dataset = (DatasetParser.load(json, strict = true, limits = LIMITS) as DatasetLoad.Loaded).dataset

    /** The fixture with its top-level object changed by [block]. */
    fun mutate(block: (MutableMap<String, JsonElement>) -> Unit): String {
        val root = Json.parseToJsonElement(text).jsonObject.toMutableMap()
        block(root)
        return JsonObject(root).toString()
    }

    /** The fixture with word [id] changed by [block]. */
    fun mutateWord(id: String, block: (MutableMap<String, JsonElement>) -> Unit): String = mutate { root ->
        root["words"] = JsonArray(
            root.getValue("words").jsonArray.map { element ->
                val w = element.jsonObject
                if (w["id"].toString() == "\"$id\"") JsonObject(w.toMutableMap().also(block)) else w
            },
        )
    }
}
