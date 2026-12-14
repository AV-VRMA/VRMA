package com.example.ui.flights

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AirportDirectory
import com.example.data.FlightRecord
import com.example.ui.AeroLogUiState
import com.example.ui.FlightStats
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.scanner.Pdf417ImageDecoder
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily

@Composable
fun FlightLogScreen(
    uiState: AeroLogUiState,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenBackupTransfer: () -> Unit,
    onOpenScanner: () -> Unit,
    onSelectFlight: (FlightRecord) -> Unit,
    onRefreshAircraft: (FlightRecord) -> Unit,
    onUpdateRegistration: (FlightRecord, String) -> Unit,
    onViewBoardingPass: (FlightRecord) -> Unit,
    onSelectYearFilter: (Int?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPdf417Imported: (String) -> Boolean,
    onImportError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val haptics = rememberHapticController()
    val noBarcodeMsg = stringResource(R.string.error_no_pdf417_in_image)
    val imageReadErrMsg = stringResource(R.string.error_image_read)
    var expandedFlightId by rememberSaveable { mutableStateOf<Long?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            Pdf417ImageDecoder.decodeFromUri(
                context = context,
                uri = uri,
                onFound = { raw ->
                    val ok = onPdf417Imported(raw)
                    if (ok) haptics.confirm() else haptics.reject()
                },
                onNotFound = {
                    haptics.reject()
                    onImportError(noBarcodeMsg)
                },
                onError = {
                    haptics.reject()
                    onImportError(imageReadErrMsg)
                }
            )
        }
    }

    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWideCard = maxWidth >= 460.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = 128.dp + navBarBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimal editorial header with Transfer & Backup, Import Photo, and Theme toggle
            item(key = "header", contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = if (uiState.stats.totalFlights == 0) {
                            stringResource(R.string.header_subtitle_empty)
                        } else if (uiState.stats.totalDistanceKm > 0) {
                            "${uiState.stats.totalFlights} flights · ${AirportDirectory.formatNumber(uiState.stats.totalDistanceKm)} km logged"
                        } else {
                            "${uiState.stats.totalFlights} flights · ${uiState.stats.uniqueAirports} airports"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            onClick = onOpenBackupTransfer,
                            contentDescription = stringResource(R.string.action_transfer_backup),
                            size = 44.dp,
                            modifier = Modifier.testTag("header_transfer_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = stringResource(R.string.action_transfer_backup),
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        GlassIconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            contentDescription = stringResource(R.string.action_import_photo),
                            size = 44.dp,
                            modifier = Modifier.testTag("home_import_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.action_import_photo),
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        GlassIconButton(
                            onClick = onToggleTheme,
                            contentDescription = stringResource(R.string.action_toggle_theme),
                            size = 44.dp,
                            modifier = Modifier.testTag("theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.action_toggle_theme),
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.allFlights.isEmpty()) {
                item(key = "empty_state") {
                    EmptyFlightsGlassCard(
                        onScanClick = onOpenScanner,
                        onImportClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRestoreBackupClick = onOpenBackupTransfer
                    )
                }
            } else {
                // Rich Aviation Stats Dashboard Glass Card (2x2 telemetry tiles)
                item(key = "stats_dashboard", contentType = "stats_dashboard") {
                    AviationStatsDashboardCard(
                        stats = uiState.stats,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("aviation_stats_dashboard")
                    )
                }

                // Frosted search capsule
                item(key = "search_bar", contentType = "search_bar") {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = CircleShape,
                        subtle = true
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = palette.inkMuted,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = palette.inkPrimary
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("flight_search_input")
                                )
                            }
                            AnimatedVisibility(
                                visible = uiState.searchQuery.isNotEmpty(),
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.tick()
                                            onSearchQueryChange("")
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = palette.inkSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Year filter pills
                if (uiState.availableYears.size > 1) {
                    item(key = "year_filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YearFilterPill(
                                label = stringResource(R.string.filter_all_years),
                                selected = uiState.selectedYearFilter == null,
                                onClick = {
                                    haptics.tick()
                                    onSelectYearFilter(null)
                                }
                            )
                            uiState.availableYears.forEach { year ->
                                YearFilterPill(
                                    label = year.toString(),
                                    selected = uiState.selectedYearFilter == year,
                                    onClick = {
                                        haptics.tick()
                                        onSelectYearFilter(year)
                                    }
                                )
                            }
                        }
                    }
                }

                if (uiState.filteredFlights.isEmpty()) {
                    item(key = "no_matches") {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            subtle = true
                        ) {
                            Text(
                                text = "No matching flights found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.inkSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = uiState.filteredFlights,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "flight_card" }
                    ) { index, flight ->
                        val isExpanded = expandedFlightId == flight.id
                        FlightPassCard(
                            flight = flight,
                            cardIndex = index,
                            isWideCard = isWideCard,
                            isExpanded = isExpanded,
                            isRefreshingAircraft = flight.id in uiState.refreshingAircraftIds,
                            onToggleExpand = {
                                expandedFlightId = if (isExpanded) null else flight.id
                            },
                            onOpenDetails = { onSelectFlight(flight) },
                            onRefreshAircraft = { onRefreshAircraft(flight) },
                            onUpdateRegistration = { reg -> onUpdateRegistration(flight, reg) },
                            onViewBoardingPass = { onViewBoardingPass(flight) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFlightsGlassCard(
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    onRestoreBackupClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(32.dp),
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_flights_1797005874518),
                contentDescription = "Minimal crystal aircraft illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.dp,
                        color = palette.rimTop.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(22.dp)
                    )
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.inkPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.empty_description),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.inkSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            GlassPrimaryButton(
                text = stringResource(R.string.action_scan_boarding_pass),
                onClick = onScanClick,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_scan_cta")
            )

            Spacer(modifier = Modifier.height(10.dp))

            GlassSurface(
                shape = CircleShape,
                subtle = true,
                onClick = {
                    haptics.tap()
                    onImportClick()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_import_cta")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_import_photo),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.inkPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            GlassSurface(
                shape = CircleShape,
                subtle = true,
                onClick = {
                    haptics.tap()
                    onRestoreBackupClick()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_restore_backup_cta")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_import_backup),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AviationStatsDashboardCard(
    stats: FlightStats,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val kmFormatted = AirportDirectory.formatNumber(stats.totalDistanceKm)
    val miFormatted = AirportDirectory.formatNumber(stats.totalDistanceMiles)

    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        cornerRadiusHint = 26.dp,
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardMetricTile(
                    icon = Icons.Rounded.FlightTakeoff,
                    label = stringResource(R.string.stat_flights),
                    primaryValue = stats.totalFlights.toString(),
                    secondaryValue = "${stats.uniqueAirlines} ${if (stats.uniqueAirlines == 1) "airline" else "airlines"}",
                    modifier = Modifier.weight(1f)
                )
                DashboardMetricTile(
                    icon = Icons.Rounded.Public,
                    label = stringResource(R.string.stat_distance),
                    primaryValue = "$kmFormatted km",
                    secondaryValue = "$miFormatted mi",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardMetricTile(
                    icon = Icons.Rounded.Place,
                    label = stringResource(R.string.stat_airports),
                    primaryValue = stats.uniqueAirports.toString(),
                    secondaryValue = if (stats.uniqueAirports == 1) "airport hub" else "airport hubs",
                    modifier = Modifier.weight(1f)
                )

                // Top Airline tile with bright frosted logo badge
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.fillSubtle)
                        .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stat_top_airline).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (stats.topAirlineCode.isNotBlank()) {
                            AirlineLogoBadge(
                                airlineCode = stats.topAirlineCode,
                                size = 30.dp,
                                cornerRadius = 8.dp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stats.topAirlineName.ifBlank { "—" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (stats.topAirlineCount > 0) {
                                    "${stats.topAirlineCount} ${if (stats.topAirlineCount == 1) "flight" else "flights"}"
                                } else {
                                    "No logs yet"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = palette.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricTile(
    icon: ImageVector,
    label: String,
    primaryValue: String,
    secondaryValue: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.fillSubtle)
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = primaryValue,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = secondaryValue,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = palette.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun YearFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(
                if (selected) palette.accent else palette.fill
            )
            .border(
                width = 1.dp,
                color = if (selected) Color.White.copy(alpha = 0.45f) else palette.rimTop,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = if (label.all { it.isDigit() }) MonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else palette.inkSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

