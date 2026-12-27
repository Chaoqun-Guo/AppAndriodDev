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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.gogogo.appgo.ui.screens.weather.HourlyTempCurveChart
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

internal enum class WxSeverity(val label: String) {
    SAFE("适宜"),
    COOL("偏凉"),
    WARN("注意"),
    DANGER("警戒"),
    UNKNOWN("--"),
}

@Composable
internal fun WxSeverity.fg(): Color {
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
internal fun WxSeverity.bg(): Color {
    val sem = appSemanticColors()
    return when (this) {
        WxSeverity.SAFE -> sem.safeBg
        WxSeverity.COOL -> sem.coolBg
        WxSeverity.WARN -> sem.warnBg
        WxSeverity.DANGER -> sem.dangerBg
        WxSeverity.UNKNOWN -> sem.neutralBg
    }
}

internal fun wxTempSeverity(tempC: Float?): WxSeverity = when {
    tempC == null -> WxSeverity.UNKNOWN
    tempC <= 0f || tempC >= 35f -> WxSeverity.DANGER
    tempC >= 30f -> WxSeverity.WARN
    tempC < 10f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

internal fun wxRainSeverity(mm: Float?): WxSeverity = when {
    mm == null -> WxSeverity.UNKNOWN
    mm >= 10f -> WxSeverity.DANGER
    mm >= 2f -> WxSeverity.WARN
    mm > 0.1f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

internal fun wxWindSeverity(mps: Float?): WxSeverity = when {
    mps == null -> WxSeverity.UNKNOWN
    mps >= 10.8f -> WxSeverity.DANGER
    mps >= 5.5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

internal fun wxUvSeverity(uv: Float?): WxSeverity = when {
    uv == null -> WxSeverity.UNKNOWN
    uv >= 8f -> WxSeverity.DANGER
    uv >= 5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

internal fun isZhLocale(context: android.content.Context): Boolean =
    context.resources.configuration.locales[0].language.startsWith("zh", ignoreCase = true)

internal fun localizeWxLabel(raw: String, isZh: Boolean): String {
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

internal fun localizeAdvisory(advice: OutdoorWeatherAdvisory, isZh: Boolean): OutdoorWeatherAdvisory {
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

internal fun wxEmoji(label: String): String = when {
    label.contains("雷") -> "⛈"
    label.contains("雪") -> "❄"
    label.contains("雨") -> "🌧"
    label.contains("雾") -> "🌫"
    label.contains("阴") -> "☁"
    label.contains("多云") -> "⛅"
    label.contains("晴") -> "☀"
    else -> "🌤"
}

internal fun computeDaylightDuration(sunrise: String, sunset: String): String {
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
                previewLoc.elevationMeters?.let { stringResource(R.string.wx_elev_badge, it.roundToInt()) },
                "${"%.3f".format(previewLoc.latitude)}, ${"%.3f".format(previewLoc.longitude)}",
            ).joinToString(" · ")
            activeBadge = stringResource(R.string.wx_badge_search)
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
                selectedFavorite.elevationMeters?.let { stringResource(R.string.wx_elev_badge, it.roundToInt()) },
                "${"%.3f".format(selectedFavorite.latitude)}, ${"%.3f".format(selectedFavorite.longitude)}",
            ).joinToString(" · ")
            activeBadge = stringResource(R.string.wx_badge_fav)
            activeSnapshot = selectedFavorite.snapshot
            activeHourly = selectedFavorite.hourly24h
            activeForecast = selectedFavorite.forecast7d
            activeLoading = selectedFavorite.isLoading
            activeError = selectedFavorite.errorMessage
        }
        selectedRegion != null -> {
            activeIconPrefix = "🗺"
            activeName = selectedRegion.regionName
            activeSubtitle = stringResource(
                R.string.wx_subtitle_region,
                "%.4f".format(selectedRegion.latitude),
                "%.4f".format(selectedRegion.longitude),
            )
            activeBadge = stringResource(R.string.wx_badge_region)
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
                } else stringResource(R.string.wx_wait_gps)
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
                    .clip(RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD))
                    .clickable { locationSheetVisible = true },
                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val searchDesc = stringResource(if (searchDrawerVisible) R.string.wx_collapse else R.string.weather_search_btn)
                val refreshDesc = stringResource(R.string.action_refresh)
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { searchDrawerVisible = !searchDrawerVisible }
                        .semantics { contentDescription = searchDesc },
                    shape = RoundedCornerShape(12.dp),
                    color = if (searchDrawerVisible) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        if (searchDrawerVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    val iconTint = if (searchDrawerVisible) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                    Canvas(modifier = Modifier.fillMaxSize().padding(11.dp)) {
                        val r = size.minDimension * 0.36f
                        val c = Offset(size.width * 0.42f, size.height * 0.42f)
                        drawCircle(color = iconTint, radius = r, center = c, style = Stroke(width = 2.dp.toPx()))
                        drawLine(
                            color = iconTint,
                            start = Offset(c.x + r * 0.72f, c.y + r * 0.72f),
                            end = Offset(size.width * 0.92f, size.height * 0.92f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !activeLoading) {
                            when {
                                previewLoc != null -> onRefreshPreview()
                                selectedFavorite != null -> onRefreshFavorite(selectedFavorite.id)
                                selectedRegion != null -> onRefreshRegion(selectedRegion.regionId)
                                else -> onRefreshCurrent()
                            }
                        }
                        .semantics { contentDescription = refreshDesc },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    val iconTint = if (activeLoading) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.onSurface
                    Canvas(modifier = Modifier.fillMaxSize().padding(11.dp)) {
                        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val pad = size.minDimension * 0.1f
                        val r = (size.minDimension - pad * 2f) / 2f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawArc(
                            color = iconTint,
                            startAngle = -35f,
                            sweepAngle = 290f,
                            useCenter = false,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2f, r * 2f),
                            style = stroke,
                        )
                        // Clean triangular arrow head at the end of the arc (-35 deg = top-right)
                        val rad = Math.toRadians(-35.0)
                        val tipX = cx + (r * kotlin.math.cos(rad)).toFloat()
                        val tipY = cy + (r * kotlin.math.sin(rad)).toFloat()
                        val arrowPath = Path().apply {
                            moveTo(tipX + 2.dp.toPx(), tipY + 1.dp.toPx())
                            lineTo(tipX - 4.5.dp.toPx(), tipY + 0.5.dp.toPx())
                            lineTo(tipX - 0.5.dp.toPx(), tipY - 4.5.dp.toPx())
                            close()
                        }
                        drawPath(arrowPath, color = iconTint)
                    }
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
                    stringResource(R.string.wx_offline_banner),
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
                elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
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
                            label = { Text(stringResource(R.string.wx_search_label)) },
                            placeholder = { Text(stringResource(R.string.wx_search_placeholder)) },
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
                            stringResource(R.string.wx_search_hint),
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
                                            Text(stringResource(R.string.wx_fav_tag), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                                    stringResource(R.string.wx_view_chevron),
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
            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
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
                        val updatedShort = if (activeSnapshot.updateTimeMillis > 0L) {
                            val timePart = formatDateTime(activeSnapshot.updateTimeMillis).substringAfterLast(" ")
                            val offlineTag = if (uiState.isOffline) (if (isZh) " · 离线" else " · Offline") else ""
                            " · $timePart$offlineTag"
                        } else ""
                        Text(
                            if (activeLoading && activeSnapshot.updateTimeMillis <= 0L) {
                                if (isZh) "正在获取天气..." else "Fetching weather..."
                            } else localizeWxLabel(activeSnapshot.source, isZh) + updatedShort,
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

                if (previewLoc != null || selectedFavorite != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            previewLoc != null -> {
                                OutlinedButton(
                                    onClick = onSavePreviewAsFavorite,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                ) {
                                    Text(stringResource(R.string.wx_fav_save), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            selectedFavorite != null -> {
                                Text(
                                    stringResource(R.string.wx_fav_remove),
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

                // Inline outdoor advisory banners inside the main weather card (less card fragmentation)
                if (advisories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        advisories.forEach { adv -> WxAdvisoryBanner(adv) }
                    }
                }
            }
        }

        // 24-HOUR TEMPERATURE CURVE + SCROLLABLE CARDS
        if (activeHourly.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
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
                            if (countdown != null) {
                                val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                                Text(
                                    localizeDaylightCountdown(countdown.label, isZh),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (countdown.isApproachingSunset) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (countdown.isApproachingSunset) appSemanticColors().warn
                                    else MaterialTheme.colorScheme.primary,
                                )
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
                    stringResource(R.string.wx_lbl_feels),
                    activeSnapshot.feelsLikeC?.let { com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem) } ?: "--",
                )
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_humidity), activeSnapshot.humidityPercent?.let { "$it%" } ?: "--")
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_clouds), activeSnapshot.cloudCoverPercent?.let { "$it%" } ?: "--")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_pressure_stn), activeSnapshot.pressureHpa?.let { "${"%.0f".format(it)} hPa" } ?: "--")
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_pressure_msl), activeSnapshot.seaLevelPressureHpa?.let { "${"%.0f".format(it)} hPa" } ?: "--")
                WxDetailCell(
                    Modifier.weight(1f),
                    stringResource(R.string.wx_lbl_dewpoint),
                    activeSnapshot.dewPointC?.let { com.gogogo.appgo.ui.common.formatTemperature(it, uiState.settings.unitSystem) } ?: "--",
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(
                    Modifier.weight(1f),
                    stringResource(R.string.wx_lbl_gust),
                    activeSnapshot.windGustMs?.let { com.gogogo.appgo.ui.common.formatWindSpeed(it, uiState.settings.unitSystem) } ?: "--",
                )
                WxDetailCell(
                    Modifier.weight(1f),
                    stringResource(R.string.wx_lbl_wind_dir),
                    activeSnapshot.windDirectionDegree?.let { "$it° ${azimuthDirection(it.toFloat())}" } ?: "--",
                )
                WxDetailCell(
                    Modifier.weight(1f),
                    stringResource(R.string.wx_lbl_visibility),
                    activeSnapshot.visibilityKm?.let {
                        com.gogogo.appgo.ui.common.formatDistance(it.toDouble() * 1000.0, uiState.settings.unitSystem)
                    } ?: "--",
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_sunrise), activeSnapshot.sunriseTimeText)
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_sunset), activeSnapshot.sunsetTimeText)
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_daylight), daylight)
            }
            val moonInfo = remember(activeSnapshot.updateTimeMillis) {
                val ts = if (activeSnapshot.updateTimeMillis > 0L) activeSnapshot.updateTimeMillis else System.currentTimeMillis()
                MoonPhaseCalculator.compute(ts)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_moon), "${moonInfo.emoji} ${moonInfo.phaseName} ${moonInfo.illuminationPercent}%")
                WxDetailCell(Modifier.weight(1.4f), stringResource(R.string.wx_night_hint_lbl), moonInfo.nightHikeHint)
            }

            // Offline Summit Temperature & Wind-Chill Estimator
            val baseTemp = activeSnapshot.temperatureC
            val baseWind = activeSnapshot.windSpeedMs
            if (baseTemp != null) {
                var summitGainMeters by rememberSaveable { mutableStateOf(500) }
                val sem = appSemanticColors()
                val est = remember(baseTemp, baseWind, summitGainMeters) {
                    com.gogogo.appgo.domain.weather.MountainLapseEstimator.estimate(
                        baseTempC = baseTemp,
                        baseWindMs = baseWind ?: 0f,
                        elevationGainMeters = summitGainMeters,
                    )
                }
                val (riskRes, riskFg, riskBg) = when (est.risk) {
                    com.gogogo.appgo.domain.weather.SummitColdRisk.SAFE -> Triple(R.string.summit_risk_safe, sem.safe, sem.safeBg)
                    com.gogogo.appgo.domain.weather.SummitColdRisk.COOL -> Triple(R.string.summit_risk_cool, sem.cool, sem.coolBg)
                    com.gogogo.appgo.domain.weather.SummitColdRisk.WARN -> Triple(R.string.summit_risk_warn, sem.warn, sem.warnBg)
                    com.gogogo.appgo.domain.weather.SummitColdRisk.DANGER -> Triple(R.string.summit_risk_danger, sem.danger, sem.dangerBg)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.summit_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(shape = RoundedCornerShape(6.dp), color = riskBg) {
                        Text(
                            stringResource(riskRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = riskFg,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                val isImp = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
                val gainOptions = if (isImp) {
                    listOf(305 to "+1000ft", 457 to "+1500ft", 914 to "+3000ft", 1524 to "+5000ft")
                } else {
                    listOf(300 to "+300m", 500 to "+500m", 1000 to "+1000m", 1500 to "+1500m")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    gainOptions.forEach { (meters, label) ->
                        val selected = summitGainMeters == meters
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { summitGainMeters = meters },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.summit_temp_lbl),
                        com.gogogo.appgo.ui.common.formatTemperature(est.estimatedTempC, uiState.settings.unitSystem),
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.summit_chill_lbl),
                        com.gogogo.appgo.ui.common.formatTemperature(est.windChillC, uiState.settings.unitSystem),
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.summit_wind_lbl),
                        com.gogogo.appgo.ui.common.formatWindSpeed(est.estimatedWindMs, uiState.settings.unitSystem),
                    )
                }
                Text(
                    stringResource(R.string.summit_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Offline Golden Hour / Blue Hour & headlamp cutoff window
            val activeCoords = previewLoc?.let { it.latitude to it.longitude }
                ?: selectedFavorite?.let { it.latitude to it.longitude }
                ?: selectedRegion?.let { it.latitude to it.longitude }
                ?: uiState.currentLatitude?.let { lat ->
                    uiState.currentLongitude?.let { lon -> lat to lon }
                }
            if (activeCoords != null) {
                val daylightWin = remember(activeCoords) {
                    com.gogogo.appgo.domain.weather.DaylightWindowCalculator.compute(
                        latitudeDeg = activeCoords.first,
                        longitudeDeg = activeCoords.second,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.daylight_win_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(
                            R.string.daylight_win_total,
                            daylightWin.daylightMinutes / 60,
                            daylightWin.daylightMinutes % 60,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.daylight_dawn_lbl),
                        daylightWin.formatClock(daylightWin.civilDawnMillis),
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.daylight_golden_am_lbl),
                        "${daylightWin.formatClock(daylightWin.sunriseMillis)}–${daylightWin.formatClock(daylightWin.morningGoldenEndMillis)}",
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.daylight_noon_lbl),
                        "${daylightWin.formatClock(daylightWin.solarNoonMillis)} (${"%.0f".format(daylightWin.solarNoonElevationDeg)}°)",
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.daylight_golden_pm_lbl),
                        "${daylightWin.formatClock(daylightWin.eveningGoldenStartMillis)}–${daylightWin.formatClock(daylightWin.sunsetMillis)}",
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.daylight_dusk_lbl),
                        daylightWin.formatClock(daylightWin.civilDuskMillis),
                    )
                }
                Text(
                    stringResource(R.string.daylight_win_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // COLLAPSIBLE OFFLINE HIKING LAYERING ADVISOR (DEFAULT: COLLAPSED)
        if (activeSnapshot.temperatureC != null) {
            var layerIntensity by rememberSaveable { mutableStateOf(com.gogogo.appgo.domain.weather.HikeIntensity.MODERATE.name) }
            val currentIntensity = com.gogogo.appgo.domain.weather.HikeIntensity.entries
                .firstOrNull { it.name == layerIntensity }
                ?: com.gogogo.appgo.domain.weather.HikeIntensity.MODERATE
            val plan = remember(activeSnapshot, currentIntensity) {
                com.gogogo.appgo.domain.weather.HikingLayerAdvisor.recommend(
                    tempC = activeSnapshot.temperatureC,
                    feelsLikeC = activeSnapshot.feelsLikeC,
                    windMs = activeSnapshot.windSpeedMs ?: 0f,
                    precipMm = activeSnapshot.precipitationMm ?: 0f,
                    uvIndex = activeSnapshot.uvIndex,
                    intensity = currentIntensity,
                )
            }
            val sem = appSemanticColors()
            val (bandRes, bandFg, bandBg) = when (plan.band) {
                com.gogogo.appgo.domain.weather.LayerComfortBand.EXTREME_COLD ->
                    Triple(R.string.layer_band_extreme_cold, sem.danger, sem.dangerBg)
                com.gogogo.appgo.domain.weather.LayerComfortBand.COLD ->
                    Triple(R.string.layer_band_cold, sem.cool, sem.coolBg)
                com.gogogo.appgo.domain.weather.LayerComfortBand.COOL ->
                    Triple(R.string.layer_band_cool, sem.safe, sem.safeBg)
                com.gogogo.appgo.domain.weather.LayerComfortBand.MILD ->
                    Triple(R.string.layer_band_mild, sem.safe, sem.safeBg)
                com.gogogo.appgo.domain.weather.LayerComfortBand.WARM ->
                    Triple(R.string.layer_band_warm, sem.warn, sem.warnBg)
            }
            val baseRes = when (plan.base) {
                com.gogogo.appgo.domain.weather.BaseLayerKind.HEAVY_MERINO -> R.string.layer_base_heavy
                com.gogogo.appgo.domain.weather.BaseLayerKind.MIDWEIGHT_SYNTHETIC -> R.string.layer_base_mid
                com.gogogo.appgo.domain.weather.BaseLayerKind.LIGHT_WICKING_TEE -> R.string.layer_base_light
            }
            val midRes = when (plan.mid) {
                com.gogogo.appgo.domain.weather.MidLayerKind.DOWN_OR_THICK_INSULATION -> R.string.layer_mid_down
                com.gogogo.appgo.domain.weather.MidLayerKind.GRID_FLEECE -> R.string.layer_mid_fleece
                com.gogogo.appgo.domain.weather.MidLayerKind.LIGHT_PULLOVER_PACKED -> R.string.layer_mid_light
                com.gogogo.appgo.domain.weather.MidLayerKind.NONE_NEEDED -> R.string.layer_none
            }
            val shellRes = when (plan.shell) {
                com.gogogo.appgo.domain.weather.ShellLayerKind.WATERPROOF_HARDSHELL -> R.string.layer_shell_hard
                com.gogogo.appgo.domain.weather.ShellLayerKind.WIND_SHELL -> R.string.layer_shell_wind
                com.gogogo.appgo.domain.weather.ShellLayerKind.PACK_LIGHT_SHELL -> R.string.layer_shell_pack
                com.gogogo.appgo.domain.weather.ShellLayerKind.NONE_NEEDED -> R.string.layer_none
            }
            var layerExpanded by rememberSaveable { mutableStateOf(false) }
            val localCtx = androidx.compose.ui.platform.LocalContext.current
            CollapsibleSectionCard(
                title = stringResource(R.string.layer_title),
                subtitle = stringResource(
                    R.string.layer_subtitle,
                    stringResource(bandRes),
                    stringResource(baseRes),
                ),
                expanded = layerExpanded,
                onToggle = { layerExpanded = !layerExpanded },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            com.gogogo.appgo.domain.weather.HikeIntensity.EASY to R.string.layer_int_easy,
                            com.gogogo.appgo.domain.weather.HikeIntensity.MODERATE to R.string.layer_int_mod,
                            com.gogogo.appgo.domain.weather.HikeIntensity.STRENUOUS to R.string.layer_int_hard,
                        ).forEach { (item, labelRes) ->
                            val selected = currentIntensity == item
                            androidx.compose.material3.AssistChip(
                                onClick = { layerIntensity = item.name },
                                label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) },
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else androidx.compose.material3.AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = bandBg) {
                        Text(
                            stringResource(bandRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = bandFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_base), stringResource(baseRes))
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_mid), stringResource(midRes))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_shell), stringResource(shellRes))
                    val accText = if (plan.accessories.isEmpty()) {
                        stringResource(R.string.layer_none)
                    } else {
                        plan.accessories.joinToString(" · ") { acc ->
                            localCtx.getString(
                                when (acc) {
                                    com.gogogo.appgo.domain.weather.LayerAccessoryKind.BEANIE_GLOVES_BUFF -> R.string.layer_acc_winter
                                    com.gogogo.appgo.domain.weather.LayerAccessoryKind.LIGHT_GLOVES_BEANIE -> R.string.layer_acc_cold
                                    com.gogogo.appgo.domain.weather.LayerAccessoryKind.SUN_HAT_SPF_SHADES -> R.string.layer_acc_sun
                                    com.gogogo.appgo.domain.weather.LayerAccessoryKind.THERMOS_HOT_WATER -> R.string.layer_acc_thermos
                                    com.gogogo.appgo.domain.weather.LayerAccessoryKind.EXTRA_ELECTROLYTES -> R.string.layer_acc_water
                                }
                            )
                        }
                    }
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_acc), accText)
                }
                Text(
                    stringResource(
                        R.string.layer_note,
                        com.gogogo.appgo.ui.common.formatTemperature(plan.effectiveTempC, uiState.settings.unitSystem),
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
            } else stringResource(R.string.wx_tap_expand)
            CollapsibleSectionCard(
                title = stringResource(R.string.weather_forecast_7d_title, activeForecast.size),
                subtitle = summary,
                expanded = forecast7dExpanded,
                onToggle = { forecast7dExpanded = !forecast7dExpanded },
            ) {
                Text(
                    stringResource(
                        R.string.wx_7d_scale_hint,
                        activeForecast.size,
                        com.gogogo.appgo.ui.common.formatTemperature(globalMinT, uiState.settings.unitSystem, 0),
                        com.gogogo.appgo.ui.common.formatTemperature(globalMaxT, uiState.settings.unitSystem, 0),
                    ),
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
                    stringResource(R.string.wx_7d_tap_hint),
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
                            Text(stringResource(R.string.wx_refresh_all), style = MaterialTheme.typography.labelMedium)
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
                        subtitle = if (fav.isLoading) stringResource(R.string.wx_updating) else fav.subtitle.ifBlank { fav.snapshot.source },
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
                    stringResource(R.string.wx_offline_regions_header),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )

                if (uiState.regionWeathers.isEmpty()) {
                    Text(
                        stringResource(R.string.wx_offline_regions_empty),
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
                                reg.isLoading -> stringResource(R.string.wx_updating)
                                reg.snapshot.updateTimeMillis > 0L ->
                                    "${reg.snapshot.source} · ${formatDateTime(reg.snapshot.updateTimeMillis)}"
                                else -> stringResource(R.string.wx_waiting_network)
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
                    Text(stringResource(R.string.wx_search_other))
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

