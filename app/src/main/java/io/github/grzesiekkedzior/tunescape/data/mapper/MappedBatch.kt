package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.DecodedBatch
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Mapping results in source order, with disjoint aggregate counts from decoding and mapping. */
internal data class MappedBatch<T>(
    val records: List<T>,
    val originalCount: Int,
    val structurallyRejectedCount: Int,
    val duplicateFieldRejectedCount: Int,
    val semanticallyRejectedCount: Int,
    val duplicateRecordCount: Int,
) {
    init {
        require(
            structurallyRejectedCount >= 0 && duplicateFieldRejectedCount >= 0 &&
                semanticallyRejectedCount >= 0 && duplicateRecordCount >= 0 &&
                originalCount.toLong() == records.size.toLong() + structurallyRejectedCount +
                duplicateFieldRejectedCount + semanticallyRejectedCount + duplicateRecordCount,
        ) { "Catalog mapping counts are inconsistent." }
    }
}

/** A nonempty decoded catalog page had no record that met the domain requirements. */
internal class RadioBrowserMappingException :
    Exception("The Radio Browser response contains no usable catalog records.")

internal suspend fun <Dto, Domain : Any> mapCatalogBatch(
    input: DecodedBatch<Dto>,
    mapRecord: (Dto, CoroutineContext) -> Domain?,
    recordId: (Domain) -> String,
    retainRejectedWindow: Boolean = false,
): MappedBatch<Domain> = withContext(Dispatchers.Default) {
    coroutineContext.ensureActive()
    val seen = HashSet<String>()
    var semanticRejections = 0
    var duplicates = 0
    val records = buildList {
        val iterator = input.records.iterator()
        while (iterator.hasNext()) {
            coroutineContext.ensureActive()
            val record = mapRecord(iterator.next(), coroutineContext)
            when {
                record == null -> semanticRejections++
                seen.add(recordId(record)) -> add(record)
                else -> duplicates++
            }
        }
    }

    coroutineContext.ensureActive()
    if (!retainRejectedWindow && input.originalCount > 0 && records.isEmpty()) return@withContext null
    MappedBatch(
        records = records,
        originalCount = input.originalCount,
        structurallyRejectedCount = input.structurallyRejectedCount,
        duplicateFieldRejectedCount = input.duplicateFieldRejectedCount,
        semanticallyRejectedCount = semanticRejections,
        duplicateRecordCount = duplicates,
    )
} ?: throw RadioBrowserMappingException()
