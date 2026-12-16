package ca.amandeep.bcbpscanner.flightlog

import java.util.UUID

internal class RestorePlan(
    val original: List<FlightLogEntry>,
    val flights: List<FlightLogEntry>,
    incomingCount: Int,
) {
    val added = flights.size - original.size
    val updated = original.indices.count { original[it] != flights[it] }
    val skipped = incomingCount - added - updated
}

internal object FlightLogMerger {
    fun preview(original: List<FlightLogEntry>, incoming: List<FlightLogEntry>): RestorePlan {
        val flights = original.toMutableList()
        val ids = original.mapTo(mutableSetOf()) { it.id }
        val byRoute = mutableMapOf<String, MutableList<Int>>()

        fun indices(entry: FlightLogEntry) = byRoute.getOrPut(entry.from + entry.to + entry.carrier + ":" + entry.flightNumber) {
            mutableListOf()
        }
        original.forEachIndexed { index, entry -> indices(entry).add(index) }
        for (entry in incoming) {
            val candidates = indices(entry)
            val index = candidates.firstOrNull { flights[it].isSameFlightAs(entry) }
                ?: candidates.firstOrNull {
                    val local = flights[it]
                    val sameSource = local.scannedDate == entry.scannedDate || local.date == entry.scannedDate ||
                        local.scannedDate == entry.date || (local.barcode != null && local.barcode == entry.barcode)
                    sameSource && local.hasSameFlightDetails(entry)
                }
            if (index == null) {
                candidates.add(flights.size)
                val id = if (ids.add(entry.id)) entry.id else UUID.randomUUID().toString().also(ids::add)
                flights.add(entry.copy(id = id))
            } else {
                flights[index] = enrich(flights[index], entry)
            }
        }
        return RestorePlan(original, flights, incoming.size)
    }

    // A backup can fill gaps, but it must never roll back a local correction or a newer pass.
    private fun enrich(local: FlightLogEntry, incoming: FlightLogEntry): FlightLogEntry {
        val useCorrection = local.date == local.scannedDate && incoming.date != incoming.scannedDate
        val barcode = local.barcode ?: incoming.barcode?.takeIf {
            (local.seat == null || it.details?.seat == null || local.seat == it.details?.seat) &&
                (
                    local.securityIndicator == null || it.details?.securityIndicator == null ||
                        local.securityIndicator == it.details?.securityIndicator
                )
        }
        val details = barcode?.details
        return local.copy(
            date = if (useCorrection) incoming.date else local.date,
            marketingCarrier = local.marketingCarrier ?: incoming.marketingCarrier,
            barcode = barcode,
            fallback = FlightDetails(
                passenger = local.fallback.passenger ?: incoming.passenger.takeIf { details?.passenger == null },
                bookingReference = local.fallback.bookingReference ?: incoming.bookingReference.takeIf {
                    details?.bookingReference == null
                },
                seat = local.fallback.seat ?: incoming.seat.takeIf { details?.seat == null },
                securityIndicator =
                    local.fallback.securityIndicator ?: incoming.securityIndicator.takeIf { details?.securityIndicator == null },
            ),
        )
    }
}
