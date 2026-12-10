package ca.amandeep.bcbpscanner.ui.boardingpass

import ca.amandeep.bcbpscanner.R
import java.time.Instant

// Passenger alliance membership as of December 2026.
// https://www.staralliance.com/en/members
// https://www.skyteam.com/en/about/our-members
// https://www.oneworld.com/members
private val alliances = mapOf(
    R.drawable.star_alliance to setOf(
        "A3",
        "AC",
        "AI",
        "AV",
        "AZ",
        "BR",
        "CA",
        "CM",
        "ET",
        "LH",
        "LO",
        "LX",
        "MS",
        "NH",
        "NZ",
        "OS",
        "OU",
        "SA",
        "SN",
        "SQ",
        "TG",
        "TK",
        "TP",
        "UA",
        "ZH",
    ),
    R.drawable.skyteam to setOf(
        "5D", // Aeroméxico Connect, Aeroméxico’s regional affiliate.
        "AF",
        "AM",
        "AR",
        "CI",
        "DL",
        "GA",
        "KE",
        "KL",
        "KQ",
        "ME",
        "MF",
        "MU",
        "RO",
        "SK",
        "SV",
        "UX",
        "VN",
        "VS",
    ),
    R.drawable.oneworld to setOf(
        "AA",
        "AS",
        "AT",
        "AY",
        "BA",
        "CX",
        "FJ",
        "HA",
        "IB",
        "JL",
        "MH",
        "QF",
        "QR",
        "RJ",
        "UL",
        "WY",
        // Iberia Express, Air Nostrum and Japan Transocean Air are listed affiliates.
        "I2",
        "YW",
        "NU",
    ),
)

// Asiana leaves Star Alliance at the end of December 16 in Korea.
// https://newsroom.lufthansagroup.com/en/asiana-airlines-to-exit-star-alliance/
private val asianaDeparture = Instant.parse("2026-12-16T15:00:00Z")

internal fun allianceForAirline(airline: String?, now: Instant = Instant.now()): Int? =
    if (airline == "OZ" && now < asianaDeparture) {
        R.drawable.star_alliance
    } else {
        alliances.entries.firstOrNull { airline in it.value }?.key
    }
