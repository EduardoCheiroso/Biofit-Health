package com.biofit.health.data

/**
 * Vetores 2D leves (silhuetas Frente e Costas) extraídos de `react-body-highlighter`
 * (https://github.com/giavinh79/react-body-highlighter).
 *
 * Licença dos vetores originais:
 * MIT License — Copyright (c) 2020 GV79.
 *
 * Representados como FloatArray de pares (x, y) no sistema de coordenadas 0..1000 x 0..2200
 * para consumo direto em Canvas nativo do Jetpack Compose com alocação mínima de RAM.
 */
enum class BodyRegion(val isInteractive: Boolean = true) {
    CHEST,
    OBLIQUES,
    ABS,
    BICEPS,
    TRICEPS,
    NECK,
    FRONT_DELTOIDS,
    BACK_DELTOIDS,
    HEAD(isInteractive = false),
    ABDUCTORS,
    ADDUCTOR,
    QUADRICEPS,
    HAMSTRING,
    GLUTEAL,
    KNEES(isInteractive = false),
    CALVES,
    LEFT_SOLEUS,
    RIGHT_SOLEUS,
    FOREARM,
    TRAPEZIUS,
    UPPER_BACK,
    LOWER_BACK,
}

class BodyRegionGeometry(
    val region: BodyRegion,
    val polygons: List<FloatArray>,
) {
    val isInteractive: Boolean
        get() = region.isInteractive
}

object BodyHighlighterPaths {
    const val VIEWPORT_WIDTH: Float = 1000f
    const val VIEWPORT_HEIGHT: Float = 2200f

