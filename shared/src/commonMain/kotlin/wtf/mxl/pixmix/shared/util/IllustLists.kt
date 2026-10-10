package wtf.mxl.pixmix.shared.util

import wtf.mxl.pixmix.shared.domain.model.IllustSummary

/** Keeps feed keys unique, including duplicates within a single server response. */
internal fun mergeUniqueIllusts(
    existing: List<IllustSummary>,
    fresh: List<IllustSummary>,
): List<IllustSummary> {
    val seen = HashSet<String>(existing.size + fresh.size)
    return buildList(existing.size + fresh.size) {
        existing.forEach { if (seen.add(it.id)) add(it) }
        fresh.forEach { if (seen.add(it.id)) add(it) }
    }
}
