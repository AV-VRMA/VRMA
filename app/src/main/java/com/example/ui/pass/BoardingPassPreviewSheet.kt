package com.example.ui.pass

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.AirlineDirectory
import com.example.data.BcbpParser
import com.example.data.FlightRecord
import com.example.ui.components.AirlineLogoBadge
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.theme.DotMatrixFontFamily
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.ThermalMonoFontFamily
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardingPassPreviewSheet(
    flight: FlightRecord,
    onExportStatus: (message: String, isError: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val haptics = rememberHapticController()
    val scope = rememberCoroutineScope()

    var isExporting by remember { mutableStateOf(false) }

    val pdfFileName = remember(flight) {
        val code = "${flight.airlineCode}${flight.flightNumber}"
            .replace(Regex("[^A-Za-z0-9]"), "")
            .ifEmpty { "PASS" }
        "BoardingPass_${code}_${flight.originAirport}_${flight.destinationAirport}_${flight.isoDate}.pdf"
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            isExporting = true
            scope.launch {
                val res = ThermalBoardingPassRenderer.exportPdfToUri(context, flight, uri)
                isExporting = false
                if (res.isSuccess) {
                    haptics.confirm()
                    onExportStatus("Boarding pass PDF saved", false)
                } else {
                    haptics.reject()
                    onExportStatus("Could not save PDF", true)
                }
            }
        }
    }

    val barcodeBitmap = remember(flight.effectiveBcbpPayload) {
        ThermalBoardingPassRenderer.generatePdf417Bitmap(
            payload = flight.effectiveBcbpPayload,
            widthPx = 920,
            heightPx = 220
        )?.asImageBitmap()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.boarding_pass_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = "Thermal cardstock · Scannable PDF417",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                GlassIconButton(
                    onClick = onDismiss,
                    contentDescription = "Close",
                    size = 42.dp,
                    modifier = Modifier.testTag("boarding_pass_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Authentic Thermal Cardstock Boarding Pass Preview
            ThermalCardstockPass(
                flight = flight,
                barcodeImage = barcodeBitmap
            )

            // Download PDF + Share PDF buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPrimaryButton(
                    text = if (isExporting) "Generating…" else stringResource(R.string.action_download_pdf),
                    enabled = !isExporting,
                    onClick = {
                        savePdfLauncher.launch(pdfFileName)
                    },
                    leadingIcon = {
                        if (isExporting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_pdf_button")
                )

                GlassIconButton(
                    onClick = {
                        if (!isExporting) {
                            isExporting = true
                            scope.launch {
                                val res = ThermalBoardingPassRenderer.exportPdfToCacheFile(context, flight)
                                isExporting = false
                                res.onSuccess { file ->
                                    haptics.confirm()
                                    val shareUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        putExtra(
                                            Intent.EXTRA_SUBJECT,
                                            "Boarding Pass ${flight.displayFlightDesignator}"
                                        )
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share Boarding Pass PDF")
                                    )
                                }.onFailure {
                                    haptics.reject()
                                    onExportStatus("Unable to share PDF", true)
                                }
                            }
                        }
                    },
                    contentDescription = "Share PDF",
                    size = 54.dp,
                    elevated = true,
                    modifier = Modifier.testTag("share_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share PDF",
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThermalCardstockPass(
    flight: FlightRecord,
    barcodeImage: androidx.compose.ui.graphics.ImageBitmap?
) {
    val paperBg = Color(0xFFF5F1E6)
    val paperBorder = Color(0xFFD5CEBE)
    val headerBg = Color(0xFF182230)
    val inkDark = Color(0xFF17191E)
    val inkMuted = Color(0xFF5D6066)
    val palette = LocalGlassPalette.current
    val sheetBgForNotches = if (palette.isDark) Color(0xFF0B1220) else Color(0xFFF6FAFF)

    val originCity = remember(flight.originAirport) {
        AirlineDirectory.getAirportCity(flight.originAirport)?.uppercase(Locale.US)
    }
    val destCity = remember(flight.destinationAirport) {
        AirlineDirectory.getAirportCity(flight.destinationAirport)?.uppercase(Locale.US)
    }
    val dateUpper = remember(flight.julianDay, flight.flightYear) {
        BcbpParser.formatFullDate(flight.julianDay, flight.flightYear).uppercase(Locale.US)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(18.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(paperBg)
            .border(1.dp, paperBorder, RoundedCornerShape(18.dp))
    ) {
        // Subtle airport cardstock paper grain overlay
        Canvas(modifier = Modifier.matchParentSize()) {
            val rng = Random(flight.pnrCode.hashCode() xor flight.julianDay)
            val grainColor = Color(0x0E4A4232)
            for (i in 0 until 260) {
                drawCircle(
                    color = grainColor,
                    radius = 1.2f,
                    center = Offset(
                        x = rng.nextFloat() * size.width,
                        y = rng.nextFloat() * size.height
                    )
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Thermal Airline Top Header Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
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
                        text = flight.airlineName.uppercase(Locale.US),
                        fontFamily = DotMatrixFontFamily,
                        fontSize = 18.sp,
                        letterSpacing = 1.sp,
                        color = Color(0xFFFAF7EE),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "BOARDING PASS · ELECTRONIC TICKET",
                        fontFamily = ThermalMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFFBFC8D6),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = flight.cabinLabel.uppercase(Locale.US),
                    fontFamily = ThermalMonoFontFamily,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFFE6EDF7),
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Main Boarding Pass Thermal Print Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Passenger + PNR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThermalField(
                        label = "NAME OF PASSENGER",
                        value = flight.passengerName.uppercase(Locale.US),
                        modifier = Modifier.weight(1.4f)
                    )
                    ThermalField(
                        label = "PNR",
                        value = flight.pnrCode.uppercase(Locale.US),
                        alignment = Alignment.End,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFFD2CBB9))
                )

                // Hero Origin -> Destination in Dot-Matrix Typography
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FROM",
                            fontFamily = ThermalMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = inkMuted
                        )
                        Text(
                            text = flight.originAirport.uppercase(Locale.US),
                            fontFamily = DotMatrixFontFamily,
                            fontSize = 36.sp,
                            letterSpacing = 2.sp,
                            color = inkDark
                        )
                        if (originCity != null) {
                            Text(
                                text = originCity,
                                fontFamily = ThermalMonoFontFamily,
                                fontSize = 11.sp,
                                color = inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = ">>>",
                        fontFamily = DotMatrixFontFamily,
                        fontSize = 20.sp,
                        letterSpacing = 2.sp,
                        color = inkMuted,
                        modifier = Modifier.padding(top = 20.dp, start = 6.dp, end = 6.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "TO",
                            fontFamily = ThermalMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = inkMuted
                        )
                        Text(
                            text = flight.destinationAirport.uppercase(Locale.US),
                            fontFamily = DotMatrixFontFamily,
                            fontSize = 36.sp,
                            letterSpacing = 2.sp,
                            color = inkDark
                        )
                        if (destCity != null) {
                            Text(
                                text = destCity,
                                fontFamily = ThermalMonoFontFamily,
                                fontSize = 11.sp,
                                color = inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Flight · Date · Seat · Tail Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThermalField(
                        label = "FLIGHT",
                        value = flight.displayFlightDesignator.uppercase(Locale.US),
                        modifier = Modifier.weight(0.95f)
                    )
                    ThermalField(
                        label = "DATE",
                        value = dateUpper,
                        alignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1.3f)
                    )
                    ThermalField(
                        label = "SEAT",
                        value = flight.seatNumber.uppercase(Locale.US),
                        alignment = Alignment.End,
                        modifier = Modifier.weight(0.65f)
                    )
                }

                // Scannable PDF417 Barcode (ContentScale.Fit prevents vertical row cropping)
                if (barcodeImage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFAF8F1))
                            .border(1.dp, Color(0xFFE0D9C8), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = barcodeImage,
                            contentDescription = "Scannable PDF417 boarding pass barcode",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(76.dp)
                        )
                    }
                }
            }

            // Serrated Tear-Off Stub Perforation Divider with Punch Notches
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                    val midY = size.height / 2f
                    drawLine(
                        color = Color(0xFF8C8678),
                        start = Offset(14.dp.toPx(), midY),
                        end = Offset(size.width - 14.dp.toPx(), midY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                    // Left & right serrated tear-off semicircle punch notches
                    drawCircle(
                        color = sheetBgForNotches,
                        radius = 11.dp.toPx(),
                        center = Offset(0f, midY)
                    )
                    drawCircle(
                        color = sheetBgForNotches,
                        radius = 11.dp.toPx(),
                        center = Offset(size.width, midY)
                    )
                }
            }

            // Tear-Off Boarding Stub Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 2.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PASSENGER STUB · ${flight.originAirport}-${flight.destinationAirport}",
                        fontFamily = ThermalMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        color = inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("JULIAN %03d".format(flight.julianDay))
                            if (flight.aircraftRegistration.isNotBlank()) {
                                append(" · REG ${flight.aircraftRegistration}")
                            }
                        },
                        fontFamily = ThermalMonoFontFamily,
                        fontSize = 11.sp,
                        color = inkDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = "SEAT ${flight.seatNumber.uppercase(Locale.US)}",
                    fontFamily = DotMatrixFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.sp,
                    color = inkDark,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ThermalField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = alignment
    ) {
        Text(
            text = label,
            fontFamily = ThermalMonoFontFamily,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            color = Color(0xFF5D6066),
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = DotMatrixFontFamily,
            fontSize = 15.sp,
            letterSpacing = 0.6.sp,
            color = Color(0xFF17191E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
