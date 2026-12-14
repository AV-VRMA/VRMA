package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AirlineDirectory
import com.example.data.BcbpParser
import com.example.ui.PendingFlightReview
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.flights.CabinGlassPill
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewFlightSheet(
    review: PendingFlightReview,
    onSelectYear: (Int) -> Unit,
    onNotesChange: (String) -> Unit,
    onConfirmSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()
    val pass = review.pass

    val currentYear = remember { BcbpParser.currentYear() }
    val yearOptions = remember(currentYear) { ((currentYear - 8)..(currentYear + 2)).toList() }
    val yearListState = rememberLazyListState()

    LaunchedEffect(Unit) {
        val idx = yearOptions.indexOf(review.selectedYear).coerceAtLeast(0)
        yearListState.scrollToItem((idx - 2).coerceAtLeast(0))
    }

    val resolvedDate = remember(pass.julianDay, review.selectedYear) {
        BcbpParser.formatLongDate(pass.julianDay, review.selectedYear)
    }
    val airlineName = remember(pass.airlineCode) {
        AirlineDirectory.getAirlineName(pass.airlineCode)
    }
    val originCity = remember(pass.originAirport) {
        AirlineDirectory.getAirportCity(pass.originAirport)
    }
    val destCity = remember(pass.destinationAirport) {
        AirlineDirectory.getAirportCity(pass.destinationAirport)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xF00D1626) else Color(0xF5F6FAFF),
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet Title Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.review_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = "Decoded PDF417 boarding pass",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                GlassIconButton(
                    onClick = onDismiss,
                    contentDescription = stringResource(R.string.action_discard),
                    size = 42.dp,
                    modifier = Modifier.testTag("review_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_discard),
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Decoded Boarding Pass Summary Glass Card
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevated = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirlineLogoBadge(
                            airlineCode = pass.airlineCode,
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = airlineName,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pass.airlineCode} ${pass.flightNumber}".trim(),
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CabinGlassPill(cabinLabel = pass.cabinLabel)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pass.originAirport,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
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

                        Icon(
                            imageVector = Icons.Rounded.Flight,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier
                                .padding(top = 8.dp, start = 8.dp, end = 8.dp)
                                .size(22.dp)
                                .rotate(90f)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = pass.destinationAirport,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReviewField(
                            label = stringResource(R.string.label_passenger),
                            value = pass.passengerName,
                            modifier = Modifier.weight(1.4f)
                        )
                        ReviewField(
                            label = stringResource(R.string.label_seat),
                            value = pass.seatNumber,
                            mono = true,
                            alignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(0.7f)
                        )
                        ReviewField(
                            label = stringResource(R.string.label_pnr),
                            value = pass.pnrCode,
                            mono = true,
                            alignment = Alignment.End,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }

            // Interactive Year Picker for Julian Day Conversion
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                subtle = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.review_select_year),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = "Day %03d".format(pass.julianDay),
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Text(
                        text = resolvedDate,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    LazyRow(
                        state = yearListState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(yearOptions) { year ->
                            val selected = year == review.selectedYear
                            Box(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) palette.accent else palette.fill
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) {
                                            Color.White.copy(alpha = 0.5f)
                                        } else {
                                            palette.rimTop
                                        },
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        haptics.tick()
                                        onSelectYear(year)
                                    }
                                    .padding(horizontal = 18.dp)
                                    .testTag("review_year_$year"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = year.toString(),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else palette.inkPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Optional Notes
            OutlinedTextField(
                value = review.notes,
                onValueChange = onNotesChange,
                label = { Text(stringResource(R.string.review_notes_label)) },
                placeholder = { Text(stringResource(R.string.review_notes_placeholder)) },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.divider,
                    focusedContainerColor = palette.fillSubtle,
                    unfocusedContainerColor = palette.fillSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("review_notes_input")
            )

            // Primary Save Action
            GlassPrimaryButton(
                text = stringResource(R.string.action_log_flight),
                onClick = {
                    haptics.confirm()
                    onConfirmSave()
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("review_save_flight_button")
            )
        }
    }
}

@Composable
private fun ReviewField(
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
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = if (mono) MonoFontFamily else MaterialTheme.typography.titleSmall.fontFamily,
            fontWeight = FontWeight.SemiBold,
            color = palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
