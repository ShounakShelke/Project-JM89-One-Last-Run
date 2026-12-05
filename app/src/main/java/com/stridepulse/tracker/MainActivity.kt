package com.stridepulse.tracker

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.stridepulse.tracker.data.RunSessionEntity
import com.stridepulse.tracker.data.StrideDatabase
import com.stridepulse.tracker.data.TrackPointEntity
import com.stridepulse.tracker.domain.*
import com.stridepulse.tracker.export.RunExporters
import com.stridepulse.tracker.service.CueVerbosity
import com.stridepulse.tracker.service.LiveTrackingState
import com.stridepulse.tracker.ui.components.Jm89LogoBadge
import com.stridepulse.tracker.service.TrackingService
import com.stridepulse.tracker.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private var trackingService by mutableStateOf<TrackingService?>(null)
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as TrackingService.LocalBinder
            trackingService = binder.getService()
            isBound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            trackingService = null
            isBound = false
        }
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, TrackingService::class.java)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StridePulseTheme {
                StridePulseRoot(service = trackingService)
            }
        }
    }
}

@Composable
fun StridePulseRoot(service: TrackingService?) {
    val context = LocalContext.current
    val db = remember { StrideDatabase.getInstance(context) }
    val sessions by db.runDao().observeAllSessions().collectAsState(initial = emptyList())
    val liveState by (service?.state ?: remember { MutableStateFlow(LiveTrackingState()) }).collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var inspectedSession by remember { mutableStateOf<RunSessionEntity?>(null) }

    val perms = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            context.startForegroundService(Intent(context, TrackingService::class.java))
            service?.startRun()
        }
    }

    LaunchedEffect(liveState.lastSavedSessionId) {
        val savedId = liveState.lastSavedSessionId
        if (savedId != null) {
            inspectedSession = db.runDao().getSessionById(savedId)
            selectedTab = 1
        }
    }

    Scaffold(
        containerColor = AmoledBlack,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0; inspectedSession = null },
                    icon = { Icon(Icons.Default.DirectionsRun, contentDescription = "Run") },
                    label = { Text("Run & Map") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = "History & Stickers") },
                    label = { Text("Analytics & Share") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (selectedTab == 0) {
                LiveRunScreen(
                    state = liveState,
                    onSelectSession = { service?.selectC25kSession(it) },
                    onToggleVerbosity = {
                        val next = if (liveState.cueVerbosity == CueVerbosity.FULL) CueVerbosity.MINIMAL else CueVerbosity.FULL
                        service?.setCueVerbosity(next)
                    },
                    onStartClick = { permissionLauncher.launch(perms) },
                    onPauseResumeClick = { service?.togglePause() },
                    onStopSaveClick = { service?.stopAndSaveRun() }
                )
            } else {
                val activeDetail = inspectedSession
                if (activeDetail != null) {
                    SessionDetailScreen(
                        session = activeDetail,
                        db = db,
                        onBack = { inspectedSession = null }
                    )
                } else {
                    HistoryDashboardScreen(
                        sessions = sessions,
                        onSelectSession = { inspectedSession = it }
                    )
                }
            }
        }
    }
}

