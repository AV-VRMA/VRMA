package com.example.ui.flights

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.example.data.FlightRecord
import com.example.ui.components.AirlineImageLoaderProvider
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.atan2

@Composable
fun FlightPassCard(
    flight: FlightRecord,
    cardIndex: Int = 0,
    isWideCard: Boolean = false,
    isExpanded: Boolean = false,
    isRefreshingAircraft: Boolean = false,
    onToggleExpand: () -> Unit,
    onOpenDetails: () -> Unit,
    onRefreshAircraft: () -> Unit,
    onUpdateRegistration: (String) -> Unit,
    onViewBoardingPass: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val imageLoader = remember(context) { AirlineImageLoaderProvider.get(context) }

    val originCity = remember(flight.originAirport) {
        AirportDirectory.getCity(flight.originAirport)
    }
    val destCity = remember(flight.destinationAirport) {
        AirportDirectory.getCity(flight.destinationAirport)
    }
    val distanceKm = remember(flight.originAirport, flight.destinationAirport) {
        AirportDirectory.calculateDistanceKm(flight.originAirport, flight.destinationAirport)
    }
    val withinPast7Days = remember(flight.isoDate) {
        AircraftLookupService.isWithinPast7Days(flight.isoDate)
    }

    var cardPhotoFailed by remember(flight.aircraftPhotoUrl) { mutableStateOf(false) }
    var editingRegInline by remember(flight.id) { mutableStateOf(false) }
    var draftReg by remember(flight.id, flight.aircraftRegistration) {
        mutableStateOf(flight.aircraftRegistration)
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
        label = "card_chevron_rotation"
    )

    val commitRegistration: () -> Unit = {
        val cleaned = draftReg.trim().uppercase()
        focusManager.clearFocus()
        editingRegInline = false
        if (cleaned != flight.aircraftRegistration.trim().uppercase()) {
            haptics.confirm()
            onUpdateRegistration(cleaned)
        } else {
            haptics.tick()
        }
    }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("flight_card_${flight.id}"),
        shape = RoundedCornerShape(26.dp),
        cornerRadiusHint = 26.dp,
        elevated = isExpanded,
        enable3DTilt = false,
        onClick = {
            haptics.tap()
            onToggleExpand()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Top bar: 44x44dp Bright Frosted Airline Logo + Official Airline Name + Designator + Cabin Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AirlineLogoBadge(
                    airlineCode = flight.airlineCode,
                    size = 44.dp,
                    cornerRadius = 10.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = flight.airlineName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${flight.displayFlightDesignator}  ·  ${flight.formattedDate}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily,
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                CabinGlassPill(cabinLabel = flight.cabinLabel)

                Spacer(modifier = Modifier.width(4.dp))

                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse flight" else "Expand flight",
                    tint = palette.inkMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hero route row: ORIGIN (City) ───╭✈╮ (Distance km)─── DESTINATION (City)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(0.95f)) {
                    Text(
                        text = flight.originAirport,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        lineHeight = 33.sp,
                        letterSpacing = 1.sp,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = originCity ?: flight.originAirport,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        animate = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                    )
                    if (distanceKm != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${AirportDirectory.formatNumber(distanceKm)} km",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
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
                        fontSize = 30.sp,
                        lineHeight = 33.sp,
                        letterSpacing = 1.sp,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = destCity ?: flight.destinationAirport,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Properly framed inset Aircraft Photo Showcase (zero BoxWithConstraints subcomposition!)
            if (flight.aircraftPhotoUrl.isNotBlank() && !cardPhotoFailed) {
                Spacer(modifier = Modifier.height(14.dp))
                FittedAircraftPhotoShowcase(
                    flight = flight,
                    isWideCard = isWideCard,
                    imageLoader = imageLoader,
                    onPhotoError = { cardPhotoFailed = true },
                    onEditTailClick = {
                        haptics.tick()
                        editingRegInline = true
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Rich aviation telemetry badges row: Seat Pill + PNR Tag + Aircraft Reg/Model Badge
            // Non-clickable pills use drawBehind (zero stencil-clip overhead during scrolling)
            val pillFill = palette.fillSubtle
            val pillBorder = palette.divider

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .drawBehind {
                            val r = 10.dp.toPx()
                            drawRoundRect(color = pillFill, cornerRadius = CornerRadius(r, r))
                            drawRoundRect(
                                color = pillBorder,
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventSeat,
                        contentDescription = "Seat",
                        tint = palette.accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = flight.seatNumber,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkPrimary,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier
                        .drawBehind {
                            val r = 10.dp.toPx()
                            drawRoundRect(color = pillFill, cornerRadius = CornerRadius(r, r))
                            drawRoundRect(
                                color = pillBorder,
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "PNR",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted,
                        maxLines = 1
                    )
                    Text(
                        text = flight.pnrCode,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkPrimary,
                        maxLines = 1
                    )
                }

                val aircraftBadgeText = when {
                    flight.aircraftRegistration.isNotBlank() && flight.aircraftType.isNotBlank() ->
                        "${flight.aircraftRegistration} · ${flight.aircraftType}"
                    flight.aircraftRegistration.isNotBlank() ->
                        flight.aircraftRegistration
                    flight.aircraftType.isNotBlank() ->
                        flight.aircraftType
                    isRefreshingAircraft ->
                        "Checking FR24…"
                    !withinPast7Days ->
                        "Manual tail"
                    else ->
                        "Add tail"
                }
                val hasReg = flight.aircraftRegistration.isNotBlank()
                val regFill = if (hasReg) palette.accentSoft else pillFill
                val regBorder = if (hasReg) palette.accent.copy(alpha = 0.30f) else pillBorder

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .drawBehind {
                            val r = 10.dp.toPx()
                            drawRoundRect(color = regFill, cornerRadius = CornerRadius(r, r))
                            drawRoundRect(
                                color = regBorder,
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        .clickable {
                            haptics.tick()
                            editingRegInline = !editingRegInline
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isRefreshingAircraft && !hasReg) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 1.6.dp,
                            modifier = Modifier.size(12.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AirplanemodeActive,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = aircraftBadgeText,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasReg) palette.accent else palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Boarding pass perforation hairline
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
            ) {
                drawLine(
                    color = palette.divider,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Passenger row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PASSENGER",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted
                )
                Text(
                    text = flight.passengerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            // Clear manual-entry prompt when flight is older than 7 days and tail isn't entered yet
            if (flight.aircraftRegistration.isBlank() && !withinPast7Days && !editingRegInline) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.notice_outside_7_days),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Tail Registration Action Row (full-width; mounts BasicTextField ONLY when editing)
            if (editingRegInline) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.fillSubtle)
                        .border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draftReg.isEmpty()) {
                            Text(
                                text = "Tail No. (VT-IZT, 9V-SGA…)",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = MonoFontFamily,
                                color = palette.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = draftReg,
                            onValueChange = { draftReg = it.uppercase().take(10) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = palette.inkPrimary
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { commitRegistration() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_reg_input_${flight.id}")
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent)
                            .clickable { commitRegistration() }
                            .testTag("card_save_reg_${flight.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Save tail registration",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.fillSubtle)
                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        .clickable {
                            haptics.tick()
                            editingRegInline = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("card_edit_reg_${flight.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (flight.aircraftRegistration.isNotBlank()) {
                            "Tail: ${flight.aircraftRegistration}"
                        } else {
                            stringResource(R.string.action_enter_tail)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = if (flight.aircraftRegistration.isNotBlank()) MonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Spring-animated Accordion Expanded Panel: Flightradar24 Check (within 7 days) + Full Details
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
                ) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f)
                ) + fadeOut(animationSpec = tween(130))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (withinPast7Days || flight.aircraftRegistration.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .background(palette.fillSubtle)
                                    .border(1.dp, palette.divider, CircleShape)
                                    .clickable(enabled = !isRefreshingAircraft) {
                                        haptics.tap()
                                        onRefreshAircraft()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("card_refresh_aircraft_${flight.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (isRefreshingAircraft) {
                                    CircularProgressIndicator(
                                        color = palette.accent,
                                        strokeWidth = 1.8.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isRefreshingAircraft) "Checking…" else stringResource(R.string.action_refresh_aircraft),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .background(palette.fillSubtle)
                                .border(1.dp, palette.divider, CircleShape)
                                .clickable {
                                    haptics.tap()
                                    onOpenDetails()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("card_open_details_${flight.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = palette.inkSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_flight_details),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // View Boarding Pass button directly on every logged flight card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft)
                    .border(1.dp, palette.accent.copy(alpha = 0.28f), CircleShape)
                    .clickable {
                        haptics.tap()
                        onViewBoardingPass()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("view_boarding_pass_${flight.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ConfirmationNumber,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_view_boarding_pass),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Adaptive, properly proportioned inset Aircraft Photo showcase frame with zero SubcomposeLayout
 * (`BoxWithConstraints` lifted to the root screen for lag-free LazyColumn scrolling):
 * - Wide / tablet cards (`isWideCard == true`): 2-column side-by-side layout with an exact 3:2
 *   (228x150dp) photo frame on the left (`ContentScale.Fit`) and tail/model/credit metadata on the right.
 * - Compact / phone cards (`isWideCard == false`): Inset 3:2 (`1.52f`) rounded photo frame with
 *   metadata neatly tucked below the photo so nothing covers the aircraft.
 */
@Composable
private fun FittedAircraftPhotoShowcase(
    flight: FlightRecord,
    isWideCard: Boolean,
    imageLoader: coil.ImageLoader,
    onPhotoError: () -> Unit,
    onEditTailClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val photoRequest = remember(flight.aircraftPhotoUrl, context) {
        ImageRequest.Builder(context)
            .data(flight.aircraftPhotoUrl)
            .size(840, 560)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A1322))
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
    ) {
        if (isWideCard) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(228.dp)
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF060C18)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = photoRequest,
                        imageLoader = imageLoader,
                        contentDescription = "Aircraft ${flight.aircraftRegistration.ifBlank { flight.aircraftType }}",
                        contentScale = ContentScale.Fit,
                        onError = { onPhotoError() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "OPERATING AIRCRAFT",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8EA4C8)
                    )
                    if (flight.aircraftRegistration.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF14243D))
                                .border(1.dp, Color(0x5566D9FF), CircleShape)
                                .clickable(onClick = onEditTailClick)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AirplanemodeActive,
                                contentDescription = null,
                                tint = Color(0xFF66D9FF),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = flight.aircraftRegistration,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                    if (flight.aircraftType.isNotBlank()) {
                        Text(
                            text = flight.aircraftType,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (flight.aircraftOperator.isNotBlank()) {
                        Text(
                            text = flight.aircraftOperator,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB3C5E0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (flight.aircraftPhotographer.isNotBlank()) {
                        Text(
                            text = "Photo © ${flight.aircraftPhotographer}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF7D93B5),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.52f)
                        .background(Color(0xFF060C18)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = photoRequest,
                        imageLoader = imageLoader,
                        contentDescription = "Aircraft ${flight.aircraftRegistration.ifBlank { flight.aircraftType }}",
                        contentScale = ContentScale.Fit,
                        onError = { onPhotoError() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Clean caption footer below image (never overlaps the aircraft!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D1729))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (flight.aircraftRegistration.isNotBlank()) {
                        Text(
                            text = flight.aircraftRegistration,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF66D9FF),
                            maxLines = 1,
                            modifier = Modifier.clickable(onClick = onEditTailClick)
                        )
                    }
                    if (flight.aircraftType.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = flight.aircraftType,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE0EBFA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Curved flight trajectory arc with luminous contrail and miniature aircraft silhouette:
 * - Inside scrolling LazyColumn cards (`animate = false`): 100% static GPU-cached via drawWithCache
 *   so scrolling stays locked at 60/120fps.
 * - Inside modal detail sheets (`animate = true`): Smoothly glides the miniature aircraft along
 *   the curved trajectory arc with a live contrail.
 */
@Composable
fun AnimatedRouteArc(
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    animate: Boolean = false
) {
    val planePath = remember {
        Path().apply {
            moveTo(7.5f, 0f)
            lineTo(2.0f, -1.5f)
            lineTo(-1.5f, -6.5f)
            lineTo(-3.2f, -6.0f)
            lineTo(-1.2f, -1.4f)
            lineTo(-5.2f, -1.1f)
            lineTo(-6.8f, -3.2f)
            lineTo(-7.8f, -2.8f)
            lineTo(-6.7f, 0f)
            lineTo(-7.8f, 2.8f)
            lineTo(-6.8f, 3.2f)
            lineTo(-5.2f, 1.1f)
            lineTo(-1.2f, 1.4f)
            lineTo(-3.2f, 6.0f)
            lineTo(-1.5f, 6.5f)
            lineTo(2.0f, 1.5f)
            close()
        }
    }

    if (animate) {
        val transition = rememberInfiniteTransition(label = "route_arc_glide")
        val progress by transition.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "plane_t"
        )
        val fullArc = remember { Path() }
        val trailPath = remember { Path() }

        Canvas(modifier = modifier) {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) return@Canvas

            val padX = 8.dp.toPx()
            val baseY = h * 0.78f
            val controlY = h * 0.06f

            val p0 = Offset(padX, baseY)
            val p1 = Offset(w * 0.5f, controlY)
            val p2 = Offset(w - padX, baseY)

            fullArc.reset()
            fullArc.moveTo(p0.x, p0.y)
            fullArc.quadraticTo(p1.x, p1.y, p2.x, p2.y)

            val t = progress
            val oneMinusT = 1f - t
            val planeX = oneMinusT * oneMinusT * p0.x + 2f * oneMinusT * t * p1.x + t * t * p2.x
            val planeY = oneMinusT * oneMinusT * p0.y + 2f * oneMinusT * t * p1.y + t * t * p2.y

            val dx = 2f * oneMinusT * (p1.x - p0.x) + 2f * t * (p2.x - p1.x)
            val dy = 2f * oneMinusT * (p1.y - p0.y) + 2f * t * (p2.y - p1.y)
            val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

            trailPath.reset()
            val steps = 12
            for (s in 0..steps) {
                val u = t * (s.toFloat() / steps)
                val om = 1f - u
                val tx = om * om * p0.x + 2f * om * u * p1.x + u * u * p2.x
                val ty = om * om * p0.y + 2f * om * u * p1.y + u * u * p2.y
                if (s == 0) trailPath.moveTo(tx, ty) else trailPath.lineTo(tx, ty)
            }

            drawPath(
                path = fullArc,
                color = trackColor,
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            )
            drawPath(
                path = trailPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.88f)),
                    startX = p0.x,
                    endX = planeX.coerceAtLeast(p0.x + 1f)
                ),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val dotOuter = 3.8.dp.toPx()
            val dotInner = 2.dp.toPx()
            drawCircle(color = accentColor.copy(alpha = 0.25f), radius = dotOuter, center = p0)
            drawCircle(color = accentColor, radius = dotInner, center = p0)
            drawCircle(color = accentColor.copy(alpha = 0.25f), radius = dotOuter, center = p2)
            drawCircle(color = accentColor, radius = dotInner, center = p2)

            val glowRadius = 10.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(planeX, planeY),
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = Offset(planeX, planeY)
            )
            val planeScale = density * 1.05f
            translate(left = planeX, top = planeY) {
                rotate(degrees = angleDeg, pivot = Offset.Zero) {
                    scale(scaleX = planeScale, scaleY = planeScale, pivot = Offset.Zero) {
                        drawPath(path = planePath, color = accentColor)
                    }
                }
            }
        }
    } else {
        Box(
            modifier = modifier.drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 4f || h <= 4f) {
                    return@drawWithCache onDrawBehind {}
                }

                val padX = 8.dp.toPx()
                val baseY = h * 0.78f
                val controlY = h * 0.06f

                val p0 = Offset(padX, baseY)
                val p1 = Offset(w * 0.5f, controlY)
                val p2 = Offset(w - padX, baseY)

                val fullArc = Path().apply {
                    moveTo(p0.x, p0.y)
                    quadraticTo(p1.x, p1.y, p2.x, p2.y)
                }

                val t = 0.56f
                val oneMinusT = 1f - t
                val planeX = oneMinusT * oneMinusT * p0.x + 2f * oneMinusT * t * p1.x + t * t * p2.x
                val planeY = oneMinusT * oneMinusT * p0.y + 2f * oneMinusT * t * p1.y + t * t * p2.y

                val dx = 2f * oneMinusT * (p1.x - p0.x) + 2f * t * (p2.x - p1.x)
                val dy = 2f * oneMinusT * (p1.y - p0.y) + 2f * t * (p2.y - p1.y)
                val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

                val trailPath = Path().apply {
                    val steps = 10
                    for (s in 0..steps) {
                        val u = t * (s.toFloat() / steps)
                        val om = 1f - u
                        val tx = om * om * p0.x + 2f * om * u * p1.x + u * u * p2.x
                        val ty = om * om * p0.y + 2f * om * u * p1.y + u * u * p2.y
                        if (s == 0) moveTo(tx, ty) else lineTo(tx, ty)
                    }
                }

                val dashStroke = Stroke(
                    width = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                val trailStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                val trailBrush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.85f)),
                    startX = p0.x,
                    endX = planeX
                )
                val glowRadius = 9.dp.toPx()
                val glowBrush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(planeX, planeY),
                    radius = glowRadius
                )
                val dotOuter = 3.8.dp.toPx()
                val dotInner = 2.dp.toPx()
                val planeScale = density * 1.02f

                onDrawBehind {
                    drawPath(path = fullArc, color = trackColor, style = dashStroke)
                    drawPath(path = trailPath, brush = trailBrush, style = trailStroke)
                    drawCircle(color = accentColor.copy(alpha = 0.25f), radius = dotOuter, center = p0)
                    drawCircle(color = accentColor, radius = dotInner, center = p0)
                    drawCircle(color = accentColor.copy(alpha = 0.25f), radius = dotOuter, center = p2)
                    drawCircle(color = accentColor, radius = dotInner, center = p2)
                    drawCircle(brush = glowBrush, radius = glowRadius, center = Offset(planeX, planeY))
                    translate(left = planeX, top = planeY) {
                        rotate(degrees = angleDeg, pivot = Offset.Zero) {
                            scale(scaleX = planeScale, scaleY = planeScale, pivot = Offset.Zero) {
                                drawPath(path = planePath, color = accentColor)
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun CabinGlassPill(
    cabinLabel: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val isPremium = cabinLabel.equals("First", ignoreCase = true) ||
        cabinLabel.equals("Business", ignoreCase = true)
    val fill = if (isPremium) palette.accentSoft else palette.fillSubtle
    val border = if (isPremium) palette.accent.copy(alpha = 0.28f) else palette.divider

    Box(
        modifier = modifier
            .drawBehind {
                val r = size.height * 0.5f
                drawRoundRect(color = fill, cornerRadius = CornerRadius(r, r))
                drawRoundRect(
                    color = border,
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = cabinLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (isPremium) palette.accent else palette.inkSecondary,
            maxLines = 1
        )
    }
}
