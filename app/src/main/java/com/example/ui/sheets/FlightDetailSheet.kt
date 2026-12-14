package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.AircraftLookupService
import com.example.data.AirportDirectory
import com.example.data.BcbpParser
import com.example.data.FlightRecord
import com.example.ui.components.AirlineImageLoaderProvider
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.flights.AnimatedRouteArc
import com.example.ui.flights.CabinGlassPill
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlightDetailSheet(
    flight: FlightRecord,
    isRefreshingAircraft: Boolean,
    onRefreshAircraft: () -> Unit,
    onUpdateRegistration: (String) -> Unit,
    onViewBoardingPass: () -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val haptics = rememberHapticController()
    val imageLoader = remember(context) { AirlineImageLoaderProvider.get(context) }

    val withinPast7Days = remember(flight.isoDate) {
        AircraftLookupService.isWithinPast7Days(flight.isoDate)
    }

    var showRawPayload by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var editingRegistration by remember(flight.id) {
        mutableStateOf(flight.aircraftRegistration.isBlank() && !withinPast7Days)
    }
    var heroPhotoFailed by remember(flight.aircraftPhotoUrl) { mutableStateOf(false) }
    var draftRegistration by remember(flight.aircraftRegistration) {
        mutableStateOf(flight.aircraftRegistration)
    }

    val originCity = remember(flight.originAirport) {
        AirportDirectory.getCity(flight.originAirport)
    }
    val destCity = remember(flight.destinationAirport) {
        AirportDirectory.getCity(flight.destinationAirport)
    }
    val distanceKm = remember(flight.originAirport, flight.destinationAirport) {
        AirportDirectory.calculateDistanceKm(flight.originAirport, flight.destinationAirport)
    }
    val longDate = remember(flight.julianDay, flight.flightYear) {
        BcbpParser.formatLongDate(flight.julianDay, flight.flightYear)
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = { Text(stringResource(R.string.confirm_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.reject()
                        showDeleteConfirm = false
                        onDelete(flight.id)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm_delete),
                        color = palette.danger
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xF20B1220) else Color(0xF5F6FAFF),
        contentColor = palette.inkPrimary,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.divider)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AirlineLogoBadge(
                        airlineCode = flight.airlineCode,
                        size = 44.dp,
                        cornerRadius = 10.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = flight.airlineName,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = flight.displayFlightDesignator,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                GlassIconButton(
                    onClick = onDismiss,
                    contentDescription = "Close",
                    size = 42.dp,
                    modifier = Modifier.testTag("detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Real Aircraft Hero Photo Banner & Tail Metadata Card
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                cornerRadiusHint = 26.dp,
                elevated = true
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (flight.aircraftPhotoUrl.isNotBlank() && !heroPhotoFailed) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                                .background(Color(0xFF060C18)),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 460.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(1.52f)
                                    .background(Color(0xFF060C18)),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(flight.aircraftPhotoUrl)
                                        .size(1000, 660)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .crossfade(180)
                                        .build(),
                                    imageLoader = imageLoader,
                                    contentDescription = "Photo of aircraft ${flight.aircraftRegistration}",
                                    contentScale = ContentScale.Fit,
                                    onError = { heroPhotoFailed = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Dedicated caption bar cleanly underneath the plane (never blocks the fuselage!)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0C1628))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (flight.aircraftType.isNotBlank()) {
                                        Text(
                                            text = flight.aircraftType,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (flight.aircraftPhotographer.isNotBlank()) {
                                        val creditLine = if (flight.aircraftPhotoSource.contains("wikimedia", ignoreCase = true)) {
                                            "Photo © ${flight.aircraftPhotographer} · Wikimedia Commons"
                                        } else if (flight.aircraftPhotoSource.contains("planespotters", ignoreCase = true)) {
                                            "Photo © ${flight.aircraftPhotographer} · Planespotters.net"
                                        } else {
                                            "Photo © ${flight.aircraftPhotographer}"
                                        }
                                        Text(
                                            text = creditLine,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFB5C7E0),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (flight.aircraftRegistration.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFF14243D))
                                            .border(1.dp, Color(0x6666D9FF), CircleShape)
                                            .clickable {
                                                haptics.tick()
                                                editingRegistration = !editingRegistration
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = flight.aircraftRegistration,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFF66D9FF)
                                        )
                                    }
                                }
                            }
                        }
                    } else if (isRefreshingAircraft) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            palette.accentSoft,
                                            palette.fillSubtle
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Fetching tail registration & plane photo…",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.inkPrimary
                                )
                            }
                        }
                    }

                    // Aircraft metadata + In-App Refresh + Inline Editable Registration
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.tick()
                                        editingRegistration = !editingRegistration
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AirplanemodeActive,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "AIRCRAFT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.inkMuted
                                    )
                                    val titleLine = when {
                                        flight.aircraftType.isNotBlank() && flight.aircraftRegistration.isNotBlank() ->
                                            "${flight.aircraftRegistration} · ${flight.aircraftType}"
                                        flight.aircraftRegistration.isNotBlank() ->
                                            flight.aircraftRegistration
                                        flight.aircraftType.isNotBlank() ->
                                            flight.aircraftType
                                        isRefreshingAircraft ->
                                            "Looking up aircraft tail…"
                                        else ->
                                            "Tail registration not resolved"
                                    }
                                    Text(
                                        text = titleLine,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = if (flight.aircraftRegistration.isNotBlank()) MonoFontFamily else MaterialTheme.typography.titleSmall.fontFamily,
                                        color = palette.inkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (flight.aircraftOperator.isNotBlank()) {
                                        Text(
                                            text = flight.aircraftOperator,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            GlassIconButton(
                                onClick = { editingRegistration = !editingRegistration },
                                contentDescription = "Edit registration",
                                size = 40.dp,
                                modifier = Modifier.testTag("edit_registration_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit registration",
                                    tint = palette.inkSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Inline editable registration field for obscure/charter flights
                        AnimatedVisibility(visible = editingRegistration) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = draftRegistration,
                                    onValueChange = { draftRegistration = it.uppercase().take(10) },
                                    label = { Text("Tail Registration") },
                                    placeholder = { Text("VT-IZT, A6-EUX, N12345") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.divider,
                                        focusedContainerColor = palette.fillSubtle,
                                        unfocusedContainerColor = palette.fillSubtle
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("registration_text_input")
                                )
                                GlassIconButton(
                                    onClick = {
                                        haptics.confirm()
                                        editingRegistration = false
                                        onUpdateRegistration(draftRegistration)
                                    },
                                    contentDescription = "Save registration",
                                    size = 48.dp,
                                    elevated = true,
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .testTag("save_registration_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Save registration",
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (flight.aircraftRegistration.isBlank()) {
                            Text(
                                text = stringResource(
                                    if (withinPast7Days) R.string.notice_inapp_lookup_sources
                                    else R.string.notice_outside_7_days
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkMuted
                            )
                        }

                        // Keyless Background Aircraft Check (Flightradar24 for past 7 days / photo lookup for entered tail)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .clip(CircleShape)
                                .background(palette.fillSubtle)
                                .border(1.dp, palette.divider, CircleShape)
                                .clickable(enabled = !isRefreshingAircraft) {
                                    haptics.tap()
                                    if (!withinPast7Days && flight.aircraftRegistration.isBlank()) {
                                        editingRegistration = true
                                    } else {
                                        onRefreshAircraft()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("refresh_aircraft_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isRefreshingAircraft) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (!withinPast7Days && flight.aircraftRegistration.isBlank()) {
                                        Icons.Rounded.Edit
                                    } else {
                                        Icons.Rounded.Refresh
                                    },
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isRefreshingAircraft -> "Checking…"
                                    !withinPast7Days && flight.aircraftRegistration.isBlank() -> stringResource(R.string.action_enter_tail)
                                    else -> stringResource(R.string.action_refresh_aircraft)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Route & Details Glass Card
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                elevated = false
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(0.95f)) {
                            Text(
                                text = flight.originAirport,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 34.sp,
                                color = palette.inkPrimary
                            )
                            if (originCity != null) {
                                Text(
                                    text = originCity,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.1f)
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedRouteArc(
                                accentColor = palette.accent,
                                trackColor = palette.divider,
                                animate = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                            )
                            if (distanceKm != null) {
                                val mi = AirportDirectory.kmToMiles(distanceKm)
                                Text(
                                    text = "${AirportDirectory.formatNumber(distanceKm)} km · ${AirportDirectory.formatNumber(mi)} mi",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent,
                                    maxLines = 1
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(0.95f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = flight.destinationAirport,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 34.sp,
                                color = palette.inkPrimary
                            )
                            if (destCity != null) {
                                Text(
                                    text = destCity,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.divider)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DetailItem(
                            label = stringResource(R.string.label_date),
                            value = longDate,
                            modifier = Modifier.weight(1.3f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        CabinGlassPill(cabinLabel = flight.cabinLabel)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DetailItem(
                            label = stringResource(R.string.label_passenger),
                            value = flight.passengerName,
                            modifier = Modifier.weight(1.3f)
                        )
                        DetailItem(
                            label = stringResource(R.string.label_seat),
                            value = flight.seatNumber,
                            mono = true,
                            alignment = Alignment.End,
                            modifier = Modifier.weight(0.7f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DetailItem(
                            label = stringResource(R.string.label_pnr),
                            value = flight.pnrCode,
                            mono = true,
                            modifier = Modifier.weight(1f)
                        )
                        DetailItem(
                            label = stringResource(R.string.label_julian),
                            value = "%03d".format(flight.julianDay),
                            mono = true,
                            alignment = Alignment.End,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (flight.notes.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.divider)
                        )
                        DetailItem(
                            label = "NOTES",
                            value = flight.notes
                        )
                    }
                }
            }

            // Primary Action: Open Thermal Dot-Matrix Boarding Pass & PDF Exporter
            GlassPrimaryButton(
                text = stringResource(R.string.action_view_boarding_pass),
                onClick = onViewBoardingPass,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ConfirmationNumber,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_view_boarding_pass_button")
            )

            // Collapsible Raw IATA BCBP Payload
            if (flight.rawBcbp.isNotBlank()) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    subtle = true,
                    onClick = {
                        haptics.tick()
                        showRawPayload = !showRawPayload
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.label_raw_bcbp),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.inkSecondary
                            )
                            Icon(
                                imageVector = if (showRawPayload) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = palette.inkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        AnimatedVisibility(visible = showRawPayload) {
                            Text(
                                text = flight.rawBcbp,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkPrimary,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                    }
                }
            }

            // Remove Flight Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(palette.danger.copy(alpha = 0.12f))
                    .border(
                        width = 1.dp,
                        color = palette.danger.copy(alpha = 0.28f),
                        shape = CircleShape
                    )
                    .clickable {
                        haptics.tap()
                        showDeleteConfirm = true
                    }
                    .testTag("detail_delete_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = palette.danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_delete),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.danger
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = alignment
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkMuted
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = if (mono) MonoFontFamily else MaterialTheme.typography.titleMedium.fontFamily,
            color = palette.inkPrimary
        )
    }
}
