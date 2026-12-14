package com.example.ui.pass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.R
import com.example.data.AirlineDirectory
import com.example.data.BcbpParser
import com.example.data.FlightRecord
import com.example.ui.components.AirlineImageLoaderProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.pdf417.PDF417Writer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import kotlin.random.Random

/**
 * Generates real scannable PDF417 boarding pass barcodes (ZXing) and print-ready
 * airport thermal cardstock boarding pass PDFs using Android's native PdfDocument.
 */
object ThermalBoardingPassRenderer {

    fun generatePdf417Bitmap(
        payload: String,
        widthPx: Int = 920,
        heightPx: Int = 240,
        inkColor: Int = Color.parseColor("#181A1F")
    ): Bitmap? {
        if (payload.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "ISO-8859-1"
            )
            val matrix = PDF417Writer().encode(
                payload,
                BarcodeFormat.PDF_417,
                widthPx,
                heightPx,
                hints
            )
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix[x, y]) inkColor else Color.TRANSPARENT
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportPdfToUri(
        context: Context,
        flight: FlightRecord,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val logoBitmap = loadAirlineLogoBitmap(context, flight.airlineCode)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                writeBoardingPassPdf(context, flight, logoBitmap, out)
            } ?: error("Unable to open destination PDF file.")
        }
    }

    suspend fun exportPdfToCacheFile(
        context: Context,
        flight: FlightRecord
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val logoBitmap = loadAirlineLogoBitmap(context, flight.airlineCode)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeDesignator = "${flight.airlineCode}${flight.flightNumber}"
                .replace(Regex("[^A-Za-z0-9]"), "")
                .ifEmpty { "PASS" }
            val file = File(
                exportDir,
                "BoardingPass_${safeDesignator}_${flight.originAirport}_${flight.destinationAirport}_${flight.isoDate}.pdf"
            )
            FileOutputStream(file).use { out ->
                writeBoardingPassPdf(context, flight, logoBitmap, out)
            }
            file
        }
    }

    private suspend fun loadAirlineLogoBitmap(context: Context, airlineCode: String): Bitmap? {
        val loader = AirlineImageLoaderProvider.get(context)
        for (url in AirlineDirectory.getLogoCascadeUrls(airlineCode)) {
            try {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .size(160, 160)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(req)
                if (result is SuccessResult) {
                    return result.drawable.toBitmap(120, 120, Bitmap.Config.ARGB_8888)
                }
            } catch (_: Exception) {
                // Cascade to next tier
            }
        }
        return null
    }

    private fun writeBoardingPassPdf(
        context: Context,
        flight: FlightRecord,
        logoBitmap: Bitmap?,
        outputStream: OutputStream
    ) {
        val pageWidth = 842
        val pageHeight = 360
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val dotTypeface = try {
            ResourcesCompat.getFont(context, R.font.dotgothic16) ?: Typeface.MONOSPACE
        } catch (_: Exception) {
            Typeface.MONOSPACE
        }
        val monoTypeface = try {
            ResourcesCompat.getFont(context, R.font.share_tech_mono) ?: Typeface.MONOSPACE
        } catch (_: Exception) {
            Typeface.MONOSPACE
        }

        drawThermalBoardingPass(
            canvas = canvas,
            width = pageWidth.toFloat(),
            height = pageHeight.toFloat(),
            flight = flight,
            logoBitmap = logoBitmap,
            dotTypeface = dotTypeface,
            monoTypeface = monoTypeface
        )

        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }

    private fun drawThermalBoardingPass(
        canvas: Canvas,
        width: Float,
        height: Float,
        flight: FlightRecord,
        logoBitmap: Bitmap?,
        dotTypeface: Typeface,
        monoTypeface: Typeface
    ) {
        val paperBg = Color.parseColor("#F5F1E6")
        val paperBorder = Color.parseColor("#D6CFC0")
        val inkDark = Color.parseColor("#181A1F")
        val inkMuted = Color.parseColor("#5B5E63")
        val accentStripe = Color.parseColor("#1D2A3A")

        // Outer cardstock background
        val cardRect = RectF(10f, 10f, width - 10f, height - 10f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paperBg }
        canvas.drawRoundRect(cardRect, 14f, 14f, bgPaint)

        // Subtle thermal paper grain stippling
        val grainPaint = Paint().apply {
            color = Color.argb(14, 70, 62, 48)
            strokeWidth = 1f
        }
        val rng = Random(flight.pnrCode.hashCode() xor flight.julianDay)
        for (i in 0 until 600) {
            val gx = 16f + rng.nextFloat() * (width - 32f)
            val gy = 16f + rng.nextFloat() * (height - 32f)
            canvas.drawPoint(gx, gy, grainPaint)
        }

        // Top thermal thermal header bar
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentStripe }
        canvas.drawRect(10f, 10f, width - 10f, 64f, headerPaint)

        // Card outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = paperBorder
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(cardRect, 14f, 14f, borderPaint)

        val stubX = width * 0.72f

        // Header logo + Official Airline Name
        val logoBox = RectF(28f, 18f, 66f, 56f)
        val logoBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(logoBox, 8f, 8f, logoBgPaint)
        if (logoBitmap != null) {
            val dst = RectF(32f, 22f, 62f, 52f)
            canvas.drawBitmap(logoBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentStripe
                textSize = 15f
                typeface = Typeface.create(monoTypeface, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(flight.airlineCode.take(2), logoBox.centerX(), logoBox.centerY() + 5f, codePaint)
        }

        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FAF8F2")
            textSize = 20f
            typeface = dotTypeface
            letterSpacing = 0.08f
        }
        canvas.drawText(
            flight.airlineName.uppercase(Locale.US),
            80f,
            44f,
            headerTitlePaint
        )

        val headerRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5DCE6")
            textSize = 13f
            typeface = monoTypeface
            textAlign = Paint.Align.RIGHT
            letterSpacing = 0.12f
        }
        canvas.drawText("BOARDING PASS", stubX - 20f, 42f, headerRightPaint)
        canvas.drawText("PASSENGER STUB", width - 26f, 42f, headerRightPaint)

        // Serrated vertical tear-off stub perforation line + semicircular notches
        val perfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8C877A")
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(5f, 5f), 0f)
        }
        canvas.drawLine(stubX, 10f, stubX, height - 10f, perfPaint)

        val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(stubX, 10f, 11f, notchPaint)
        canvas.drawCircle(stubX, height - 10f, 11f, notchPaint)

        // Typography paints for thermal receipt body
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 10f
            typeface = monoTypeface
            letterSpacing = 0.14f
        }
        val valueDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 18f
            typeface = dotTypeface
            letterSpacing = 0.06f
        }
        val heroIataPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 42f
            typeface = dotTypeface
            letterSpacing = 0.08f
        }
        val smallMonoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 11f
            typeface = monoTypeface
        }

        // MAIN PASS SECTION (Left 72%)
        val leftX = 30f
        // Row 1: Passenger + PNR + Cabin
        canvas.drawText("NAME OF PASSENGER", leftX, 90f, labelPaint)
        canvas.drawText(
            flight.passengerName.uppercase(Locale.US).take(26),
            leftX,
            112f,
            valueDotPaint
        )

        canvas.drawText("PNR / BOOKING", 345f, 90f, labelPaint)
        canvas.drawText(flight.pnrCode.uppercase(Locale.US), 345f, 112f, valueDotPaint)

        canvas.drawText("CABIN", 475f, 90f, labelPaint)
        canvas.drawText(flight.cabinLabel.uppercase(Locale.US).take(10), 475f, 112f, valueDotPaint)

        // Hairline rule
        val rulePaint = Paint().apply {
            color = Color.parseColor("#CFC8B8")
            strokeWidth = 1f
        }
        canvas.drawLine(leftX, 124f, stubX - 22f, 124f, rulePaint)

        // Row 2: Route + Flight + Date + Seat
        canvas.drawText("FROM", leftX, 144f, labelPaint)
        canvas.drawText(flight.originAirport.uppercase(Locale.US), leftX, 184f, heroIataPaint)
        AirlineDirectory.getAirportCity(flight.originAirport)?.let { city ->
            canvas.drawText(city.uppercase(Locale.US), leftX, 200f, smallMonoPaint)
        }

        canvas.drawText(">>>", 142f, 178f, valueDotPaint)

        canvas.drawText("TO", 204f, 144f, labelPaint)
        canvas.drawText(flight.destinationAirport.uppercase(Locale.US), 204f, 184f, heroIataPaint)
        AirlineDirectory.getAirportCity(flight.destinationAirport)?.let { city ->
            canvas.drawText(city.uppercase(Locale.US), 204f, 200f, smallMonoPaint)
        }

        canvas.drawText("FLIGHT", 345f, 144f, labelPaint)
        canvas.drawText(flight.displayFlightDesignator.uppercase(Locale.US), 345f, 166f, valueDotPaint)

        canvas.drawText("DATE", 345f, 188f, labelPaint)
        canvas.drawText(
            BcbpParser.formatFullDate(flight.julianDay, flight.flightYear).uppercase(Locale.US),
            345f,
            208f,
            valueDotPaint
        )

        canvas.drawText("SEAT", 495f, 144f, labelPaint)
        val seatBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 28f
            typeface = dotTypeface
        }
        canvas.drawText(flight.seatNumber.uppercase(Locale.US), 495f, 176f, seatBigPaint)

        if (flight.aircraftRegistration.isNotBlank()) {
            canvas.drawText("TAIL", 495f, 194f, labelPaint)
            canvas.drawText(flight.aircraftRegistration, 495f, 210f, smallMonoPaint)
        }

        // Scannable PDF417 Barcode at bottom of main pass
        val bcbp = flight.effectiveBcbpPayload
        val barcodeBitmap = generatePdf417Bitmap(bcbp, widthPx = 920, heightPx = 220, inkColor = inkDark)
        if (barcodeBitmap != null) {
            val barcodeRect = RectF(leftX, 224f, stubX - 24f, 326f)
            canvas.drawBitmap(barcodeBitmap, null, barcodeRect, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        canvas.drawText(
            "IATA BCBP · JULIAN %03d · %s".format(flight.julianDay, flight.isoDate),
            leftX,
            342f,
            smallMonoPaint
        )

        // TEAR-OFF STUB SECTION (Right 28%)
        val stubLeft = stubX + 20f
        canvas.drawText("PASSENGER", stubLeft, 90f, labelPaint)
        canvas.drawText(
            flight.passengerName.uppercase(Locale.US).take(16),
            stubLeft,
            110f,
            valueDotPaint.apply { textSize = 15f }
        )

        canvas.drawText("ROUTE", stubLeft, 138f, labelPaint)
        canvas.drawText(
            "${flight.originAirport} -> ${flight.destinationAirport}",
            stubLeft,
            162f,
            valueDotPaint.apply { textSize = 22f }
        )

        canvas.drawText("FLIGHT", stubLeft, 192f, labelPaint)
        canvas.drawText(
            flight.displayFlightDesignator.uppercase(Locale.US),
            stubLeft,
            212f,
            valueDotPaint.apply { textSize = 17f }
        )

        canvas.drawText("DATE", stubLeft, 240f, labelPaint)
        canvas.drawText(
            flight.formattedDate.uppercase(Locale.US),
            stubLeft,
            258f,
            valueDotPaint.apply { textSize = 15f }
        )

        canvas.drawText("SEAT", stubLeft, 288f, labelPaint)
        canvas.drawText(flight.seatNumber.uppercase(Locale.US), stubLeft, 314f, seatBigPaint)

        canvas.drawText("PNR", stubLeft + 102f, 288f, labelPaint)
        canvas.drawText(
            flight.pnrCode.uppercase(Locale.US),
            stubLeft + 102f,
            310f,
            valueDotPaint.apply { textSize = 16f }
        )

        canvas.drawText(
            flight.cabinLabel.uppercase(Locale.US),
            stubLeft,
            340f,
            smallMonoPaint
        )
    }
}
