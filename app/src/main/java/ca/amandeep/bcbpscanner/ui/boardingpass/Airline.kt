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
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Scale
import coil.size.Size
import coil.transform.Transformation

// New and refreshed brand marks sourced from https://github.com/soaring-symbols/soaring-symbols/tree/492b15505c435e7f609eb04eb048049854c0d73d/airlines
private val iconMap = mapOf(
    "3U" to R.drawable.x3u,
    "4C" to R.drawable.la,
    "4N" to R.drawable.x4n,
    "5D" to R.drawable.am,
    "5J" to R.drawable.x5j,
    "5T" to R.drawable.x5t,
    "6B" to R.drawable.tui,
    "6E" to R.drawable.x6e,
    "9C" to R.drawable.x9c,
    "A3" to R.drawable.a3,
    "AA" to R.drawable.aa,
    "AC" to R.drawable.ac,
    "AD" to R.drawable.ad,
    "AF" to R.drawable.af,
    "AI" to R.drawable.ai,
    "AK" to R.drawable.ak,
    "AM" to R.drawable.am,
    "AR" to R.drawable.ar,
    "AS" to R.drawable.`as`,
    "AT" to R.drawable.at,
    "AV" to R.drawable.av,
    "AY" to R.drawable.ay,
    "AZ" to R.drawable.az,
    "B6" to R.drawable.b6,
    "BA" to R.drawable.ba,
    "BR" to R.drawable.br,
    "BY" to R.drawable.tui,
    "CA" to R.drawable.ca,
    "CI" to R.drawable.ci,
    "CM" to R.drawable.cm,
    "CX" to R.drawable.cx,
    "CZ" to R.drawable.cz,
    "D8" to R.drawable.dy,
    "DE" to R.drawable.de,
    "DL" to R.drawable.dl,
    "DS" to R.drawable.u2,
    "DY" to R.drawable.dy,
    "EC" to R.drawable.u2,
    "EI" to R.drawable.ei,
    "EK" to R.drawable.ek,
    "ET" to R.drawable.et,
    "EW" to R.drawable.ew,
    "EY" to R.drawable.ey,
    "F8" to R.drawable.f8,
    "F9" to R.drawable.f9,
    "FD" to R.drawable.ak,
    "FI" to R.drawable.fi,
    "FJ" to R.drawable.fj,
    "FR" to R.drawable.fr,
    "FZ" to R.drawable.fz,
    "G3" to R.drawable.g3,
    "G4" to R.drawable.g4,
    "G9" to R.drawable.g9,
    "GA" to R.drawable.ga,
    "GK" to R.drawable.jq,
    "HU" to R.drawable.hu,
    "HV" to R.drawable.hv,
    "IB" to R.drawable.ib,
    "IX" to R.drawable.ix,
    "JJ" to R.drawable.la,
    "JL" to R.drawable.jl,
    "JQ" to R.drawable.jq,
    "KE" to R.drawable.ke,
    "KL" to R.drawable.kl,
    "KQ" to R.drawable.kq,
    "LA" to R.drawable.la,
    "LH" to R.drawable.lh,
    "LL" to R.drawable.ll,
    "LO" to R.drawable.lo,
    "LP" to R.drawable.la,
    "LS" to R.drawable.ls,
    "LX" to R.drawable.lx,
    "LY" to R.drawable.ly,
    "MF" to R.drawable.mf,
    "MH" to R.drawable.mh,
    "MS" to R.drawable.ms,
    "MU" to R.drawable.mu,
    "MX" to R.drawable.mx,
    "N0" to R.drawable.n0,
    "NH" to R.drawable.nh,
    "NZ" to R.drawable.nz,
    "OR" to R.drawable.tui,
    "OS" to R.drawable.os,
    "OZ" to R.drawable.oz,
    "PC" to R.drawable.pc,
    "PD" to R.drawable.pd,
    "PR" to R.drawable.pr,
    "PZ" to R.drawable.la,
    "QF" to R.drawable.qf,
    "QP" to R.drawable.qp,
    "QR" to R.drawable.qr,
    "QZ" to R.drawable.ak,
    "RJ" to R.drawable.rj,
    "SC" to R.drawable.sc,
    "SG" to R.drawable.sg,
    "SK" to R.drawable.sk,
    "SN" to R.drawable.sn,
    "SQ" to R.drawable.sq,
    "SU" to R.drawable.su,
    "SV" to R.drawable.sv,
    "SY" to R.drawable.sy,
    "TB" to R.drawable.tui,
    "TG" to R.drawable.tg,
    "TK" to R.drawable.tk,
    "TO" to R.drawable.hv,
    "TP" to R.drawable.tp,
    "TR" to R.drawable.tr,
    "TS" to R.drawable.ts,
    "U2" to R.drawable.u2,
    "UA" to R.drawable.ua,
    "UL" to R.drawable.ul,
    "UX" to R.drawable.ux,
    "V7" to R.drawable.v7,
    "VA" to R.drawable.va,
    "VB" to R.drawable.vb,
    "VJ" to R.drawable.vj,
    "VN" to R.drawable.vn,
    "VS" to R.drawable.vs,
    "VY" to R.drawable.vy,
    "W4" to R.drawable.w6,
    "W6" to R.drawable.w6,
    "W9" to R.drawable.w6,
    "WN" to R.drawable.wn,
    "WS" to R.drawable.ws,
    "WY" to R.drawable.wy,
    "X3" to R.drawable.tui,
    "XL" to R.drawable.la,
    "XN" to R.drawable.xn,
    "XP" to R.drawable.xp,
    "Y4" to R.drawable.y4,
    "Z2" to R.drawable.ak,
    "ZH" to R.drawable.zh,
    // Historical codes for saved passes. Current Hawaiian flights use AS.
    "4M" to R.drawable.la,
    "9W" to R.drawable.x9w,
    "AU" to R.drawable.au,
    "HA" to R.drawable.ha,
    "NK" to R.drawable.nk,
    "WG" to R.drawable.wg,
    "WO" to R.drawable.wo,
)

private val FALLBACK_IMAGE_SIZES = listOf(
    400,
    600,
    800,
    1000,
    1500,
).map { it to it / 4 }

@Composable
fun Airline(
    airline: String?,
    modifier: Modifier = Modifier,
) {
    val logo = iconMap[airline]
    Row(
        modifier.heightIn(max = 70.dp),
        horizontalArrangement = Arrangement.spacedBy(if (logo != null) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            AirlineLogo(airline, logo)
        }
        allianceForAirline(airline)?.let {
            Icon(
                modifier = Modifier.size(32.dp),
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
        if (painters.all { it.state !is AsyncImagePainter.State.Success }) {
            CircularProgressIndicator(
                color = Color(0, 0, 0, 150),
            )
        } else {
            Image(
                painter = painters.last { it.state is AsyncImagePainter.State.Success },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
            )
        }
    }
}

private object TrimTransform : Transformation {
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
