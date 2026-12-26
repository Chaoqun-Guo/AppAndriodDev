package com.gogogo.appgo.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.weather.MoonPhaseCalculator
import com.gogogo.appgo.domain.weather.OpenMeteoWeatherClient
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import com.gogogo.appgo.domain.weather.OutdoorWeatherAdvisory
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.model.WeatherSnapshot
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

private enum class WxSeverity(val label: String) {
    SAFE("适宜"),
    COOL("偏凉"),
    WARN("注意"),
    DANGER("警戒"),
    UNKNOWN("--"),
}

@Composable
private fun WxSeverity.fg(): Color {
    val sem = appSemanticColors()
    return when (this) {
        WxSeverity.SAFE -> sem.safe
        WxSeverity.COOL -> sem.cool
        WxSeverity.WARN -> sem.warn
        WxSeverity.DANGER -> sem.danger
        WxSeverity.UNKNOWN -> sem.neutral
    }
}

@Composable
private fun WxSeverity.bg(): Color {
    val sem = appSemanticColors()
    return when (this) {
        WxSeverity.SAFE -> sem.safeBg
        WxSeverity.COOL -> sem.coolBg
        WxSeverity.WARN -> sem.warnBg
        WxSeverity.DANGER -> sem.dangerBg
        WxSeverity.UNKNOWN -> sem.neutralBg
    }
}

