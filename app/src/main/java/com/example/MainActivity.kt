package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AeroLogDatabase
import com.example.data.AirlineDirectory
import com.example.data.AirportDirectory
import com.example.data.FlightRepository
import com.example.ui.AeroLogViewModel
import com.example.ui.components.AeroTab
import com.example.ui.components.AtmosphericBackdrop
import com.example.ui.components.FloatingGlassDock
import com.example.ui.components.GlassSurface
import com.example.ui.components.ParallaxTiltProvider
import com.example.ui.flights.FlightLogScreen
import com.example.ui.pass.BoardingPassPreviewSheet
import com.example.ui.scanner.ScannerScreen
import com.example.ui.sheets.BackupTransferSheet
import com.example.ui.sheets.FlightDetailSheet
import com.example.ui.sheets.ManualEntrySheet
import com.example.ui.sheets.ReviewFlightSheet
import com.example.ui.theme.AeroLogTheme
import com.example.ui.theme.LocalGlassPalette
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Preload complete offline global IATA airline & airport databases
        AirlineDirectory.init(applicationContext)
        AirportDirectory.init(applicationContext)

        val database = AeroLogDatabase.getInstance(applicationContext)
        val repository = FlightRepository(database.flightDao())
        val viewModelFactory = AeroLogViewModel.Factory(repository)

        setContent {
            // Default to immersive atmospheric dark mesh backdrop; user can toggle light/dark anytime
            var isDark by rememberSaveable { mutableStateOf(true) }

            val viewModel: AeroLogViewModel = viewModel(factory = viewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val useDarkStatusIcons = !isDark && uiState.activeTab == AeroTab.FLIGHTS
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkStatusIcons) {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    } else {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            AeroLogTheme(darkTheme = isDark) {
                ParallaxTiltProvider {
                    AeroLogAppShell(
                        viewModel = viewModel,
                        isDarkTheme = isDark,
                        onToggleTheme = { isDark = !isDark }
                    )
                }
            }
        }
    }
}

