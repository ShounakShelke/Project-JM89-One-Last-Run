package com.stridepulse.tracker.export

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import com.stridepulse.tracker.R
import com.stridepulse.tracker.data.RunSessionEntity
import com.stridepulse.tracker.data.TrackPointEntity
import com.stridepulse.tracker.domain.IntervalPhase
import com.stridepulse.tracker.domain.RunMathEngine
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.min

object RunExporters {

    fun generateTransparentSticker(
        context: Context,
        session: RunSessionEntity,
        points: List<TrackPointEntity>,
        lightTextForDarkPhotos: Boolean = true
    ): File {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val primaryTextColor = if (lightTextForDarkPhotos) Color.WHITE else Color.parseColor("#0B0F17")
        val secondaryTextColor = if (lightTextForDarkPhotos) Color.parseColor("#CBD5E1") else Color.parseColor("#334155")
        val jm89Purple = Color.parseColor("#B347FF")
        val apriliaRed = Color.parseColor("#E10600")
        val runColor = jm89Purple
        val walkColor = Color.parseColor("#00E5FF")

        // Stamp official JM89 runner emblem onto top-left
        val logoSize = 112
        val logoLeft = 80f
        val logoTop = 64f
        val rawLogo = BitmapFactory.decodeResource(context.resources, R.drawable.jm89_logo)
        if (rawLogo != null) {
            val scaledLogo = Bitmap.createScaledBitmap(rawLogo, logoSize, logoSize, true)
            val clipPath = Path().apply {
                addCircle(logoLeft + logoSize / 2f, logoTop + logoSize / 2f, logoSize / 2f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(scaledLogo, logoLeft, logoTop, null)
            canvas.restore()

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = jm89Purple
            }
            canvas.drawCircle(logoLeft + logoSize / 2f, logoTop + logoSize / 2f, logoSize / 2f, ringPaint)
            scaledLogo.recycle()
            if (rawLogo !== scaledLogo) rawLogo.recycle()
        }

        val dateStr = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US).format(Date(session.startTimeMs))
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightTextForDarkPhotos) Color.argb(185, 20, 18, 28) else Color.argb(210, 241, 245, 249)
            style = Paint.Style.FILL
        }
        val badgeRect = RectF(214f, 76f, 995f, 164f)
        canvas.drawRoundRect(badgeRect, 44f, 44f, badgePaint)

        val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = apriliaRed
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(badgeRect, 44f, 44f, badgeBorderPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightTextForDarkPhotos) jm89Purple else Color.parseColor("#0F172A")
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("JM89 · ${session.c25kTitle.uppercase()}  |  $dateStr", 244f, 131f, badgeTextPaint)

        if (points.size >= 2) {
            val minLat = points.minOf { it.latitude }
            val maxLat = points.maxOf { it.latitude }
            val minLon = points.minOf { it.longitude }
            val maxLon = points.maxOf { it.longitude }

            val latSpan = max(1e-5, maxLat - minLat)
            val lonSpan = max(1e-5, maxLon - minLon)

            val drawLeft = 140f
            val drawTop = 230f
            val drawSize = 800f
            val scale = min(drawSize / lonSpan.toFloat(), drawSize / latSpan.toFloat())
            val offsetX = drawLeft + (drawSize - lonSpan.toFloat() * scale) / 2f
            val offsetY = drawTop + (drawSize - latSpan.toFloat() * scale) / 2f

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 22f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                alpha = 70
            }
            val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 12f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

            for (i in 1 until points.size) {
                val p1 = points[i - 1]
                val p2 = points[i]
                val x1 = offsetX + ((p1.longitude - minLon).toFloat() * scale)
                val y1 = offsetY + ((maxLat - p1.latitude).toFloat() * scale)
                val x2 = offsetX + ((p2.longitude - minLon).toFloat() * scale)
                val y2 = offsetY + ((maxLat - p2.latitude).toFloat() * scale)

                val segColor = if (p2.phaseName == IntervalPhase.RUN.name) runColor else walkColor
                glowPaint.color = segColor
                routePaint.color = segColor
                canvas.drawLine(x1, y1, x2, y2, glowPaint)
                canvas.drawLine(x1, y1, x2, y2, routePaint)
            }
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryTextColor
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTextColor
            textSize = 78f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(8f, 0f, 3f, if (lightTextForDarkPhotos) Color.argb(140, 0, 0, 0) else Color.argb(60, 255, 255, 255))
        }

        val kmStr = "%.2f km".format(Locale.US, session.totalDistanceMeters / 1000.0)
        val timeStr = RunMathEngine.formatDuration(session.movingTimeSec)
        val paceStr = "${RunMathEngine.formatPace(session.avgPaceSecPerKm)} /km"

        canvas.drawText("DISTANCE", 85f, 1110f, labelPaint)
        canvas.drawText(kmStr, 85f, 1195f, valuePaint)

        canvas.drawText("MOVING TIME", 440f, 1110f, labelPaint)
        canvas.drawText(timeStr, 440f, 1195f, valuePaint)

        canvas.drawText("AVG PACE", 765f, 1110f, labelPaint)
        canvas.drawText(paceStr, 765f, 1195f, valuePaint)

        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryTextColor
            textSize = 26f
        }
        canvas.drawText("● RUN PACE (JM89)   ● WALK / RECOVERY   ·   ONE-LAST-RUN", 85f, 1275f, legendPaint)

        val dir = File(context.cacheDir, "stickers").apply { mkdirs() }
        val file = File(dir, "jm89_sticker_${session.id}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    fun exportGpx(context: Context, session: RunSessionEntity, points: List<TrackPointEntity>): File {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"Project JM89 One-Last-Run Offline\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        sb.append("  <trk><name>${session.c25kTitle}</name><trkseg>\n")
        for (pt in points) {
            sb.append("    <trkpt lat=\"${pt.latitude}\" lon=\"${pt.longitude}\">")
            sb.append("<ele>${pt.altitudeMeters}</ele>")
            sb.append("<time>${iso.format(Date(pt.timestampMs))}</time>")
            sb.append("<desc>${pt.phaseName}</desc>")
            sb.append("</trkpt>\n")
        }
        sb.append("  </trkseg></trk>\n</gpx>\n")

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, "run_${session.id}.gpx").apply { writeText(sb.toString()) }
    }

    fun exportTcx(context: Context, session: RunSessionEntity, points: List<TrackPointEntity>): File {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val startIso = iso.format(Date(session.startTimeMs))
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<TrainingCenterDatabase xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\">\n")
        sb.append("  <Activities><Activity Sport=\"Running\">\n")
        sb.append("    <Id>$startIso</Id>\n")
        sb.append("    <Lap StartTime=\"$startIso\">\n")
        sb.append("      <TotalTimeSeconds>${session.movingTimeSec}</TotalTimeSeconds>\n")
        sb.append("      <DistanceMeters>${session.totalDistanceMeters}</DistanceMeters>\n")
        sb.append("      <Calories>${session.caloriesKcal}</Calories>\n")
        sb.append("      <Intensity>Active</Intensity>\n")
        sb.append("      <Track>\n")
        for (pt in points) {
            sb.append("        <Trackpoint>\n")
            sb.append("          <Time>${iso.format(Date(pt.timestampMs))}</Time>\n")
            sb.append("          <Position><LatitudeDegrees>${pt.latitude}</LatitudeDegrees><LongitudeDegrees>${pt.longitude}</LongitudeDegrees></Position>\n")
            sb.append("          <AltitudeMeters>${pt.altitudeMeters}</AltitudeMeters>\n")
            sb.append("          <Cadence>${pt.cadenceSpm / 2}</Cadence>\n")
            sb.append("        </Trackpoint>\n")
        }
        sb.append("      </Track>\n    </Lap>\n  </Activity></Activities>\n</TrainingCenterDatabase>\n")

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, "run_${session.id}.tcx").apply { writeText(sb.toString()) }
    }

    fun exportCsv(context: Context, session: RunSessionEntity, points: List<TrackPointEntity>): File {
        val sb = StringBuilder("timestamp_ms,latitude,longitude,altitude_m,accuracy_m,speed_mps,phase,cadence_spm\n")
        for (pt in points) {
            sb.append("${pt.timestampMs},${pt.latitude},${pt.longitude},${pt.altitudeMeters},${pt.accuracyMeters},${pt.speedMps},${pt.phaseName},${pt.cadenceSpm}\n")
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, "run_${session.id}.csv").apply { writeText(sb.toString()) }
    }

    fun exportJson(context: Context, session: RunSessionEntity, points: List<TrackPointEntity>): File {
        val ptsJson = points.joinToString(",\n") {
            "    {\"ts\":${it.timestampMs},\"lat\":${it.latitude},\"lon\":${it.longitude},\"alt\":${it.altitudeMeters},\"phase\":\"${it.phaseName}\",\"cadence\":${it.cadenceSpm}}"
        }
        val json = """
        {
          "app": "Project JM89 One-Last-Run",
          "id": ${session.id},
          "program": "${session.c25kTitle}",
          "distance_meters": ${session.totalDistanceMeters},
          "moving_time_sec": ${session.movingTimeSec},
          "elapsed_time_sec": ${session.elapsedTimeSec},
          "avg_pace_sec_per_km": ${session.avgPaceSecPerKm},
          "avg_cadence_spm": ${session.avgCadenceSpm},
          "calories_kcal": ${session.caloriesKcal},
          "track_points": [
        $ptsJson
          ]
        }
        """.trimIndent()
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, "run_${session.id}.json").apply { writeText(json) }
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share via"))
    }
}
