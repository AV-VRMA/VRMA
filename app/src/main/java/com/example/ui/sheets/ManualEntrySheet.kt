package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCode2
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AirlineDirectory
import com.example.data.BcbpParser
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily
import java.util.Calendar

private enum class EntryMode {
    DECODE_BCBP,
    MANUAL_FORM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntrySheet(
    onDecodeBcbp: (String) -> Boolean,
    onSaveManualFlight: (
        origin: String,
        destination: String,
        airlineCode: String,
        flightNumber: String,
        passengerName: String,
        pnrCode: String,
        cabinCode: String,
        seatNumber: String,
        month: Int,
        day: Int,
        year: Int,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalGlassPalette.current
    val haptics = rememberHapticController()

    var mode by remember { mutableStateOf(EntryMode.DECODE_BCBP) }
    var rawBcbpText by remember { mutableStateOf("") }

    val cal = remember { Calendar.getInstance() }
    var origin by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var airlineCode by remember { mutableStateOf("") }
    var flightNumber by remember { mutableStateOf("") }
    var passengerName by remember { mutableStateOf("") }
    var pnrCode by remember { mutableStateOf("") }
    var seatNumber by remember { mutableStateOf("") }
    var cabinCode by remember { mutableStateOf("Y") }
    var monthText by remember { mutableStateOf((cal.get(Calendar.MONTH) + 1).toString()) }
    var dayText by remember { mutableStateOf(cal.get(Calendar.DAY_OF_MONTH).toString()) }
    var yearValue by remember { mutableIntStateOf(BcbpParser.currentYear()) }
    var notes by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedContainerColor = palette.fillSubtle,
        unfocusedContainerColor = palette.fillSubtle
    )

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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.manual_sheet_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                GlassIconButton(
                    onClick = onDismiss,
                    contentDescription = "Close",
                    size = 42.dp
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Glass Segmented Control
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                subtle = true,
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedModeButton(
                        title = stringResource(R.string.manual_tab_bcbp),
                        selected = mode == EntryMode.DECODE_BCBP,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("manual_mode_bcbp"),
                        onClick = {
                            haptics.tick()
                            mode = EntryMode.DECODE_BCBP
                        }
                    )
                    SegmentedModeButton(
                        title = stringResource(R.string.manual_tab_form),
                        selected = mode == EntryMode.MANUAL_FORM,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("manual_mode_form"),
                        onClick = {
                            haptics.tick()
                            mode = EntryMode.MANUAL_FORM
                        }
                    )
                }
            }

            if (mode == EntryMode.DECODE_BCBP) {
                Text(
                    text = "Paste a raw IATA PDF417 boarding pass string to parse passenger, PNR, route, airline, flight number, Julian date, cabin, and seat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )

                OutlinedTextField(
                    value = rawBcbpText,
                    onValueChange = { rawBcbpText = it },
                    label = { Text("IATA BCBP String") },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.bcbp_paste_hint),
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = MonoFontFamily
                    ),
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(20.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bcbp_raw_input")
                )

                GlassPrimaryButton(
                    text = stringResource(R.string.action_decode_pass),
                    enabled = rawBcbpText.trim().length >= 48,
                    onClick = {
                        val ok = onDecodeBcbp(rawBcbpText)
                        if (ok) haptics.confirm() else haptics.reject()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bcbp_decode_submit_button")
                )
            } else {
                // Live airline preview header
                val previewCode = airlineCode.trim().uppercase()
                if (previewCode.length >= 2) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        subtle = true
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AirlineLogoBadge(
                                airlineCode = previewCode,
                                size = 44.dp,
                                cornerRadius = 10.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AirlineDirectory.getAirlineName(previewCode),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "IATA $previewCode",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = origin,
                        onValueChange = { origin = it.uppercase().take(3) },
                        label = { Text("Origin (IATA)") },
                        placeholder = { Text("DEL") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_origin_input")
                    )
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it.uppercase().take(3) },
                        label = { Text("Dest (IATA)") },
                        placeholder = { Text("DXB") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_dest_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = airlineCode,
                        onValueChange = { airlineCode = it.uppercase().take(3) },
                        label = { Text("Airline (IATA)") },
                        placeholder = { Text("6E") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("manual_airline_input")
                    )
                    OutlinedTextField(
                        value = flightNumber,
                        onValueChange = { flightNumber = it.take(5) },
                        label = { Text("Flight No.") },
                        placeholder = { Text("214") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("manual_flight_num_input")
                    )
                }

                OutlinedTextField(
                    value = passengerName,
                    onValueChange = { passengerName = it },
                    label = { Text("Passenger Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = pnrCode,
                        onValueChange = { pnrCode = it.uppercase().take(7) },
                        label = { Text("PNR") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seatNumber,
                        onValueChange = { seatNumber = it.uppercase().take(4) },
                        label = { Text("Seat") },
                        placeholder = { Text("14A") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Cabin Class Selector Pills (F / C / W / Y)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Y" to "Econ", "W" to "Prem", "C" to "Biz", "F" to "First").forEach { (code, label) ->
                        val selected = cabinCode == code
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) palette.accent else palette.fill)
                                .border(
                                    1.dp,
                                    if (selected) Color.White.copy(alpha = 0.45f) else palette.divider,
                                    CircleShape
                                )
                                .clickable {
                                    haptics.tick()
                                    cabinCode = code
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else palette.inkPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Date Inputs (Month / Day / Year)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = monthText,
                        onValueChange = { monthText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Month", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Day", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = yearValue.toString(),
                        onValueChange = { txt ->
                            txt.filter { c -> c.isDigit() }.take(4).toIntOrNull()?.let { yearValue = it }
                        },
                        label = { Text("Year", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.review_notes_label)) },
                    singleLine = false,
                    maxLines = 2,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                val canSaveManual = origin.trim().length == 3 &&
                    destination.trim().length == 3 &&
                    airlineCode.trim().length >= 2

                GlassPrimaryButton(
                    text = stringResource(R.string.action_log_flight),
                    enabled = canSaveManual,
                    onClick = {
                        haptics.confirm()
                        onSaveManualFlight(
                            origin,
                            destination,
                            airlineCode,
                            flightNumber,
                            passengerName,
                            pnrCode,
                            cabinCode,
                            seatNumber,
                            (monthText.toIntOrNull() ?: 1).coerceIn(1, 12),
                            (dayText.toIntOrNull() ?: 1).coerceIn(1, 31),
                            yearValue.coerceIn(1990, 2099),
                            notes
                        )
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
                        .testTag("manual_save_flight_button")
                )
            }
        }
    }
}

@Composable
private fun SegmentedModeButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (selected) {
                    if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.94f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.accent else palette.inkSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