    val anteriorRegions: List<BodyRegionGeometry> = listOf(
        BodyRegionGeometry(
            region = BodyRegion.CHEST,
            polygons = listOf(
                floatArrayOf(518f, 416f, 510f, 551f, 580f, 580f, 678f, 555f, 706f, 473f, 620f, 416f),
                floatArrayOf(298f, 465f, 314f, 555f, 408f, 580f, 482f, 551f, 478f, 420f, 376f, 420f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.OBLIQUES,
            polygons = listOf(
                floatArrayOf(686f, 633f, 673f, 571f, 588f, 596f, 600f, 641f, 604f, 833f, 657f, 788f, 665f, 698f),
                floatArrayOf(339f, 784f, 331f, 718f, 310f, 633f, 322f, 571f, 408f, 592f, 392f, 633f, 392f, 837f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.ABS,
            polygons = listOf(
                floatArrayOf(563f, 592f, 580f, 641f, 584f, 780f, 584f, 927f, 563f, 984f, 551f, 1041f, 514f, 1078f, 510f, 845f, 506f, 673f, 510f, 571f),
                floatArrayOf(437f, 588f, 486f, 571f, 490f, 673f, 486f, 845f, 482f, 1073f, 445f, 1037f, 408f, 914f, 408f, 784f, 412f, 645f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.BICEPS,
            polygons = listOf(
                floatArrayOf(167f, 682f, 180f, 714f, 229f, 661f, 290f, 539f, 278f, 494f, 204f, 559f),
                floatArrayOf(714f, 494f, 702f, 547f, 763f, 661f, 816f, 718f, 829f, 690f, 788f, 555f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.TRICEPS,
            polygons = listOf(
                floatArrayOf(694f, 555f, 694f, 616f, 759f, 727f, 776f, 702f, 755f, 673f),
                floatArrayOf(224f, 694f, 298f, 555f, 298f, 608f, 229f, 731f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.NECK,
            polygons = listOf(
                floatArrayOf(555f, 237f, 506f, 335f, 506f, 392f, 616f, 400f, 706f, 449f, 694f, 367f, 633f, 351f, 584f, 306f),
                floatArrayOf(290f, 449f, 302f, 371f, 363f, 351f, 412f, 302f, 445f, 245f, 490f, 339f, 486f, 392f, 380f, 396f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.FRONT_DELTOIDS,
            polygons = listOf(
                floatArrayOf(784f, 531f, 796f, 478f, 792f, 412f, 759f, 380f, 710f, 363f, 722f, 429f, 714f, 473f),
                floatArrayOf(282f, 473f, 212f, 531f, 200f, 478f, 204f, 408f, 245f, 371f, 286f, 371f, 269f, 433f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.HEAD,
            polygons = listOf(
                floatArrayOf(424f, 29f, 400f, 118f, 420f, 196f, 461f, 233f, 498f, 253f, 547f, 224f, 576f, 192f, 592f, 102f, 571f, 24f, 498f, 0f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.ABDUCTORS,
            polygons = listOf(
                floatArrayOf(527f, 1102f, 543f, 1249f, 600f, 1102f, 620f, 1000f, 649f, 943f, 600f, 927f, 567f, 1045f),
                floatArrayOf(478f, 1106f, 449f, 1253f, 420f, 1159f, 404f, 1131f, 396f, 1073f, 380f, 1024f, 347f, 939f, 396f, 922f, 416f, 992f, 437f, 1053f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.QUADRICEPS,
            polygons = listOf(
                floatArrayOf(347f, 988f, 371f, 1082f, 371f, 1278f, 343f, 1371f, 310f, 1327f, 294f, 1200f, 282f, 1114f, 294f, 1008f, 322f, 947f),
                floatArrayOf(633f, 1057f, 645f, 1000f, 669f, 947f, 702f, 1012f, 710f, 1118f, 682f, 1331f, 653f, 1376f, 624f, 1286f, 620f, 1114f),
                floatArrayOf(388f, 1294f, 384f, 1122f, 412f, 1184f, 445f, 1294f, 429f, 1351f, 400f, 1461f, 363f, 1465f, 355f, 1400f),
                floatArrayOf(596f, 1457f, 555f, 1290f, 608f, 1139f, 612f, 1302f, 641f, 1396f, 629f, 1465f),
                floatArrayOf(327f, 1384f, 265f, 1457f, 257f, 1367f, 257f, 1273f, 269f, 1143f, 294f, 1335f),
                floatArrayOf(718f, 1131f, 739f, 1241f, 739f, 1404f, 727f, 1457f, 665f, 1384f, 702f, 1335f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.KNEES,
            polygons = listOf(
                floatArrayOf(339f, 1400f, 347f, 1433f, 355f, 1473f, 363f, 1510f, 351f, 1567f, 298f, 1567f, 273f, 1527f, 273f, 1473f, 302f, 1441f),
                floatArrayOf(657f, 1400f, 722f, 1478f, 722f, 1522f, 698f, 1571f, 649f, 1567f, 629f, 1510f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.CALVES,
            polygons = listOf(
                floatArrayOf(714f, 1604f, 735f, 1535f, 767f, 1612f, 796f, 1678f, 784f, 1878f, 796f, 1955f, 747f, 1955f),
                floatArrayOf(249f, 1947f, 278f, 1649f, 282f, 1604f, 261f, 1543f, 249f, 1576f, 224f, 1616f, 208f, 1678f, 220f, 1882f, 208f, 1955f),
                floatArrayOf(727f, 1951f, 698f, 1592f, 653f, 1584f, 641f, 1624f, 641f, 1653f, 657f, 1771f),
                floatArrayOf(355f, 1584f, 359f, 1624f, 359f, 1669f, 351f, 1722f, 351f, 1767f, 322f, 1820f, 306f, 1873f, 269f, 1947f, 273f, 1878f, 282f, 1804f, 286f, 1755f, 290f, 1698f, 298f, 1641f, 302f, 1588f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.FOREARM,
            polygons = listOf(
                floatArrayOf(61f, 886f, 102f, 751f, 147f, 702f, 163f, 743f, 192f, 735f, 45f, 976f, 0f, 1000f),
                floatArrayOf(845f, 698f, 833f, 735f, 800f, 731f, 951f, 984f, 1000f, 1004f, 935f, 894f, 898f, 763f),
                floatArrayOf(776f, 722f, 776f, 776f, 804f, 841f, 853f, 898f, 922f, 1012f, 947f, 996f),
                floatArrayOf(69f, 1012f, 135f, 906f, 188f, 841f, 216f, 771f, 212f, 718f, 49f, 988f),
            ),
        ),
    )

    val posteriorRegions: List<BodyRegionGeometry> = listOf(
        BodyRegionGeometry(
            region = BodyRegion.HEAD,
            polygons = listOf(
                floatArrayOf(506f, 0f, 460f, 9f, 409f, 55f, 404f, 128f, 451f, 200f, 557f, 200f, 591f, 136f, 596f, 47f, 557f, 13f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.TRAPEZIUS,
            polygons = listOf(
                floatArrayOf(447f, 217f, 477f, 217f, 472f, 383f, 477f, 647f, 383f, 532f, 353f, 409f, 311f, 366f, 391f, 332f, 438f, 272f),
                floatArrayOf(523f, 217f, 557f, 217f, 566f, 272f, 609f, 328f, 689f, 366f, 647f, 404f, 617f, 532f, 523f, 647f, 532f, 383f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.BACK_DELTOIDS,
            polygons = listOf(
                floatArrayOf(294f, 370f, 230f, 391f, 174f, 443f, 183f, 536f, 243f, 494f, 272f, 464f),
                floatArrayOf(711f, 370f, 783f, 396f, 826f, 447f, 817f, 536f, 749f, 489f, 723f, 451f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.UPPER_BACK,
            polygons = listOf(
                floatArrayOf(311f, 387f, 281f, 489f, 285f, 553f, 340f, 753f, 472f, 711f, 472f, 664f, 366f, 540f, 336f, 413f),
                floatArrayOf(689f, 387f, 719f, 494f, 715f, 562f, 660f, 753f, 528f, 711f, 528f, 664f, 634f, 545f, 664f, 417f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.TRICEPS,
            polygons = listOf(
                floatArrayOf(268f, 498f, 179f, 557f, 145f, 723f, 166f, 817f, 217f, 638f, 268f, 557f),
                floatArrayOf(736f, 502f, 821f, 557f, 860f, 732f, 834f, 821f, 779f, 630f, 732f, 557f),
                floatArrayOf(268f, 583f, 268f, 685f, 230f, 753f, 191f, 774f, 226f, 655f),
                floatArrayOf(728f, 583f, 770f, 647f, 804f, 774f, 766f, 753f, 728f, 689f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.LOWER_BACK,
            polygons = listOf(
                floatArrayOf(477f, 728f, 345f, 770f, 353f, 834f, 494f, 1021f, 468f, 830f),
                floatArrayOf(523f, 728f, 655f, 770f, 647f, 834f, 506f, 1021f, 532f, 838f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.FOREARM,
            polygons = listOf(
                floatArrayOf(864f, 757f, 911f, 834f, 932f, 940f, 1000f, 1064f, 962f, 1043f, 881f, 894f, 843f, 838f),
                floatArrayOf(136f, 757f, 89f, 838f, 68f, 936f, 0f, 1064f, 38f, 1043f, 123f, 885f, 157f, 830f),
                floatArrayOf(813f, 796f, 774f, 779f, 791f, 847f, 911f, 1038f, 932f, 1089f, 945f, 1047f),
                floatArrayOf(187f, 796f, 221f, 779f, 209f, 843f, 94f, 1030f, 68f, 1085f, 51f, 1047f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.GLUTEAL,
            polygons = listOf(
                floatArrayOf(447f, 996f, 302f, 1085f, 298f, 1187f, 315f, 1260f, 472f, 1213f, 494f, 1149f),
                floatArrayOf(553f, 991f, 511f, 1145f, 523f, 1209f, 681f, 1260f, 698f, 1191f, 694f, 1085f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.ADDUCTOR,
            polygons = listOf(
                floatArrayOf(481f, 1230f, 447f, 1230f, 413f, 1255f, 451f, 1443f, 485f, 1357f, 489f, 1294f),
                floatArrayOf(519f, 1226f, 557f, 1234f, 591f, 1260f, 549f, 1443f, 519f, 1362f, 511f, 1294f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.HAMSTRING,
            polygons = listOf(
                floatArrayOf(289f, 1221f, 311f, 1294f, 366f, 1260f, 353f, 1353f, 345f, 1502f, 294f, 1583f, 289f, 1468f, 277f, 1413f, 272f, 1315f),
                floatArrayOf(715f, 1217f, 694f, 1289f, 638f, 1260f, 655f, 1366f, 664f, 1502f, 711f, 1583f, 715f, 1477f, 728f, 1421f, 736f, 1319f),
                floatArrayOf(387f, 1255f, 443f, 1460f, 404f, 1668f, 362f, 1528f, 370f, 1353f),
                floatArrayOf(617f, 1255f, 634f, 1362f, 643f, 1532f, 600f, 1668f, 562f, 1464f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.KNEES,
            polygons = listOf(
                floatArrayOf(345f, 1532f, 311f, 1591f, 336f, 1664f, 374f, 1626f),
                floatArrayOf(664f, 1536f, 630f, 1630f, 668f, 1664f, 694f, 1591f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.CALVES,
            polygons = listOf(
                floatArrayOf(294f, 1604f, 285f, 1672f, 247f, 1796f, 238f, 1928f, 255f, 1970f, 285f, 1932f, 298f, 1800f, 319f, 1711f, 319f, 1668f),
                floatArrayOf(374f, 1651f, 353f, 1677f, 332f, 1719f, 311f, 1804f, 302f, 1919f, 340f, 2000f, 387f, 1906f, 391f, 1689f),
                floatArrayOf(630f, 1651f, 613f, 1685f, 617f, 1906f, 664f, 1996f, 706f, 1919f, 689f, 1796f, 668f, 1702f),
                floatArrayOf(706f, 1604f, 723f, 1685f, 757f, 1791f, 766f, 1928f, 745f, 1966f, 723f, 1936f, 706f, 1796f, 681f, 1681f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.LEFT_SOLEUS,
            polygons = listOf(
                floatArrayOf(285f, 1957f, 302f, 1957f, 336f, 2017f, 306f, 2200f, 285f, 2136f, 268f, 1983f),
            ),
        ),
        BodyRegionGeometry(
            region = BodyRegion.RIGHT_SOLEUS,
            polygons = listOf(
                floatArrayOf(698f, 1957f, 719f, 1957f, 736f, 1983f, 719f, 2132f, 702f, 2196f, 672f, 2021f),
            ),
        ),
    )

    /**
     * Determina qual região interativa contém o ponto (x, y) no espaço 0..1000 x 0..2200.
     * Usa algoritmo ray-casting sem alocações temporárias.
     */
    fun hitTest(regions: List<BodyRegionGeometry>, x: Float, y: Float): BodyRegion? {
        for (i in regions.indices) {
            val geometry = regions[i]
            if (!geometry.isInteractive) continue
            val polys = geometry.polygons
            for (p in polys.indices) {
                if (isPointInPolygon(x, y, polys[p])) {
                    return geometry.region
                }
            }
        }
        return null
    }

    internal fun isPointInPolygon(x: Float, y: Float, coords: FloatArray): Boolean {
        val pointCount = coords.size / 2
        if (pointCount < 3) return false
        var inside = false
        var j = pointCount - 1
        for (i in 0 until pointCount) {
            val xi = coords[i * 2]
            val yi = coords[i * 2 + 1]
            val xj = coords[j * 2]
            val yj = coords[j * 2 + 1]
            val intersects = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0f } ?: 1e-6f) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}
