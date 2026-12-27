package com.gogogo.appgo.domain.weather

enum class HikeIntensity(val metabolicOffsetC: Float) {
    EASY(0f),
    MODERATE(4f),
    STRENUOUS(7f),
}

enum class LayerComfortBand {
    EXTREME_COLD,
    COLD,
    COOL,
    MILD,
    WARM,
}

enum class BaseLayerKind {
    HEAVY_MERINO,
    MIDWEIGHT_SYNTHETIC,
    LIGHT_WICKING_TEE,
}

enum class MidLayerKind {
    DOWN_OR_THICK_INSULATION,
    GRID_FLEECE,
    LIGHT_PULLOVER_PACKED,
    NONE_NEEDED,
}

enum class ShellLayerKind {
    WATERPROOF_HARDSHELL,
    WIND_SHELL,
    PACK_LIGHT_SHELL,
    NONE_NEEDED,
}

enum class LayerAccessoryKind {
    BEANIE_GLOVES_BUFF,
    LIGHT_GLOVES_BEANIE,
    SUN_HAT_SPF_SHADES,
    THERMOS_HOT_WATER,
    EXTRA_ELECTROLYTES,
}

data class LayeringPlan(
    val effectiveTempC: Float,
    val band: LayerComfortBand,
    val base: BaseLayerKind,
    val mid: MidLayerKind,
    val shell: ShellLayerKind,
    val accessories: List<LayerAccessoryKind>,
)

/**
 * Pure offline hiking clothing & 3-layer system advisor based on ambient/feels-like
 * temperature, wind speed, precipitation, UV index, and expected exertion intensity.
 */
object HikingLayerAdvisor {

    fun recommend(
        tempC: Float,
        feelsLikeC: Float? = null,
        windMs: Float = 0f,
        precipMm: Float = 0f,
        uvIndex: Float? = null,
        intensity: HikeIntensity = HikeIntensity.MODERATE,
    ): LayeringPlan {
        val baseThermal = feelsLikeC ?: tempC
        val eff = baseThermal + intensity.metabolicOffsetC
        val windy = windMs >= 5.5f
        val raining = precipMm >= 0.3f

        val band = when {
            eff < -6f -> LayerComfortBand.EXTREME_COLD
            eff < 3f -> LayerComfortBand.COLD
            eff < 12f -> LayerComfortBand.COOL
            eff < 21f -> LayerComfortBand.MILD
            else -> LayerComfortBand.WARM
        }

        val base = when (band) {
            LayerComfortBand.EXTREME_COLD, LayerComfortBand.COLD -> BaseLayerKind.HEAVY_MERINO
            LayerComfortBand.COOL -> BaseLayerKind.MIDWEIGHT_SYNTHETIC
            LayerComfortBand.MILD, LayerComfortBand.WARM -> BaseLayerKind.LIGHT_WICKING_TEE
        }

        val mid = when (band) {
            LayerComfortBand.EXTREME_COLD -> MidLayerKind.DOWN_OR_THICK_INSULATION
            LayerComfortBand.COLD -> MidLayerKind.GRID_FLEECE
            LayerComfortBand.COOL -> MidLayerKind.LIGHT_PULLOVER_PACKED
            LayerComfortBand.MILD, LayerComfortBand.WARM -> MidLayerKind.NONE_NEEDED
        }

        val shell = when {
            raining -> ShellLayerKind.WATERPROOF_HARDSHELL
            band == LayerComfortBand.EXTREME_COLD -> ShellLayerKind.WATERPROOF_HARDSHELL
            windy || band == LayerComfortBand.COLD || band == LayerComfortBand.COOL -> ShellLayerKind.WIND_SHELL
            band == LayerComfortBand.MILD -> ShellLayerKind.PACK_LIGHT_SHELL
            else -> ShellLayerKind.NONE_NEEDED
        }

        val accessories = buildList {
            when (band) {
                LayerComfortBand.EXTREME_COLD -> {
                    add(LayerAccessoryKind.BEANIE_GLOVES_BUFF)
                    add(LayerAccessoryKind.THERMOS_HOT_WATER)
                }
                LayerComfortBand.COLD -> {
                    add(LayerAccessoryKind.LIGHT_GLOVES_BEANIE)
                    add(LayerAccessoryKind.THERMOS_HOT_WATER)
                }
                LayerComfortBand.WARM -> add(LayerAccessoryKind.EXTRA_ELECTROLYTES)
                else -> Unit
            }
            if ((uvIndex ?: 0f) >= 4f || band == LayerComfortBand.WARM || band == LayerComfortBand.MILD) {
                add(LayerAccessoryKind.SUN_HAT_SPF_SHADES)
            }
        }

        return LayeringPlan(
            effectiveTempC = eff,
            band = band,
            base = base,
            mid = mid,
            shell = shell,
            accessories = accessories,
        )
    }
}