@Composable
fun LiveRunScreen(
    state: LiveTrackingState,
    onSelectSession: (C25kSession) -> Unit,
    onToggleVerbosity: () -> Unit,
    onStartClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onStopSaveClick: () -> Unit
) {
    var pocketLocked by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(AmoledBlack)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Jm89LogoBadge(
                    subtitle = "ONE-LAST-RUN",
                    logoSize = 34.dp,
                    compact = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.cueVerbosity == CueVerbosity.FULL,
                        onClick = onToggleVerbosity,
                        label = {
                            Text(
                                if (state.cueVerbosity == CueVerbosity.FULL) "Voice: Full" else "Voice: Minimal",
                                fontSize = 12.sp
                            )
                        }
                    )
                    if (state.isTracking) {
                        IconButton(onClick = { pocketLocked = true }) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Pocket Lock", tint = ElectricCyan)
                        }
                    }
                }
            }

            if (!state.isTracking) {
                Text("Select Couch-to-5K Session (Pre-cache map by panning below):", color = TextSecondary, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(C25kProgram.allSessions) { sess ->
                        val selected = sess.id == state.selectedSession.id
                        Surface(
                            color = if (selected) ElectricLime else SurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.clickable { onSelectSession(sess) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    sess.title,
                                    color = if (selected) AmoledBlack else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    sess.summary,
                                    color = if (selected) AmoledBlack else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            val phaseColor = if (state.currentPhase == IntervalPhase.RUN) ElectricLime else ElectricCyan
            Surface(
                color = SurfaceCard,
                border = BorderStroke(1.dp, phaseColor),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            state.currentPhase.label.uppercase(),
                            color = phaseColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Text(
                            "Interval ${state.currentIntervalIndex + 1} of ${state.selectedSession.intervals.size}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        RunMathEngine.formatDuration(state.intervalRemainingSec.toLong()),
                        color = TextPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 36.sp
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "DISTANCE (KM)",
                    value = "%.2f".format(Locale.US, state.distanceMeters / 1000.0),
                    accent = ElectricLime,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "AVG PACE (/KM)",
                    value = RunMathEngine.formatPace(state.avgPaceSecPerKm),
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "MOVING TIME",
                    value = RunMathEngine.formatDuration(state.movingTimeSec),
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "ELAPSED TIME",
                    value = RunMathEngine.formatDuration(state.elapsedTimeSec),
                    accent = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "CADENCE (SPM)",
                    value = "${state.cadenceSpm}",
                    accent = WarmAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "CALORIES (KCAL)",
                    value = "${state.caloriesKcal}",
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                OsmRouteMap(samples = state.routeSamples)
            }

            if (!state.isTracking) {
                Button(
                    onClick = onStartClick,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricLime, contentColor = AmoledBlack),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("START ${state.selectedSession.id} WORKOUT", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onPauseResumeClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = AmoledBlack),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) {
                        Text(if (state.isPaused) "RESUME" else "PAUSE", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onStopSaveClick,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCoral, contentColor = AmoledBlack),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) {
                        Text("FINISH & SAVE", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (pocketLocked) {
            Surface(
                color = AmoledBlack.copy(alpha = 0.94f),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Jm89LogoBadge(subtitle = "ONE-LAST-RUN", logoSize = 44.dp)
                    Spacer(Modifier.height(24.dp))
                    Icon(Icons.Default.Lock, contentDescription = null, tint = ElectricLime, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("POCKET LOCK ACTIVE", color = ElectricLime, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${state.currentPhase.label} · ${RunMathEngine.formatDuration(state.intervalRemainingSec.toLong())}",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.height(28.dp))
                    OutlinedButton(
                        onClick = { pocketLocked = false },
                        border = BorderStroke(1.dp, ElectricCyan)
                    ) {
                        Text("TAP TO UNLOCK SCREEN", color = ElectricCyan)
                    }
                }
            }
        }
    }
}

@Composable
fun MetricTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = SurfaceCard,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun OsmRouteMap(samples: List<GpsSample>) {
    AndroidView(
        factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(16.0)
                controller.setCenter(GeoPoint(19.0760, 72.8777))
            }
        },
        update = { mapView ->
            if (samples.isNotEmpty()) {
                val geoPoints = samples.map { GeoPoint(it.latitude, it.longitude) }
                mapView.overlays.clear()
                val polyline = Polyline().apply {
                    setPoints(geoPoints)
                    outlinePaint.color = android.graphics.Color.parseColor("#C6FF00")
                    outlinePaint.strokeWidth = 10f
                }
                mapView.overlays.add(polyline)
                mapView.controller.animateTo(geoPoints.last())
                mapView.invalidate()
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun HistoryDashboardScreen(
    sessions: List<RunSessionEntity>,
    onSelectSession: (RunSessionEntity) -> Unit
) {
    val totalKm = sessions.sumOf { it.totalDistanceMeters } / 1000.0
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AmoledBlack).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("TRAINING LOG & TRENDS", color = ElectricLime, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Jm89LogoBadge(subtitle = "", logoSize = 26.dp, compact = true)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("TOTAL RUNS", "${sessions.size}", ElectricCyan, Modifier.weight(1f))
                MetricTile("TOTAL DISTANCE", "%.2f km".format(Locale.US, totalKm), ElectricLime, Modifier.weight(1f))
            }
        }

        if (sessions.isEmpty()) {
            item {
                Surface(color = SurfaceCard, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No runs saved yet. Complete your Week 1 Day 1 session to generate pace graphs, splits, and Strava-style transparent story stickers!",
                        color = TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        items(sessions) { sess ->
            val dateStr = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US).format(Date(sess.startTimeMs))
            Surface(
                color = SurfaceCard,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().clickable { onSelectSession(sess) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(sess.c25kTitle, color = ElectricLime, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(dateStr, color = TextSecondary, fontSize = 12.sp)
                        Text(
                            "Moving: ${RunMathEngine.formatDuration(sess.movingTimeSec)} · Pace: ${RunMathEngine.formatPace(sess.avgPaceSecPerKm)}/km",
                            color = TextPrimary,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        "%.2f km".format(Locale.US, sess.totalDistanceMeters / 1000.0),
                        color = ElectricCyan,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SessionDetailScreen(
    session: RunSessionEntity,
    db: StrideDatabase,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var points by remember { mutableStateOf<List<TrackPointEntity>>(emptyList()) }
    var lightStickerText by remember { mutableStateOf(true) }

    LaunchedEffect(session.id) {
        points = db.runDao().getTrackPointsForSession(session.id)
    }

    val samples = remember(points) {
        points.map {
            GpsSample(
                timestampMs = it.timestampMs,
                latitude = it.latitude,
                longitude = it.longitude,
                altitudeMeters = it.altitudeMeters,
                accuracyMeters = it.accuracyMeters,
                speedMps = it.speedMps,
                phase = runCatching { IntervalPhase.valueOf(it.phaseName) }.getOrDefault(IntervalPhase.RUN),
                cadenceSpm = it.cadenceSpm
            )
        }
    }
    val splits = remember(samples) { RunMathEngine.computeKmSplits(samples) }
    val fastestSplitKm = splits.minByOrNull { it.paceSecPerKm }?.kmNumber
    val phaseBreakdowns = remember(samples) { RunMathEngine.computePhaseBreakdowns(samples) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AmoledBlack).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = ElectricLime)
                    }
                    Text(session.c25kTitle, color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
                Jm89LogoBadge(subtitle = "", logoSize = 26.dp, compact = true)
            }
        }

        item {
            Surface(
                color = SurfaceCard,
                border = BorderStroke(1.dp, ElectricLime),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("STRAVA-STYLE TRANSPARENT STORY STICKER", color = ElectricLime, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "Exports a 1080×1350 transparent PNG with your color-coded run/walk route, stats, and C25K badge.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lightStickerText,
                            onClick = { lightStickerText = true },
                            label = { Text("White Text (For Dark Photos)") }
                        )
                        FilterChip(
                            selected = !lightStickerText,
                            onClick = { lightStickerText = false },
                            label = { Text("Dark Text (For Bright Photos)") }
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val pngFile = RunExporters.generateTransparentSticker(context, session, points, lightStickerText)
                                RunExporters.shareFile(context, pngFile, "image/png")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricLime, contentColor = AmoledBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("SHARE TRANSPARENT PNG STICKER", fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        item {
            Surface(color = SurfaceCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("PACE & INTERVAL PROFILE", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    PaceGraphCanvas(samples = samples, modifier = Modifier.fillMaxWidth().height(140.dp))
                }
            }
        }

        item {
            Surface(color = SurfaceCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("RUN VS. WALK INTERVAL BREAKDOWN", color = ElectricLime, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    phaseBreakdowns.forEach { pb ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(pb.phase.label, color = TextPrimary, fontSize = 13.sp)
                            Text(
                                "${"%.2f".format(Locale.US, pb.distanceMeters / 1000.0)} km · ${RunMathEngine.formatPace(pb.paceSecPerKm)}/km",
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        if (splits.isNotEmpty()) {
            item {
                Surface(color = SurfaceCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("PER-KILOMETER SPLITS", color = WarmAmber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        splits.forEach { sp ->
                            val isFastest = sp.kmNumber == fastestSplitKm
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "KM ${sp.kmNumber}" + if (isFastest) " ★ FASTEST" else "",
                                    color = if (isFastest) ElectricLime else TextPrimary,
                                    fontWeight = if (isFastest) FontWeight.Bold else FontWeight.Normal
                                )
                                Text("${RunMathEngine.formatPace(sp.paceSecPerKm)} /km · ${sp.avgCadenceSpm} spm", color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(color = SurfaceCard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("EXPORT WORKOUT DATA", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = {
                            RunExporters.shareFile(context, RunExporters.exportGpx(context, session, points), "application/gpx+xml")
                        }, modifier = Modifier.weight(1f)) { Text("GPX") }
                        OutlinedButton(onClick = {
                            RunExporters.shareFile(context, RunExporters.exportTcx(context, session, points), "application/vnd.garmin.tcx+xml")
                        }, modifier = Modifier.weight(1f)) { Text("TCX") }
                        OutlinedButton(onClick = {
                            RunExporters.shareFile(context, RunExporters.exportCsv(context, session, points), "text/csv")
                        }, modifier = Modifier.weight(1f)) { Text("CSV") }
                        OutlinedButton(onClick = {
                            RunExporters.shareFile(context, RunExporters.exportJson(context, session, points), "application/json")
                        }, modifier = Modifier.weight(1f)) { Text("JSON") }
                    }
                }
            }
        }
    }
}

@Composable
fun PaceGraphCanvas(samples: List<GpsSample>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val speeds = samples.map { it.speedMps.coerceIn(0.5f, 6.0f) }
        val maxSpeed = speeds.maxOrNull() ?: 5f
        val minSpeed = speeds.minOrNull() ?: 0.5f
        val span = (maxSpeed - minSpeed).coerceAtLeast(0.5f)

        val path = Path()
        speeds.forEachIndexed { idx, spd ->
            val x = (idx.toFloat() / (speeds.size - 1)) * size.width
            val y = size.height - ((spd - minSpeed) / span) * (size.height * 0.85f) - 10f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = ElectricLime,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
    }
}
