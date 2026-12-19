package ca.amandeep.bcbpscanner.ui.boardingpass

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation

// New and refreshed brand marks sourced from https://github.com/soaring-symbols/soaring-symbols/tree/492b15505c435e7f609eb04eb048049854c0d73d/airlines
private data class AirlineLogos(val horizontal: Int, val square: Int)

// Square mark references and asset provenance are in docs/flight-log-marks.md.
internal fun flightLogIcon(carrier: String): Int? = iconMap[carrier]?.square

private val iconMap = mapOf(
    "3U" to AirlineLogos(R.drawable.x3u, R.drawable.mark_x3u),
    "4C" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "4N" to AirlineLogos(R.drawable.x4n, R.drawable.mark_x4n),
    "5D" to AirlineLogos(R.drawable.am, R.drawable.mark_am),
    "5J" to AirlineLogos(R.drawable.x5j, R.drawable.mark_x5j),
    "5T" to AirlineLogos(R.drawable.x5t, R.drawable.mark_x5t),
    "6B" to AirlineLogos(R.drawable.tui, R.drawable.mark_tui),
    "6E" to AirlineLogos(R.drawable.x6e, R.drawable.mark_x6e),
    "9C" to AirlineLogos(R.drawable.x9c, R.drawable.mark_x9c),
    "A3" to AirlineLogos(R.drawable.a3, R.drawable.mark_a3),
    "AA" to AirlineLogos(R.drawable.aa, R.drawable.mark_aa),
    "AC" to AirlineLogos(R.drawable.ac, R.drawable.mark_ac),
    "AD" to AirlineLogos(R.drawable.ad, R.drawable.mark_ad),
    "AF" to AirlineLogos(R.drawable.af, R.drawable.mark_af),
    "AI" to AirlineLogos(R.drawable.ai, R.drawable.mark_ai),
    "AK" to AirlineLogos(R.drawable.ak, R.drawable.mark_ak),
    "AM" to AirlineLogos(R.drawable.am, R.drawable.mark_am),
    "AR" to AirlineLogos(R.drawable.ar, R.drawable.mark_ar),
    "AS" to AirlineLogos(R.drawable.`as`, R.drawable.mark_as),
    "AT" to AirlineLogos(R.drawable.at, R.drawable.mark_at),
    "AV" to AirlineLogos(R.drawable.av, R.drawable.mark_av),
    "AY" to AirlineLogos(R.drawable.ay, R.drawable.mark_ay),
    "AZ" to AirlineLogos(R.drawable.az, R.drawable.mark_az),
    "B6" to AirlineLogos(R.drawable.b6, R.drawable.mark_b6),
    "BA" to AirlineLogos(R.drawable.ba, R.drawable.mark_ba),
    "BR" to AirlineLogos(R.drawable.br, R.drawable.mark_br),
    "BY" to AirlineLogos(R.drawable.tui, R.drawable.mark_tui),
    "CA" to AirlineLogos(R.drawable.ca, R.drawable.mark_ca),
    "CI" to AirlineLogos(R.drawable.ci, R.drawable.mark_ci),
    "CM" to AirlineLogos(R.drawable.cm, R.drawable.mark_cm),
    "CX" to AirlineLogos(R.drawable.cx, R.drawable.mark_cx),
    "CZ" to AirlineLogos(R.drawable.cz, R.drawable.mark_cz),
    "D8" to AirlineLogos(R.drawable.dy, R.drawable.mark_dy),
    "DE" to AirlineLogos(R.drawable.de, R.drawable.mark_de),
    "DL" to AirlineLogos(R.drawable.dl, R.drawable.mark_dl),
    "DS" to AirlineLogos(R.drawable.u2, R.drawable.mark_u2),
    "DY" to AirlineLogos(R.drawable.dy, R.drawable.mark_dy),
    "EC" to AirlineLogos(R.drawable.u2, R.drawable.mark_u2),
    "EI" to AirlineLogos(R.drawable.ei, R.drawable.mark_ei),
    "EK" to AirlineLogos(R.drawable.ek, R.drawable.mark_ek),
    "ET" to AirlineLogos(R.drawable.et, R.drawable.mark_et),
    "EW" to AirlineLogos(R.drawable.ew, R.drawable.mark_ew),
    "EY" to AirlineLogos(R.drawable.ey, R.drawable.mark_ey),
    "F8" to AirlineLogos(R.drawable.f8, R.drawable.mark_f8),
    "F9" to AirlineLogos(R.drawable.f9, R.drawable.mark_f9),
    "FD" to AirlineLogos(R.drawable.ak, R.drawable.mark_ak),
    "FI" to AirlineLogos(R.drawable.fi, R.drawable.mark_fi),
    "FJ" to AirlineLogos(R.drawable.fj, R.drawable.mark_fj),
    "FR" to AirlineLogos(R.drawable.fr, R.drawable.mark_fr),
    "FZ" to AirlineLogos(R.drawable.fz, R.drawable.mark_fz),
    "G3" to AirlineLogos(R.drawable.g3, R.drawable.mark_g3),
    "G4" to AirlineLogos(R.drawable.g4, R.drawable.mark_g4),
    "G9" to AirlineLogos(R.drawable.g9, R.drawable.mark_g9),
    "GA" to AirlineLogos(R.drawable.ga, R.drawable.mark_ga),
    "GK" to AirlineLogos(R.drawable.jq, R.drawable.mark_jq),
    "HU" to AirlineLogos(R.drawable.hu, R.drawable.mark_hu),
    "HV" to AirlineLogos(R.drawable.hv, R.drawable.mark_hv),
    "IB" to AirlineLogos(R.drawable.ib, R.drawable.mark_ib),
    "IX" to AirlineLogos(R.drawable.ix, R.drawable.mark_ix),
    "JJ" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "JL" to AirlineLogos(R.drawable.jl, R.drawable.mark_jl),
    "JQ" to AirlineLogos(R.drawable.jq, R.drawable.mark_jq),
    "KE" to AirlineLogos(R.drawable.ke, R.drawable.mark_ke),
    "KL" to AirlineLogos(R.drawable.kl, R.drawable.mark_kl),
    "KQ" to AirlineLogos(R.drawable.kq, R.drawable.mark_kq),
    "LA" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "LH" to AirlineLogos(R.drawable.lh, R.drawable.mark_lh),
    "LL" to AirlineLogos(R.drawable.ll, R.drawable.mark_ll),
    "LO" to AirlineLogos(R.drawable.lo, R.drawable.mark_lo),
    "LP" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "LS" to AirlineLogos(R.drawable.ls, R.drawable.mark_ls),
    "LX" to AirlineLogos(R.drawable.lx, R.drawable.mark_lx),
    "LY" to AirlineLogos(R.drawable.ly, R.drawable.mark_ly),
    "MF" to AirlineLogos(R.drawable.mf, R.drawable.mark_mf),
    "MH" to AirlineLogos(R.drawable.mh, R.drawable.mark_mh),
    "MS" to AirlineLogos(R.drawable.ms, R.drawable.mark_ms),
    "MU" to AirlineLogos(R.drawable.mu, R.drawable.mark_mu),
    "MX" to AirlineLogos(R.drawable.mx, R.drawable.mark_mx),
    "N0" to AirlineLogos(R.drawable.n0, R.drawable.mark_n0),
    "NH" to AirlineLogos(R.drawable.nh, R.drawable.mark_nh),
    "NZ" to AirlineLogos(R.drawable.nz, R.drawable.mark_nz),
    "OR" to AirlineLogos(R.drawable.tui, R.drawable.mark_tui),
    "OS" to AirlineLogos(R.drawable.os, R.drawable.mark_os),
    "OZ" to AirlineLogos(R.drawable.oz, R.drawable.mark_oz),
    "PC" to AirlineLogos(R.drawable.pc, R.drawable.mark_pc),
    "PD" to AirlineLogos(R.drawable.pd, R.drawable.mark_pd),
    "PR" to AirlineLogos(R.drawable.pr, R.drawable.mark_pr),
    "PZ" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "QF" to AirlineLogos(R.drawable.qf, R.drawable.mark_qf),
    "QP" to AirlineLogos(R.drawable.qp, R.drawable.mark_qp),
    "QR" to AirlineLogos(R.drawable.qr, R.drawable.mark_qr),
    "QZ" to AirlineLogos(R.drawable.ak, R.drawable.mark_ak),
    "RJ" to AirlineLogos(R.drawable.rj, R.drawable.mark_rj),
    "SC" to AirlineLogos(R.drawable.sc, R.drawable.mark_sc),
    "SG" to AirlineLogos(R.drawable.sg, R.drawable.mark_sg),
    "SK" to AirlineLogos(R.drawable.sk, R.drawable.mark_sk),
    "SN" to AirlineLogos(R.drawable.sn, R.drawable.mark_sn),
    "SQ" to AirlineLogos(R.drawable.sq, R.drawable.mark_sq),
    "SU" to AirlineLogos(R.drawable.su, R.drawable.mark_su),
    "SV" to AirlineLogos(R.drawable.sv, R.drawable.mark_sv),
    "SY" to AirlineLogos(R.drawable.sy, R.drawable.mark_sy),
    "TB" to AirlineLogos(R.drawable.tui, R.drawable.mark_tui),
    "TG" to AirlineLogos(R.drawable.tg, R.drawable.mark_tg),
    "TK" to AirlineLogos(R.drawable.tk, R.drawable.mark_tk),
    "TO" to AirlineLogos(R.drawable.hv, R.drawable.mark_hv),
    "TP" to AirlineLogos(R.drawable.tp, R.drawable.mark_tp),
    "TR" to AirlineLogos(R.drawable.tr, R.drawable.mark_tr),
    "TS" to AirlineLogos(R.drawable.ts, R.drawable.mark_ts),
    "U2" to AirlineLogos(R.drawable.u2, R.drawable.mark_u2),
    "UA" to AirlineLogos(R.drawable.ua, R.drawable.mark_ua),
    "UL" to AirlineLogos(R.drawable.ul, R.drawable.mark_ul),
    "UX" to AirlineLogos(R.drawable.ux, R.drawable.mark_ux),
    "V7" to AirlineLogos(R.drawable.v7, R.drawable.mark_v7),
    "VA" to AirlineLogos(R.drawable.va, R.drawable.mark_va),
    "VB" to AirlineLogos(R.drawable.vb, R.drawable.mark_vb),
    "VJ" to AirlineLogos(R.drawable.vj, R.drawable.mark_vj),
    "VN" to AirlineLogos(R.drawable.vn, R.drawable.mark_vn),
    "VS" to AirlineLogos(R.drawable.vs, R.drawable.mark_vs),
    "VY" to AirlineLogos(R.drawable.vy, R.drawable.mark_vy),
    "W4" to AirlineLogos(R.drawable.w6, R.drawable.mark_w6),
    "W6" to AirlineLogos(R.drawable.w6, R.drawable.mark_w6),
    "W9" to AirlineLogos(R.drawable.w6, R.drawable.mark_w6),
    "WN" to AirlineLogos(R.drawable.wn, R.drawable.mark_wn),
    "WS" to AirlineLogos(R.drawable.ws, R.drawable.mark_ws),
    "WY" to AirlineLogos(R.drawable.wy, R.drawable.mark_wy),
    "X3" to AirlineLogos(R.drawable.tui, R.drawable.mark_tui),
    "XL" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "XN" to AirlineLogos(R.drawable.xn, R.drawable.mark_xn),
    "XP" to AirlineLogos(R.drawable.xp, R.drawable.mark_xp),
    "Y4" to AirlineLogos(R.drawable.y4, R.drawable.mark_y4),
    "Z2" to AirlineLogos(R.drawable.ak, R.drawable.mark_ak),
    "ZH" to AirlineLogos(R.drawable.zh, R.drawable.mark_zh),
    // Historical codes for saved passes. Current Hawaiian flights use AS.
    "4M" to AirlineLogos(R.drawable.la, R.drawable.mark_la),
    "9W" to AirlineLogos(R.drawable.x9w, R.drawable.mark_x9w),
    "AU" to AirlineLogos(R.drawable.au, R.drawable.mark_au),
    "HA" to AirlineLogos(R.drawable.ha, R.drawable.mark_ha),
    "NK" to AirlineLogos(R.drawable.nk, R.drawable.mark_nk),
    "WG" to AirlineLogos(R.drawable.wg, R.drawable.mark_wg),
    "WO" to AirlineLogos(R.drawable.wo, R.drawable.mark_wo),
)