private fun wxTempSeverity(tempC: Float?): WxSeverity = when {
    tempC == null -> WxSeverity.UNKNOWN
    tempC <= 0f || tempC >= 35f -> WxSeverity.DANGER
    tempC >= 30f -> WxSeverity.WARN
    tempC < 10f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

private fun wxRainSeverity(mm: Float?): WxSeverity = when {
    mm == null -> WxSeverity.UNKNOWN
    mm >= 10f -> WxSeverity.DANGER
    mm >= 2f -> WxSeverity.WARN
    mm > 0.1f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

private fun wxWindSeverity(mps: Float?): WxSeverity = when {
    mps == null -> WxSeverity.UNKNOWN
    mps >= 10.8f -> WxSeverity.DANGER
    mps >= 5.5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

private fun wxUvSeverity(uv: Float?): WxSeverity = when {
    uv == null -> WxSeverity.UNKNOWN
    uv >= 8f -> WxSeverity.DANGER
    uv >= 5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

private fun isZhLocale(context: android.content.Context): Boolean =
    context.resources.configuration.locales[0].language.startsWith("zh", ignoreCase = true)

private fun localizeWxLabel(raw: String, isZh: Boolean): String {
    if (isZh) return raw
    return raw
        .replace("大部晴朗", "Mostly Clear")
        .replace("雷暴伴冰雹", "Thunderstorm & Hail")
        .replace("冻毛毛雨", "Freezing Drizzle")
        .replace("雷阵雨", "Thunderstorm")
        .replace("毛毛雨", "Drizzle")
        .replace("多云", "Cloudy")
        .replace("晴", "Clear")
        .replace("阴", "Overcast")
        .replace("雾", "Fog")
        .replace("冻雨", "Freezing Rain")
        .replace("小雨", "Light Rain")
        .replace("中雨", "Moderate Rain")
        .replace("大雨", "Heavy Rain")
        .replace("阵雨", "Showers")
        .replace("小雪", "Light Snow")
        .replace("中雪", "Moderate Snow")
        .replace("大雪", "Heavy Snow")
        .replace("阵雪", "Snow Showers")
        .replace("未知", "Unknown")
        .replace("实时天气", "Live")
        .replace("等待联网更新", "Offline · Waiting")
}

private fun localizeDaylightCountdown(label: String, isZh: Boolean): String {
    if (isZh) return label
    return label
        .replace("距日落", "Sunset in")
        .replace("距日出", "Sunrise in")
        .replace("已日落", "Past sunset")
        .replace("日出前", "Before sunrise")
}

private fun localizeAdvisory(advice: OutdoorWeatherAdvisory, isZh: Boolean): OutdoorWeatherAdvisory {
    if (isZh) return advice
    val title = when (advice.title) {
        "雷暴风险" -> "Thunderstorm Risk"
        "强风警示" -> "High Wind Alert"
        "阵风注意" -> "Gusty Winds"
        "降水概率高" -> "High Rain Chance"
        "低温防失温" -> "Cold / Hypothermia"
        "高温补水" -> "Heat & Hydration"
        "强紫外线" -> "High UV"
        "能见度偏低" -> "Low Visibility"
        "低温结冰" -> "Freezing / Ice Risk"
        "注意降雨" -> "Rain Expected"
        "强降水风险" -> "Heavy Rain Risk"
        "适宜户外" -> "Good Conditions"
        else -> advice.title
    }
    val detail = when (advice.title) {
        "雷暴风险" -> "Thunderstorms possible in next 12h. Avoid ridges, lone trees & exposed peaks."
        "强风警示" -> "Strong winds detected. Secure tent lines and watch for wind chill on passes."
        "阵风注意" -> "Noticeable wind chill. Bring a windproof outer layer."
        "降水概率高" -> "High chance of rain in next 6h. Pack rain gear and avoid low creek beds."
        "低温防失温" -> "Cold temperatures ahead. Stay insulated and keep base layers dry."
        "高温补水" -> "High temperatures. Increase water and electrolyte intake."
        "强紫外线" -> "High UV index. Use sunscreen, hat, and sunglasses."
        "能见度偏低" -> "Low visibility. Enable offline GPS track navigation."
        "低温结冰" -> "Sub-zero low expected; watch for icy trails early/late."
        "注意降雨" -> "Rain likely; bring waterproof layers."
        "强降水风险" -> "Heavy precipitation expected; avoid creek crossings."
        "适宜户外" -> "Weather looks steady overall. Stay alert for local mountain shifts."
        else -> advice.detail
    }
    return advice.copy(title = title, detail = detail)
}

private fun wxEmoji(label: String): String = when {
    label.contains("雷") -> "⛈"
    label.contains("雪") -> "❄"
    label.contains("雨") -> "🌧"
    label.contains("雾") -> "🌫"
    label.contains("阴") -> "☁"
    label.contains("多云") -> "⛅"
    label.contains("晴") -> "☀"
    else -> "🌤"
}

private fun computeDaylightDuration(sunrise: String, sunset: String): String {
    val sr = sunrise.split(":")
    val ss = sunset.split(":")
    if (sr.size != 2 || ss.size != 2) return "--"
    val srMin = (sr[0].toIntOrNull() ?: return "--") * 60 + (sr[1].toIntOrNull() ?: return "--")
    val ssMin = (ss[0].toIntOrNull() ?: return "--") * 60 + (ss[1].toIntOrNull() ?: return "--")
    val diff = ssMin - srMin
    if (diff <= 0) return "--"
    return "${diff / 60}h ${diff % 60}m"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    modifier: Modifier = Modifier,
    uiState: AppUiState,
    onSelectRegion: (Long?) -> Unit,
    onSelectFavorite: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onOpenSearchResult: (WeatherLocationResult) -> Unit,
    onSavePreviewAsFavorite: () -> Unit,
    onRefreshPreview: () -> Unit,
    onRemoveFavorite: (Long) -> Unit,
    onRefreshCurrent: () -> Unit,
    onRefreshRegion: (Long) -> Unit,
    onRefreshFavorite: (Long) -> Unit,
    onRefreshAllRegions: () -> Unit,
) {
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    // Future 7-day forecast defaults to collapsed
    var forecast7dExpanded by rememberSaveable { mutableStateOf(false) }
    var searchDrawerVisible by rememberSaveable { mutableStateOf(false) }
    var locationSheetVisible by remember { mutableStateOf(false) }
    var selectedForecastDay by remember { mutableStateOf<WeatherDailyForecast?>(null) }
    val focusManager = LocalFocusManager.current

    val previewLoc: FavoriteWeatherLocation? =
        if (uiState.isPreviewWeatherActive) uiState.previewWeatherLocation else null
    val selectedRegion: RegionWeatherEntry? = if (previewLoc == null) {
        uiState.selectedWeatherRegionId?.let { id ->
            uiState.regionWeathers.firstOrNull { it.regionId == id }
        }
    } else null
    val selectedFavorite: FavoriteWeatherLocation? = if (previewLoc == null && selectedRegion == null) {
        uiState.selectedFavoriteLocationId?.let { id ->
            uiState.favoriteWeatherLocations.firstOrNull { it.id == id }
        }
    } else null

    val activeIconPrefix: String
    val activeName: String
    val activeSubtitle: String
    val activeBadge: String
    val activeSnapshot: WeatherSnapshot
    val activeHourly: List<WeatherHourlyPoint>
    val activeForecast: List<WeatherDailyForecast>
    val activeLoading: Boolean
    val activeError: String

    when {
        previewLoc != null -> {
            activeIconPrefix = "🔎"
            activeName = previewLoc.name
            activeSubtitle = listOfNotNull(
                previewLoc.subtitle.takeIf { it.isNotBlank() },
                previewLoc.elevationMeters?.let { "海拔 ${it.roundToInt()}m" },
                "${"%.3f".format(previewLoc.latitude)}, ${"%.3f".format(previewLoc.longitude)}",
            ).joinToString(" · ")
            activeBadge = "查询结果"
            activeSnapshot = previewLoc.snapshot
            activeHourly = previewLoc.hourly24h
            activeForecast = previewLoc.forecast7d
            activeLoading = previewLoc.isLoading
            activeError = previewLoc.errorMessage
        }
        selectedFavorite != null -> {
            activeIconPrefix = "★"
            activeName = selectedFavorite.name
            activeSubtitle = listOfNotNull(
                selectedFavorite.subtitle.takeIf { it.isNotBlank() },
                selectedFavorite.elevationMeters?.let { "海拔 ${it.roundToInt()}m" },
                "${"%.3f".format(selectedFavorite.latitude)}, ${"%.3f".format(selectedFavorite.longitude)}",
            ).joinToString(" · ")
            activeBadge = "收藏"
            activeSnapshot = selectedFavorite.snapshot
            activeHourly = selectedFavorite.hourly24h
            activeForecast = selectedFavorite.forecast7d
            activeLoading = selectedFavorite.isLoading
            activeError = selectedFavorite.errorMessage
        }
        selectedRegion != null -> {
            activeIconPrefix = "🗺"
            activeName = selectedRegion.regionName
            activeSubtitle = "离线地图区域 · ${"%.4f".format(selectedRegion.latitude)}, ${"%.4f".format(selectedRegion.longitude)}"
            activeBadge = "离线区域"
            activeSnapshot = selectedRegion.snapshot
            activeHourly = selectedRegion.hourly24h
            activeForecast = selectedRegion.forecast7d
            activeLoading = selectedRegion.isLoading
            activeError = selectedRegion.errorMessage
        }
        else -> {
            activeIconPrefix = "📍"
            activeName = stringResource(R.string.wx_current_location)
            activeSubtitle = uiState.currentAddressText.ifBlank {
                if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
                    "${"%.4f".format(uiState.currentLatitude)}, ${"%.4f".format(uiState.currentLongitude)}"
                } else "等待 GPS 定位"
            }
            activeBadge = ""
            activeSnapshot = uiState.weather
            activeHourly = uiState.weatherHourly24h
            activeForecast = uiState.weatherForecast7d.ifEmpty { uiState.weatherForecast3d }
            activeLoading = uiState.weatherLoading
            activeError = uiState.weatherError
        }
    }

    val advisories = remember(activeSnapshot, activeHourly, uiState.settings.unitSystem) {
        OpenMeteoWeatherClient.buildOutdoorAdvice(
            activeSnapshot,
            activeHourly,
            useImperial = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL,
        )
    }
    val totalSwitchableCount = 1 + uiState.favoriteWeatherLocations.size + uiState.regionWeathers.size
    val scrollState = rememberScrollState()

    // Smoothly bring expanded 7-day forecast rows into view since the card sits at the bottom
    LaunchedEffect(forecast7dExpanded) {
        if (forecast7dExpanded) {
            kotlinx.coroutines.delay(120)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Unified Top Bar: Clickable Location Selector Pill + Search + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { locationSheetVisible = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(activeIconPrefix, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        activeName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "▾",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (totalSwitchableCount > 1) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                "$totalSwitchableCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { searchDrawerVisible = !searchDrawerVisible },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(if (searchDrawerVisible) R.string.wx_collapse else R.string.weather_search_btn))
                }
                OutlinedButton(
                    onClick = {
                        when {
                            previewLoc != null -> onRefreshPreview()
                            selectedFavorite != null -> onRefreshFavorite(selectedFavorite.id)
                            selectedRegion != null -> onRefreshRegion(selectedRegion.regionId)
                            else -> onRefreshCurrent()
                        }
                    },
                    enabled = !activeLoading,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(if (activeLoading) "..." else stringResource(R.string.action_refresh))
                }
            }
        }

        if (uiState.isOffline) {
            val sem = appSemanticColors()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = sem.dangerBg,
            ) {
                Text(
                    "当前处于离线无网状态，显示上次缓存的预报数据",
                    color = sem.danger,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // CITY / MOUNTAIN SEARCH (tap any result to immediately view its weather without forcing favorite!)
        if (searchDrawerVisible) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = uiState.weatherSearchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onSearchSubmit()
                                },
                            ),
                            label = { Text("搜索城市 / 山峰 / 地点") },
                            placeholder = { Text("如：北京 / 丽江 / Zermatt") },
                        )
                        Button(
                            onClick = onSearchSubmit,
                            enabled = !uiState.weatherSearching,
                        ) {
                            Text(if (uiState.weatherSearching) "..." else stringResource(R.string.weather_search_btn))
                        }
                    }
                    if (uiState.weatherSearchError.isNotBlank()) {
                        Text(
                            uiState.weatherSearchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (uiState.weatherSearchResults.isNotEmpty()) {
                        Text(
                            "点击任意地点直接查看天气（无需先收藏）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    uiState.weatherSearchResults.forEach { res ->
                        val isFav = uiState.favoriteWeatherLocations.any { it.id == res.id }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onOpenSearchResult(res)
                                    searchDrawerVisible = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(res.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        if (isFav) {
                                            Text("★ 已收藏", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Text(
                                        buildString {
                                            if (res.displaySubtitle.isNotBlank()) append(res.displaySubtitle)
                                            res.elevationMeters?.let {
                                                if (isNotEmpty()) append(" · ")
                                                append("${it.roundToInt()}m")
                                            }
                                            if (isNotEmpty()) append(" · ")
                                            append("${"%.2f".format(res.latitude)}, ${"%.2f".format(res.longitude)}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    "查看 ›",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeError.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    activeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // HERO WEATHER CARD
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "${wxEmoji(activeSnapshot.source)} $activeName",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (activeBadge.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        activeBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            activeSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                        Text(
                            if (activeLoading && activeSnapshot.updateTimeMillis <= 0L) {
                                if (isZh) "正在获取天气..." else "Fetching weather..."
                            } else localizeWxLabel(activeSnapshot.source, isZh),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val unitSys = uiState.settings.unitSystem
                        Text(
                            text = activeSnapshot.temperatureC?.let {
                                com.gogogo.appgo.ui.common.formatTemperature(it, unitSys)
                            } ?: "--",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = wxTempSeverity(activeSnapshot.temperatureC).fg(),
                        )
                        Text(
                            text = stringResource(
                                R.string.wx_feels_like,
                                activeSnapshot.feelsLikeC?.let {
                                    com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem)
                                } ?: "--",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 4-tile intuitive severity grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_temp),
                        activeSnapshot.temperatureC?.let {
                            com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem)
                        } ?: "--",
                        wxTempSeverity(activeSnapshot.temperatureC),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_precip),
                        activeSnapshot.precipitationMm?.let { "${"%.1f".format(it)}mm" } ?: "--",
                        wxRainSeverity(activeSnapshot.precipitationMm),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_wind),
                        activeSnapshot.windSpeedMs?.let {
                            com.gogogo.appgo.ui.common.formatWindSpeed(it, uiState.settings.unitSystem)
                        } ?: "--",
                        wxWindSeverity(activeSnapshot.windSpeedMs),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_uv),
                        activeSnapshot.uvIndex?.let { "${"%.1f".format(it)}" } ?: "--",
                        wxUvSeverity(activeSnapshot.uvIndex),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(
                            R.string.wx_updated_at,
                            if (activeSnapshot.updateTimeMillis > 0L) formatDateTime(activeSnapshot.updateTimeMillis)
                            else stringResource(R.string.wx_not_fetched),
                        ) +
                            if (uiState.isOffline && activeSnapshot.updateTimeMillis > 0L) "（离线缓存）" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when {
                        previewLoc != null -> {
                            OutlinedButton(
                                onClick = onSavePreviewAsFavorite,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            ) {
                                Text("☆ 收藏此地点", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        selectedFavorite != null -> {
                            Text(
                                "移除收藏",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onRemoveFavorite(selectedFavorite.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }

        // OUTDOOR ADVISORY BANNER
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            advisories.forEach { adv -> WxAdvisoryBanner(adv) }
        }

        // 24-HOUR TEMPERATURE CURVE + SCROLLABLE CARDS
        if (activeHourly.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.weather_hourly_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        if (activeSnapshot.sunriseTimeText != "--" && activeSnapshot.sunsetTimeText != "--") {
                            val nowMin = remember(activeSnapshot.updateTimeMillis) {
                                val t = LocalTime.now()
                                t.hour * 60 + t.minute
                            }
                            val countdown = OpenMeteoWeatherClient.computeRemainingDaylight(
                                activeSnapshot.sunriseTimeText,
                                activeSnapshot.sunsetTimeText,
                                nowMin,
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "🌅 ${activeSnapshot.sunriseTimeText} · 🌇 ${activeSnapshot.sunsetTimeText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (countdown != null) {
                                    val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                                    Text(
                                        localizeDaylightCountdown(countdown.label, isZh),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (countdown.isApproachingSunset) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (countdown.isApproachingSunset) appSemanticColors().warn
                                        else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    HourlyTempCurveChart(
                        hourly = activeHourly,
                        unitSystem = uiState.settings.unitSystem,
                        chartHeight = 116.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        activeHourly.forEachIndexed { idx, h ->
                            val rainProb = h.precipProbabilityPercent ?: 0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (idx == 0) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.width(68.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        if (idx == 0) stringResource(R.string.panel_now) else h.timeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(wxEmoji(h.weatherLabel), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        h.temperatureC?.let {
                                            com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem, decimals = 0)
                                        } ?: "--",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = wxTempSeverity(h.temperatureC).fg(),
                                    )
                                    Text(
                                        "💧$rainProb%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rainProb >= 50) appSemanticColors().cool else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        h.windSpeedMs?.let {
                                            com.gogogo.appgo.ui.common.formatWindSpeed(it, uiState.settings.unitSystem)
                                        } ?: "--",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = wxWindSeverity(h.windSpeedMs).fg(),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // COLLAPSIBLE ATMOSPHERIC DETAILS + DAYLIGHT DURATION
        val daylight = computeDaylightDuration(activeSnapshot.sunriseTimeText, activeSnapshot.sunsetTimeText)
        CollapsibleSectionCard(
            title = stringResource(R.string.weather_details_title),
            subtitle = stringResource(R.string.wx_daylight_summary, activeSnapshot.sunriseTimeText, activeSnapshot.sunsetTimeText, daylight),
            expanded = detailsExpanded,
            onToggle = { detailsExpanded = !detailsExpanded },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(
                    Modifier.weight(1f),
                    "体感",
                    activeSnapshot.feelsLikeC?.let { com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem) } ?: "--",
                )
                WxDetailCell(Modifier.weight(1f), "湿度", activeSnapshot.humidityPercent?.let { "$it%" } ?: "--")
                WxDetailCell(Modifier.weight(1f), "云量", activeSnapshot.cloudCoverPercent?.let { "$it%" } ?: "--")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), "站气压", activeSnapshot.pressureHpa?.let { "${"%.0f".format(it)} hPa" } ?: "--")
                WxDetailCell(Modifier.weight(1f), "海平面气压", activeSnapshot.seaLevelPressureHpa?.let { "${"%.0f".format(it)} hPa" } ?: "--")
                WxDetailCell(
                    Modifier.weight(1f),
                    "露点",
                    activeSnapshot.dewPointC?.let { com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem) } ?: "--",
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(
                    Modifier.weight(1f),
                    "阵风",
                    activeSnapshot.windGustMs?.let { com.gogogo.appgo.ui.common.formatWindSpeed(it, uiState.settings.unitSystem) } ?: "--",
                )
                WxDetailCell(
                    Modifier.weight(1f),
                    "风向",
                    activeSnapshot.windDirectionDegree?.let { "$it° ${azimuthDirection(it.toFloat())}" } ?: "--",
                )
                WxDetailCell(
                    Modifier.weight(1f),
                    "能见度",
                    activeSnapshot.visibilityKm?.let {
                        com.gogogo.appgo.ui.common.formatDistance(it.toDouble() * 1000.0, uiState.settings.unitSystem)
                    } ?: "--",
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), "日出", activeSnapshot.sunriseTimeText)
                WxDetailCell(Modifier.weight(1f), "日落", activeSnapshot.sunsetTimeText)
                WxDetailCell(Modifier.weight(1f), "昼长", daylight)
            }
            val moonInfo = remember(activeSnapshot.updateTimeMillis) {
                val ts = if (activeSnapshot.updateTimeMillis > 0L) activeSnapshot.updateTimeMillis else System.currentTimeMillis()
                MoonPhaseCalculator.compute(ts)
            }
            val golden = MoonPhaseCalculator.formatGoldenHourWindow(activeSnapshot.sunriseTimeText, activeSnapshot.sunsetTimeText)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), "月相", "${moonInfo.emoji} ${moonInfo.phaseName} ${moonInfo.illuminationPercent}%")
                WxDetailCell(Modifier.weight(1f), "晨光黄金时刻", golden?.first ?: "--")
                WxDetailCell(Modifier.weight(1f), "暮光黄金时刻", golden?.second ?: "--")
            }
            Text(
                "夜行参考：${moonInfo.nightHikeHint}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // COLLAPSIBLE 7-DAY FORECAST (DEFAULT: COLLAPSED)
        if (activeForecast.isNotEmpty()) {
            val globalMinT = activeForecast.map { it.minTempC }.filter { it.isFinite() }.minOrNull() ?: 0f
            val globalMaxT = activeForecast.map { it.maxTempC }.filter { it.isFinite() }.maxOrNull() ?: 10f
            val tomorrow = activeForecast.firstOrNull()
            val summary = if (tomorrow != null) {
                val dl = formatDaylightSeconds(tomorrow.daylightDurationSeconds)
                    ?: computeDaylightDuration(tomorrow.sunriseTimeText, tomorrow.sunsetTimeText)
                val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                val unitSys = uiState.settings.unitSystem
                val tempPair = "${
                    if (tomorrow.minTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(tomorrow.minTempC, unitSys, 0) else "--"
                }/${
                    if (tomorrow.maxTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(tomorrow.maxTempC, unitSys, 0) else "--"
                }"
                stringResource(R.string.wx_tomorrow_summary, "${wxEmoji(tomorrow.weatherLabel)} ${localizeWxLabel(tomorrow.weatherLabel, isZh)}", tempPair, dl)
            } else "点击展开查看"
            CollapsibleSectionCard(
                title = stringResource(R.string.weather_forecast_7d_title, activeForecast.size),
                subtitle = summary,
                expanded = forecast7dExpanded,
                onToggle = { forecast7dExpanded = !forecast7dExpanded },
            ) {
                Text(
                    "温度区间按未来 ${activeForecast.size} 天统一刻度对齐（${
                        com.gogogo.appgo.ui.common.formatTemperature(globalMinT, uiState.settings.unitSystem, 0)
                    } ~ ${
                        com.gogogo.appgo.ui.common.formatTemperature(globalMaxT, uiState.settings.unitSystem, 0)
                    }）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                activeForecast.forEach { day ->
                    WxForecastRow(
                        day = day,
                        globalMinT = globalMinT,
                        globalMaxT = globalMaxT,
                        unitSystem = uiState.settings.unitSystem,
                        onClick = { selectedForecastDay = day },
                    )
                }
                Text(
                    "点击任意日期查看完整气象、日照、黄金时刻与月相详情",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }

    // UNIFIED LOCATION SWITCHER BOTTOM SHEET
    // Hierarchy: Current Location + Favorites (same level) -> Divider -> Offline Map Regions
    if (locationSheetVisible) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { locationSheetVisible = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.weather_select_location), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (uiState.regionWeathers.isNotEmpty() || uiState.favoriteWeatherLocations.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onRefreshAllRegions,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("全部更新", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Current Location (Level 1)
                LocationSwitchRow(
                    icon = "📍",
                    title = stringResource(R.string.wx_current_location),
                    subtitle = uiState.currentAddressText.ifBlank { uiState.weather.source },
                    tempC = uiState.weather.temperatureC,
                    windMs = uiState.weather.windSpeedMs,
                    unitSystem = uiState.settings.unitSystem,
                    selected = previewLoc == null && selectedRegion == null && selectedFavorite == null,
                    onClick = {
                        onSelectRegion(null)
                        locationSheetVisible = false
                    },
                )

                // Favorites at the SAME level as Current Location
                uiState.favoriteWeatherLocations.forEach { fav ->
                    LocationSwitchRow(
                        icon = "★",
                        title = fav.name,
                        subtitle = if (fav.isLoading) "更新中..." else fav.subtitle.ifBlank { fav.snapshot.source },
                        tempC = fav.snapshot.temperatureC,
                        windMs = fav.snapshot.windSpeedMs,
                        unitSystem = uiState.settings.unitSystem,
                        selected = previewLoc == null && selectedFavorite?.id == fav.id,
                        onClick = {
                            onSelectFavorite(fav.id)
                            locationSheetVisible = false
                        },
                        onRemove = { onRemoveFavorite(fav.id) },
                    )
                }

                // Divider separating Offline Map Region Weather
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    "离线地图区域（自动同步并缓存）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )

                if (uiState.regionWeathers.isEmpty()) {
                    Text(
                        "尚未下载离线地图区域。前往「我的 → 离线地图」下载后自动出现在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    uiState.regionWeathers.forEach { reg ->
                        LocationSwitchRow(
                            icon = "🗺",
                            title = reg.regionName,
                            subtitle = when {
                                reg.isLoading -> "更新中..."
                                reg.snapshot.updateTimeMillis > 0L ->
                                    "${reg.snapshot.source} · ${formatDateTime(reg.snapshot.updateTimeMillis)}"
                                else -> "等待联网获取"
                            },
                            tempC = reg.snapshot.temperatureC,
                            windMs = reg.snapshot.windSpeedMs,
                            unitSystem = uiState.settings.unitSystem,
                            selected = previewLoc == null && selectedRegion?.regionId == reg.regionId,
                            onClick = {
                                onSelectRegion(reg.regionId)
                                locationSheetVisible = false
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        locationSheetVisible = false
                        searchDrawerVisible = true
                    },
                ) {
                    Text("🔎 查询其他城市 / 山峰")
                }
            }
        }
    }

    selectedForecastDay?.let { day ->
        WxForecastDetailDialog(
            day = day,
            unitSystem = uiState.settings.unitSystem,
            onDismiss = { selectedForecastDay = null },
        )
    }
}

@Composable
private fun LocationSwitchRow(
    icon: String,
    title: String,
    subtitle: String,
    tempC: Float?,
    windMs: Float?,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(icon, style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        title + if (selected) "  ✓" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        tempC?.let { com.gogogo.appgo.ui.common.formatTemperature(it, unitSystem) } ?: "--",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = wxTempSeverity(tempC).fg(),
                    )
                    if (windMs != null) {
                        Text(
                            com.gogogo.appgo.ui.common.formatWindSpeed(windMs, unitSystem),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onRemove != null) {
                    Text(
                        "✕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRemove)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyTempCurveChart(
    hourly: List<WeatherHourlyPoint>,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 116.dp,
) {
    val chartColors = rememberAppChartColors()
    val sem = appSemanticColors()
    val tempColor = MaterialTheme.colorScheme.primary
    val rainColor = sem.cool
    val peakColor = sem.warn
    val troughColor = sem.cool
    val textMeasurer = rememberTextMeasurer()

    val validPoints = remember(hourly) {
        hourly.mapIndexedNotNull { i, h -> h.temperatureC?.let { i to it } }
    }
    if (validPoints.size < 2) return

    val minT = validPoints.minOf { it.second }
    val maxT = validPoints.maxOf { it.second }
    val midT = (minT + maxT) / 2f
    val range = (maxT - minT).coerceAtLeast(1f)
    val peakEntry = validPoints.maxBy { it.second }
    val troughEntry = validPoints.minBy { it.second }
    val hasRain = hourly.any { (it.precipProbabilityPercent ?: 0) > 0 }
    val maxRain = hourly.maxOfOrNull { it.precipProbabilityPercent ?: 0 } ?: 0
    val crossesZero = minT < 0f && maxT > 0f
    val allBelowZero = maxT <= 0f

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Legend + extrema header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tempLegend = if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) "● Temp (°F)" else stringResource(R.string.wx_legend_temp)
                Text(tempLegend, style = MaterialTheme.typography.labelSmall, color = tempColor)
                if (hasRain) {
                    Text(
                        stringResource(R.string.wx_legend_precip, maxRain),
                        style = MaterialTheme.typography.labelSmall,
                        color = rainColor,
                    )
                } else if (allBelowZero) {
                    Text(
                        stringResource(R.string.wx_legend_subzero),
                        style = MaterialTheme.typography.labelSmall,
                        color = rainColor,
                    )
                }
            }
            Text(
                stringResource(
                    R.string.wx_legend_high_low,
                    "%.1f".format(if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) maxT * 9f / 5f + 32f else maxT),
                    "%.1f".format(if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) minT * 9f / 5f + 32f else minT),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Y-axis + Chart well + aligned X-axis timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .height(chartHeight)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                val fmtAxis = { c: Float ->
                    com.gogogo.appgo.ui.common.formatTemperature(c, unitSystem, decimals = 0)
                        .removeSuffix("C").removeSuffix("F")
                }
                Text(fmtAxis(maxT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                Text(fmtAxis(midT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f), maxLines = 1)
                Text(fmtAxis(minT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    shape = ChartCornerShape,
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val padX = 12.dp.toPx()
                        val padTop = 14.dp.toPx()
                        val padBot = 14.dp.toPx()
                        val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                        val chartH = (size.height - padTop - padBot).coerceAtLeast(1f)
                        val n = (hourly.size - 1).coerceAtLeast(1).toFloat()

                        drawChartGrid(
                            gridColor = chartColors.grid,
                            topPad = padTop,
                            usableHeight = chartH,
                            leftPad = padX,
                            usableWidth = chartW,
                            verticalFractions = listOf(0.25f, 0.5f, 0.75f),
                        )

                        // Precipitation probability bars
                        val barW = (chartW / hourly.size.coerceAtLeast(1)) * 0.55f
                        hourly.forEachIndexed { i, h ->
                            val prob = (h.precipProbabilityPercent ?: 0).coerceIn(0, 100) / 100f
                            if (prob > 0f) {
                                val x = padX + (i / n) * chartW - barW / 2f
                                val bh = prob * chartH * 0.48f
                                drawRect(
                                    color = rainColor.copy(alpha = 0.24f),
                                    topLeft = Offset(x, padTop + chartH - bh),
                                    size = Size(barW, bh),
                                )
                            }
                        }

                        // Optional 0°C freezing reference line when curve crosses freezing point
                        if (crossesZero) {
                            val zeroY = padTop + (1f - (0f - minT) / range) * chartH
                            drawLine(
                                color = rainColor.copy(alpha = 0.65f),
                                start = Offset(padX, zeroY),
                                end = Offset(padX + chartW, zeroY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                            )
                            drawChartAnnotationBadge(
                                textMeasurer = textMeasurer,
                                text = if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) "32°F" else "0°C",
                                anchor = Offset(padX + chartW - 14.dp.toPx(), zeroY),
                                textColor = rainColor,
                                backgroundColor = chartColors.badgeBg,
                                placeAbove = true,
                                verticalGapPx = 3.dp.toPx(),
                            )
                        }

                        fun pointOffset(idx: Int, temp: Float): Offset = Offset(
                            x = padX + (idx / n) * chartW,
                            y = padTop + (1f - (temp - minT) / range) * chartH,
                        )

                        val line = Path()
                        val fill = Path()
                        validPoints.forEachIndexed { k, (idx, t) ->
                            val pt = pointOffset(idx, t)
                            if (k == 0) {
                                line.moveTo(pt.x, pt.y)
                                fill.moveTo(pt.x, padTop + chartH)
                                fill.lineTo(pt.x, pt.y)
                            } else {
                                line.lineTo(pt.x, pt.y)
                                fill.lineTo(pt.x, pt.y)
                            }
                        }
                        val lastPt = pointOffset(validPoints.last().first, validPoints.last().second)
                        fill.lineTo(lastPt.x, padTop + chartH)
                        fill.close()

                        drawPath(
                            path = fill,
                            brush = Brush.verticalGradient(
                                colors = listOf(tempColor.copy(alpha = 0.22f), tempColor.copy(alpha = 0.02f)),
                                startY = padTop,
                                endY = padTop + chartH,
                            ),
                        )
                        drawPath(
                            path = line,
                            color = tempColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Current ("现在") marker dot
                        val nowPt = pointOffset(validPoints.first().first, validPoints.first().second)
                        drawCircle(color = tempColor.copy(alpha = 0.25f), radius = 6.dp.toPx(), center = nowPt)
                        drawCircle(color = chartColors.dotHaloBg, radius = 4.dp.toPx(), center = nowPt)
                        drawCircle(color = tempColor, radius = 2.8.dp.toPx(), center = nowPt)

                        // Peak & trough marker dots + temperature value badges
                        val peakPt = pointOffset(peakEntry.first, peakEntry.second)
                        val troughPt = pointOffset(troughEntry.first, troughEntry.second)
                        drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = peakPt)
                        drawCircle(color = peakColor, radius = 3.dp.toPx(), center = peakPt)
                        drawChartAnnotationBadge(
                            textMeasurer = textMeasurer,
                            text = com.gogogo.appgo.ui.common.formatTemperature(peakEntry.second, unitSystem).removeSuffix("C").removeSuffix("F"),
                            anchor = peakPt,
                            textColor = peakColor,
                            backgroundColor = chartColors.badgeBg,
                            placeAbove = true,
                            verticalGapPx = 5.dp.toPx(),
                        )

                        drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = troughPt)
                        drawCircle(color = troughColor, radius = 3.dp.toPx(), center = troughPt)
                        drawChartAnnotationBadge(
                            textMeasurer = textMeasurer,
                            text = com.gogogo.appgo.ui.common.formatTemperature(troughEntry.second, unitSystem).removeSuffix("C").removeSuffix("F"),
                            anchor = troughPt,
                            textColor = troughColor,
                            backgroundColor = chartColors.badgeBg,
                            placeAbove = false,
                            verticalGapPx = 5.dp.toPx(),
                        )
                    }
                }

                // Clean X-axis time anchors strictly aligned under the plot area
                if (hourly.size >= 4) {
                    val midIdx = hourly.size / 2
                    val q1Idx = hourly.size / 4
                    val q3Idx = (hourly.size * 3) / 4
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.panel_now), style = MaterialTheme.typography.labelSmall, color = tempColor, fontWeight = FontWeight.Medium)
                        Text(hourly[q1Idx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly[midIdx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly[q3Idx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly.last().timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                    }
                }
            }
        }
    }
}

@Composable
private fun WxAdvisoryBanner(advice: OutdoorWeatherAdvisory) {
    val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
    val locAdvice = localizeAdvisory(advice, isZh)
    val sem = appSemanticColors()
    val (bg, fg, tag) = when (advice.level) {
        "DANGER" -> Triple(sem.dangerBg, sem.danger, stringResource(R.string.wx_sev_danger))
        "WARN" -> Triple(sem.warnBg, sem.warn, stringResource(R.string.wx_sev_warn))
        else -> Triple(sem.safeBg, sem.safe, stringResource(R.string.wx_sev_safe))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(shape = RoundedCornerShape(6.dp), color = fg) {
                Text(
                    tag,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(locAdvice.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg)
                Text(locAdvice.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun WxSeverityTile(
    modifier: Modifier,
    label: String,
    value: String,
    severity: WxSeverity,
) {
    val sem = appSemanticColors()
    val sevFg = severity.fg()
    val sevLabel = when (severity) {
        WxSeverity.SAFE -> stringResource(R.string.wx_sev_safe)
        WxSeverity.COOL -> stringResource(R.string.wx_sev_cool)
        WxSeverity.WARN -> stringResource(R.string.wx_sev_warn)
        WxSeverity.DANGER -> stringResource(R.string.wx_sev_danger)
        WxSeverity.UNKNOWN -> "--"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(severity.bg())
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = sevFg, maxLines = 1)
        Text(sevLabel, style = MaterialTheme.typography.labelSmall, color = sevFg)
    }
}

@Composable
private fun WxDetailCell(
    modifier: Modifier,
    label: String,
    value: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun formatForecastDateLabel(dateText: String): Pair<String, String> {
    return runCatching {
        val date = LocalDate.parse(dateText)
        val today = LocalDate.now()
        val dayName = when (date) {
            today -> "今天"
            today.plusDays(1) -> "明天"
            today.plusDays(2) -> "后天"
            else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.SIMPLIFIED_CHINESE)
        }
        dayName to "${"%02d".format(date.monthValue)}-${"%02d".format(date.dayOfMonth)}"
    }.getOrElse {
        dateText.removePrefix("2026-").removePrefix("2025-") to ""
    }
}

private fun formatDaylightSeconds(seconds: Float?): String? {
    val s = seconds ?: return null
    if (!s.isFinite() || s <= 0f) return null
    val totalMin = (s / 60f).roundToInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return "${h}h ${m}m"
}

private fun buildDailyOutdoorAdvice(
    day: WeatherDailyForecast,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
): OutdoorWeatherAdvisory {
    val rainProb = day.precipProbabilityPercent ?: 0
    return when {
        day.windSpeedMs >= 10.8f || day.windGustMs >= 15f ->
            OutdoorWeatherAdvisory("DANGER", "强风警示", "当日最大阵风可达 ${com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem)}，高海拔垭口注意失温与侧风风险。")
        day.precipitationMm >= 15f ->
            OutdoorWeatherAdvisory("DANGER", "强降水风险", "预计累计降水 ${"%.1f".format(day.precipitationMm)} mm，请避免溪谷露营与涉水路线。")
        rainProb >= 60 || day.precipitationMm >= 3f ->
            OutdoorWeatherAdvisory("WARN", "注意降雨", "降水概率 $rainProb%，累计约 ${"%.1f".format(day.precipitationMm)} mm，备好防雨装备。")
        day.minTempC.isFinite() && day.minTempC <= 0f ->
            OutdoorWeatherAdvisory("WARN", "低温结冰", "最低温 ${com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem)}，早晚山路可能结冰，注意防滑与保暖。")
        (day.uvIndexMax ?: 0f) >= 7f ->
            OutdoorWeatherAdvisory("WARN", "强紫外线", "紫外线峰值 ${"%.1f".format(day.uvIndexMax)}，做好防晒与补水。")
        else ->
            OutdoorWeatherAdvisory("SAFE", "适宜户外", "当日气象条件整体平稳，出行前请留意实时临近预报。")
    }
}

@Composable
private fun WxForecastRow(
    day: WeatherDailyForecast,
    globalMinT: Float,
    globalMaxT: Float,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    onClick: () -> Unit,
) {
    val sem = appSemanticColors()
    val worst = listOf(
        wxRainSeverity(day.precipitationMm),
        wxWindSeverity(day.windSpeedMs),
        wxTempSeverity(day.minTempC.takeIf { it.isFinite() } ?: day.maxTempC.takeIf { it.isFinite() }),
        wxUvSeverity(day.uvIndexMax),
    ).filter { it != WxSeverity.UNKNOWN }.maxByOrNull { it.ordinal } ?: WxSeverity.SAFE
    val (dayLabel, shortDate) = formatForecastDateLabel(day.dateText)
    val span = (globalMaxT - globalMinT).coerceAtLeast(1f)
    val startFrac = if (day.minTempC.isFinite()) ((day.minTempC - globalMinT) / span).coerceIn(0f, 1f) else 0f
    val endFrac = if (day.maxTempC.isFinite()) ((day.maxTempC - globalMinT) / span).coerceIn(startFrac, 1f) else 1f
    val daylightText = formatDaylightSeconds(day.daylightDurationSeconds)
        ?: computeDaylightDuration(day.sunriseTimeText, day.sunsetTimeText)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top line: day + condition + rain + proportional 7-day temp bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(worst.fg()),
                )
                Text(wxEmoji(day.weatherLabel), style = MaterialTheme.typography.titleMedium)
                Column(modifier = Modifier.width(68.dp)) {
                    Text(
                        text = if (shortDate.isNotBlank()) "$dayLabel $shortDate" else dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    val rowIsZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                    Text(
                        localizeWxLabel(day.weatherLabel, rowIsZh),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Column(
                    modifier = Modifier.width(42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val rp = day.precipProbabilityPercent
                    Text(
                        text = rp?.let { "💧$it%" } ?: "💧--",
                        style = MaterialTheme.typography.labelSmall,
                        color = if ((rp ?: 0) >= 40) sem.cool else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (day.precipitationMm > 0.05f) {
                        Text(
                            "${"%.1f".format(day.precipitationMm)}mm",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.cool,
                            maxLines = 1,
                        )
                    }
                }
                // Proportional 7-day temperature bar
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (day.minTempC.isFinite()) {
                            com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem, 0).removeSuffix("C").removeSuffix("F")
                        } else "--",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sem.cool,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(34.dp),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                        ) {
                            val barWidthFrac = (endFrac - startFrac).coerceAtLeast(0.08f)
                            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val startOffset = maxWidth * startFrac
                                val barW = (maxWidth * barWidthFrac).coerceAtLeast(6.dp)
                                Box(
                                    modifier = Modifier
                                        .offset(x = startOffset)
                                        .width(barW)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(sem.cool, worst.fg()),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                    Text(
                        text = if (day.maxTempC.isFinite()) {
                            com.gogogo.appgo.ui.common.formatTemperature(day.maxTempC, unitSystem, 0).removeSuffix("C").removeSuffix("F")
                        } else "--",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = worst.fg(),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        modifier = Modifier.width(30.dp),
                    )
                }
                Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Bottom micro-line: Wind + UV + Sunrise/Sunset/Daylight — aligned with main weather details!
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "风 ${com.gogogo.appgo.ui.common.formatWindSpeed(day.windSpeedMs, unitSystem)}" +
                        if (day.windGustMs > 0f) "(阵${com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem).substringBefore(" ")})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = wxWindSeverity(day.windSpeedMs).fg(),
                    maxLines = 1,
                )
                Text(
                    text = "UV ${day.uvIndexMax?.let { "%.1f".format(it) } ?: "--"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = wxUvSeverity(day.uvIndexMax).fg(),
                    maxLines = 1,
                )
                Text(
                    text = "🌅 ${day.sunriseTimeText}–${day.sunsetTimeText} · $daylightText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WxForecastDetailDialog(
    day: WeatherDailyForecast,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    onDismiss: () -> Unit,
) {
    val (dayLabel, shortDate) = formatForecastDateLabel(day.dateText)
    val daylight = formatDaylightSeconds(day.daylightDurationSeconds)
        ?: computeDaylightDuration(day.sunriseTimeText, day.sunsetTimeText)
    val sunshine = formatDaylightSeconds(day.sunshineDurationSeconds) ?: "--"
    val golden = MoonPhaseCalculator.formatGoldenHourWindow(day.sunriseTimeText, day.sunsetTimeText)
    val dayMillis = remember(day.dateText) {
        runCatching {
            LocalDate.parse(day.dateText).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    }
    val moonInfo = remember(dayMillis) { MoonPhaseCalculator.compute(dayMillis) }
    val advice = remember(day, unitSystem) { buildDailyOutdoorAdvice(day, unitSystem) }
    val cellBg = rememberAppChartColors().surface

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(wxEmoji(day.weatherLabel), style = MaterialTheme.typography.headlineSmall)
                Column {
                    Text(
                        "$dayLabel · ${if (shortDate.isNotBlank()) shortDate else day.dateText}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val dlgIsZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                    Text(
                        "${localizeWxLabel(day.weatherLabel, dlgIsZh)} · ${
                            if (day.minTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem).removeSuffix("C").removeSuffix("F") else "--"
                        } ~ ${
                            if (day.maxTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.maxTempC, unitSystem) else "--"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Cohesive outdoor advisory banner matching the main weather screen
                WxAdvisoryBanner(advice = advice)

                // 4-tile severity summary matching top dashboard
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxSeverityTile(
                        Modifier.weight(1f),
                        "最低温",
                        if (day.minTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem, 0) else "--",
                        wxTempSeverity(day.minTempC.takeIf { it.isFinite() }),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_precip),
                        "${"%.1f".format(day.precipitationMm)}mm",
                        wxRainSeverity(day.precipitationMm),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_wind),
                        com.gogogo.appgo.ui.common.formatWindSpeed(day.windSpeedMs, unitSystem),
                        wxWindSeverity(day.windSpeedMs),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        "UV峰值",
                        day.uvIndexMax?.let { "%.1f".format(it) } ?: "--",
                        wxUvSeverity(day.uvIndexMax),
                    )
                }

                // Detailed meteorology grid matching "详细气象与日照"
                Text(
                    "详细气象",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val feelsRange = if (day.apparentTempMinC != null && day.apparentTempMaxC != null) {
                        "${com.gogogo.appgo.ui.common.formatTemperature(day.apparentTempMinC, unitSystem, 0).removeSuffix("C").removeSuffix("F")}~${com.gogogo.appgo.ui.common.formatTemperature(day.apparentTempMaxC, unitSystem, 0)}"
                    } else "--"
                    WxDetailCell(Modifier.weight(1f), "体感范围", feelsRange, cellBg)
                    WxDetailCell(Modifier.weight(1f), "降水概率", day.precipProbabilityPercent?.let { "$it%" } ?: "--", cellBg)
                    WxDetailCell(
                        Modifier.weight(1f),
                        "降水时长",
                        day.precipitationHours?.let { "${"%.1f".format(it)} h" } ?: "--",
                        cellBg,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), "最大阵风", com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem), cellBg)
                    WxDetailCell(
                        Modifier.weight(1f),
                        "主导风向",
                        day.windDirectionDegree?.let { "$it° ${azimuthDirection(it.toFloat())}" } ?: "--",
                        cellBg,
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        "能见度参考",
                        com.gogogo.appgo.ui.common.formatDistance(day.visibilityKm.toDouble() * 1000.0, unitSystem),
                        cellBg,
                    )
                }

                // Daylight & Moon section matching "详细气象与日照"
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    "日照与月相",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), "日出", day.sunriseTimeText, cellBg)
                    WxDetailCell(Modifier.weight(1f), "日落", day.sunsetTimeText, cellBg)
                    WxDetailCell(Modifier.weight(1f), "昼长", daylight, cellBg)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), "有效日照", sunshine, cellBg)
                    WxDetailCell(Modifier.weight(1f), "晨光黄金时刻", golden?.first ?: "--", cellBg)
                    WxDetailCell(Modifier.weight(1f), "暮光黄金时刻", golden?.second ?: "--", cellBg)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), "月相", "${moonInfo.emoji} ${moonInfo.phaseName} ${moonInfo.illuminationPercent}%", cellBg)
                    WxDetailCell(Modifier.weight(1f), "日期", day.dateText, cellBg)
                }
                Text(
                    "夜行参考：${moonInfo.nightHikeHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.weather_close)) }
        },
    )
}
