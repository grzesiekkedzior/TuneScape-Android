package io.github.grzesiekkedzior.tunescape.data.remote

/** Accepted records in source order and counts for the complete validated array. */
internal data class DecodedBatch<T>(
    val records: List<T>,
    val originalCount: Int,
    val structurallyRejectedCount: Int,
    val duplicateFieldRejectedCount: Int,
)
