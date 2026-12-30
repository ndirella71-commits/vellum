package com.vellum.reader.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.vellum.reader.R

/**
 * Ten free, open-license fonts bundled with Vellum. All are clean sans/UI faces (OFL or
 * Apache 2.0) so the app reads calm and modern instead of decorative. Variable fonts are
 * registered with weight variation settings so Light/Regular/Medium/SemiBold/Bold all render.
 */
enum class VellumFont(
    val key: String,
    val label: String,
    val license: String,
    @FontRes val variableRes: Int? = null,
    @FontRes val regularRes: Int = 0,
    @FontRes val boldRes: Int = 0,
    @FontRes val lightRes: Int = 0,
) {
    Inter("inter", "Inter", "SIL OFL", variableRes = R.font.inter),
    Roboto("roboto", "Roboto", "Apache 2.0", variableRes = R.font.roboto),
    Arimo("arimo", "Arimo · Arial-like", "Apache 2.0", variableRes = R.font.arimo),
    OpenSans("open_sans", "Open Sans", "SIL OFL", variableRes = R.font.opensans),
    Lato(
        "lato",
        "Lato",
        "SIL OFL",
        regularRes = R.font.lato_regular,
        boldRes = R.font.lato_bold,
        lightRes = R.font.lato_light,
    ),
    NunitoSans("nunito_sans", "Nunito Sans", "SIL OFL", variableRes = R.font.nunitosans),
    WorkSans("work_sans", "Work Sans", "SIL OFL", variableRes = R.font.worksans),
    SourceSans3("source_sans_3", "Source Sans 3", "SIL OFL", variableRes = R.font.sourcesans3),
    NotoSans("noto_sans", "Noto Sans", "SIL OFL", variableRes = R.font.notosans),
    IbmPlexSans("ibm_plex_sans", "IBM Plex Sans", "SIL OFL", variableRes = R.font.ibmplexsans);

    companion object {
        val Default: VellumFont = Inter

        fun fromKey(key: String?): VellumFont = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** Holds the active app font families; applied by [VellumTheme]. */
object VellumFonts {
    var heading: FontFamily = VellumFont.Default.family()
        private set
    var body: FontFamily = VellumFont.Default.family()
        private set

    internal fun apply(font: VellumFont) {
        val family = font.family()
        heading = family
        body = family
    }
}

@OptIn(ExperimentalTextApi::class)
private fun VellumFont.family(): FontFamily {
    val variable = variableRes
    if (variable != null) {
        return FontFamily(
            Font(
                variable,
                weight = FontWeight.Light,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(300)),
            ),
            Font(
                variable,
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400)),
            ),
            Font(
                variable,
                weight = FontWeight.Medium,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(500)),
            ),
            Font(
                variable,
                weight = FontWeight.SemiBold,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(600)),
            ),
            Font(
                variable,
                weight = FontWeight.Bold,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(700)),
            ),
        )
    }
    return FontFamily(
        Font(lightRes, weight = FontWeight.Light),
        Font(regularRes, weight = FontWeight.Normal),
        Font(regularRes, weight = FontWeight.Medium),
        Font(boldRes, weight = FontWeight.SemiBold),
        Font(boldRes, weight = FontWeight.Bold),
    )
}
