package com.derekwinters.vocabulary.selection

import kotlinx.serialization.Serializable

/** One of a candidate word's tags and the weight it had in a draw (SELECT-009, TAG-003). */
@Serializable
data class TagWeightUse(
    val tag: String,
    val weight: Double,
)