@Composable
private fun AeroLogAppShell(
    viewModel: AeroLogViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalGlassPalette.current

    BackHandler(enabled = uiState.activeTab != AeroTab.FLIGHTS) {
        viewModel.selectTab(AeroTab.FLIGHTS)
    }

    LaunchedEffect(uiState.bannerMessage) {
        if (uiState.bannerMessage != null) {
            delay(3400)
            viewModel.clearBanner()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AtmosphericBackdrop()

        AnimatedContent(
            targetState = uiState.activeTab,
            transitionSpec = {
                (fadeIn(animationSpec = tween(220)) +
                    scaleIn(
                        initialScale = 0.972f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                    )) togetherWith (fadeOut(animationSpec = tween(160)) +
                    scaleOut(targetScale = 0.985f, animationSpec = tween(160)))
            },
            label = "main_tab_transition",
            modifier = Modifier.fillMaxSize()
        ) { tab ->
            when (tab) {
                AeroTab.FLIGHTS -> {
                    FlightLogScreen(
                        uiState = uiState,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onOpenBackupTransfer = { viewModel.openBackupSheet() },
                        onOpenScanner = { viewModel.selectTab(AeroTab.SCAN) },
                        onSelectFlight = { viewModel.selectFlight(it) },
                        onRefreshAircraft = { viewModel.refreshAircraftForFlight(it) },
                        onUpdateRegistration = { flight, reg ->
                            viewModel.updateRegistrationAndLookup(flight, reg)
                        },
                        onViewBoardingPass = { viewModel.openBoardingPassPreview(it) },
                        onSelectYearFilter = { viewModel.selectYearFilter(it) },
                        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                        onPdf417Imported = { raw -> viewModel.onRawBcbpDetected(raw) },
                        onImportError = { msg -> viewModel.showErrorMessage(msg) }
                    )
                }

                AeroTab.SCAN -> {
                    ScannerScreen(
                        isScannerPaused = uiState.pendingReview != null ||
                            uiState.showManualEntrySheet ||
                            uiState.showBackupSheet,
                        onPdf417Scanned = { raw -> viewModel.onRawBcbpDetected(raw) },
                        onScanError = { msg -> viewModel.showErrorMessage(msg) },
                        onOpenManualEntry = { viewModel.openManualEntry() }
                    )
                }
            }
        }

        // Floating Translucent Capsule Dock
        FloatingGlassDock(
            selectedTab = uiState.activeTab,
            onSelectTab = { viewModel.selectTab(it) },
            onQuickAddClick = { viewModel.openManualEntry() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 460.dp)
        )

        // Floating Translucent Feedback Pill
        AnimatedVisibility(
            visible = uiState.bannerMessage != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp)
        ) {
            uiState.bannerMessage?.let { message ->
                GlassSurface(
                    modifier = Modifier.widthIn(max = 460.dp),
                    shape = CircleShape,
                    elevated = true,
                    contentAlignment = Alignment.Center,
                    onClick = { viewModel.clearBanner() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.isBannerError) {
                                Icons.Rounded.ErrorOutline
                            } else {
                                Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (uiState.isBannerError) palette.danger else palette.success,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.inkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Pre-save Boarding Pass Review & Year Picker Sheet
        uiState.pendingReview?.let { review ->
            ReviewFlightSheet(
                review = review,
                onSelectYear = { viewModel.updatePendingYear(it) },
                onNotesChange = { viewModel.updatePendingNotes(it) },
                onConfirmSave = { viewModel.confirmSavePendingFlight() },
                onDismiss = { viewModel.dismissPendingReview() }
            )
        }

        // Logged Flight Detail Sheet (with Real Aircraft Photo, Tail Lookup, JetPhotos & Boarding Pass)
        uiState.selectedFlight?.let { flight ->
            FlightDetailSheet(
                flight = flight,
                isRefreshingAircraft = flight.id in uiState.refreshingAircraftIds,
                onRefreshAircraft = { viewModel.refreshAircraftForFlight(flight) },
                onUpdateRegistration = { reg -> viewModel.updateRegistrationAndLookup(flight, reg) },
                onViewBoardingPass = { viewModel.openBoardingPassPreview(flight) },
                onDelete = { viewModel.deleteFlight(it) },
                onDismiss = { viewModel.selectFlight(null) }
            )
        }

        // Authentic Thermal Dot-Matrix Boarding Pass Preview & PDF Downloader
        uiState.boardingPassPreviewFlight?.let { flight ->
            BoardingPassPreviewSheet(
                flight = flight,
                onExportStatus = { msg, isErr -> viewModel.showBanner(msg, isErr) },
                onDismiss = { viewModel.dismissBoardingPassPreview() }
            )
        }

        // Cross-Device Transfer & Backup (.json) Sheet
        if (uiState.showBackupSheet) {
            BackupTransferSheet(
                flights = uiState.allFlights,
                onImportJsonText = { json -> viewModel.importBackupJson(json) },
                onExportStatus = { msg, isErr -> viewModel.showBanner(msg, isErr) },
                onDismiss = { viewModel.dismissBackupSheet() }
            )
        }

        // Manual Entry / Raw BCBP Paste Sheet
        if (uiState.showManualEntrySheet) {
            ManualEntrySheet(
                onDecodeBcbp = { raw -> viewModel.onRawBcbpDetected(raw) },
                onSaveManualFlight = { origin, dest, airline, num, pax, pnr, cabin, seat, month, day, year, notes ->
                    viewModel.saveManualFlight(
                        originAirport = origin,
                        destinationAirport = dest,
                        airlineCode = airline,
                        flightNumber = num,
                        passengerName = pax,
                        pnrCode = pnr,
                        cabinCode = cabin,
                        seatNumber = seat,
                        month = month,
                        day = day,
                        year = year,
                        notes = notes
                    )
                },
                onDismiss = { viewModel.dismissManualEntry() }
            )
        }
    }
}