private val FALLBACK_IMAGE_SIZES = listOf(
    400,
    600,
    800,
    1000,
    1500,
).map { it to it / 4 }

@Composable
internal fun Airline(
    airline: String?,
    modifier: Modifier = Modifier,
    motion: TicketTransition? = null,
) {
    val logo = iconMap[airline]?.horizontal
    Row(
        modifier.heightIn(max = 70.dp),
        horizontalArrangement = Arrangement.spacedBy(if (logo != null) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.ticketPart(motion, TicketPart.Logo)) { AirlineLogo(airline, logo) }
        }
        allianceForAirline(airline)?.let {
            Icon(
                modifier = Modifier.size(32.dp).ticketDetail(motion),
                painter = painterResource(id = it),
                contentDescription = when (it) {
                    R.drawable.star_alliance -> "Star Alliance"
                    R.drawable.skyteam -> "SkyTeam"
                    R.drawable.oneworld -> "oneworld"
                    else -> "Airline alliance"
                },
                tint = Color.Unspecified,
            )
        }
    }
}

@Composable
private fun AirlineLogo(airline: String?, logo: Int?) {
    if (logo != null) {
        val painter = painterResource(id = logo)
        val intrinsicSize = painter.intrinsicSize
        val preferredWidth = when (airline) {
            "MF" -> 240.dp
            "EY" -> 195.dp
            else -> with(LocalDensity.current) { intrinsicSize.width.toDp() }
        }
        Icon(
            modifier = Modifier
                .widthIn(max = preferredWidth)
                .heightIn(max = 44.dp)
                .aspectRatio(intrinsicSize.width / intrinsicSize.height),
            painter = painter,
            contentDescription = "Airline logo",
            tint = Color.Unspecified,
        )
    } else if (airline == "Y9") {
        // This code has identified both Lynx Air and Kish Air.
        Text(
            text = airline,
            color = colorResource(R.color.boarding_pass_brand_ink),
            style = MaterialTheme.typography.titleMedium,
        )
    } else {
        val painters = FALLBACK_IMAGE_SIZES.map {
            rememberAsyncImagePainter(
                ImageRequest.Builder(LocalContext.current)
                    .apply {
                        data(data = "https://pics.avs.io/${it.first}/${it.second}/$airline.png")
                        transformations(TrimTransform)
                        scale(Scale.FIT)
                        size(Size.ORIGINAL)
                    }.build(),
            )
        }
        val states = painters.map { it.state.collectAsState().value }
        val best = states.indexOfLast { it is AsyncImagePainter.State.Success }
        if (best < 0) {
            CircularProgressIndicator(
                color = Color(0, 0, 0, 150),
            )
        } else {
            Image(
                painter = painters[best],
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
            )
        }
    }
}

private object TrimTransform : Transformation() {
    override val cacheKey: String = javaClass.name

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        var minX: Int = input.width
        var minY: Int = input.height
        var maxX = -1
        var maxY = -1
        for (y in 0 until input.height) {
            for (x in 0 until input.width) {
                val alpha = input.getPixel(x, y) shr 24 and 255
                // If the pixel is not transparent, update the bounds.
                if (alpha > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return Bitmap.createBitmap(
            input, // source
            minX, // x
            minY, // y
            maxX - minX + 1, // width
            maxY - minY + 1, // height
        )
    }

    override fun equals(other: Any?) = other is TrimTransform

    override fun hashCode() = javaClass.hashCode()
}

@Composable
@Preview(showBackground = true)
private fun PreviewAirline(
    @PreviewParameter(ArlinePreviewProvider::class) airline: String,
) {
    BCBPScannerTheme {
        Row(
            Modifier
                .wrapContentSize()
                .padding(10.dp),
        ) {
            Airline(airline)
        }
    }
}

private class ArlinePreviewProvider : PreviewParameterProvider<String> {
    override val values: Sequence<String> = iconMap.keys.asSequence()
}
