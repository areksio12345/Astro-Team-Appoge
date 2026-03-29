package com.izgisoft.astrorota

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.bonuspack.routing.OSRMRoadManager
import org.osmdroid.bonuspack.routing.Road
import org.osmdroid.bonuspack.routing.RoadManager
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import kotlin.math.sin
import android.graphics.Color as AndroidColor
import android.graphics.Canvas as AndroidCanvas

private const val TAG = "AstroRota_LOG"

val CyanNeon = Color(0xFF22D3EE)
val RedNeon = Color(0xFFEF4444)
val DarkPopUpBg = Color(0xE6111827)

// --- KAPTAN'IN İSTEĞİ: DİNAMİK PULSING ÇEMBER SİSTEMİ ---
class PulsingCircleOverlay(
    var center: GeoPoint,
    private val baseColor: Color,
    private val baseRadiusMeters: Float = 150f,
    private val pulseDurationMs: Long = 1500L
) : Overlay() {

    private val circlePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }

    override fun draw(canvas: AndroidCanvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return

        val projection = mapView.projection
        val centerPoint = android.graphics.Point()
        projection.toPixels(center, centerPoint)

        val currentTime = System.currentTimeMillis()
        val phase = (currentTime % pulseDurationMs).toFloat() / pulseDurationMs
        val animationMultiplier = ((sin(Math.PI * phase) + 1.0) / 2.0).toFloat()

        val currentRadiusMeters = baseRadiusMeters * (0.8f + (animationMultiplier * 0.4f))
        val currentRadiusPixels = projection.metersToPixels(currentRadiusMeters)

        val currentAlpha = (0.7f - (animationMultiplier * 0.5f)).coerceIn(0f, 1f)
        circlePaint.color = baseColor.copy(alpha = currentAlpha).toArgb()

        canvas.drawCircle(
            centerPoint.x.toFloat(),
            centerPoint.y.toFloat(),
            currentRadiusPixels,
            circlePaint
        )
    }
}
// ---------------------------------------------------------

@Composable
fun AstroMapLogic(
    city: String?,
    district: String?,
    mapCenter: GeoPoint?,
    isDisasterDate: Boolean,
    showEnkaz: Boolean,
    enkazData: List<GeoPoint>,
    aiPathData: List<GeoPoint>,
    showAfad: Boolean,
    drawStandard: Boolean,
    drawSafe: Boolean,
    focusAfadTrigger: Int,
    onRoutingStatusChange: (Boolean) -> Unit
) {
    val context = LocalContext.current

    val enkazIcon = remember(context) { getEnkazMarkerDrawable(context) }
    val afadIcon = remember(context) { getAfadMarkerDrawable(context) }
    val vehicleSafeIcon = remember(context) { getVehicleDrawable(context, true) }
    val vehicleStdIcon = remember(context) { getVehicleDrawable(context, false) }

    var cachedMapEvents by remember { mutableStateOf<MapEventsOverlay?>(null) }
    var cachedDangerZone by remember { mutableStateOf<Polygon?>(null) }
    var cachedEnkazMarkers by remember { mutableStateOf<List<Marker>>(emptyList()) }
    var cachedEnkazPulses by remember { mutableStateOf<List<PulsingCircleOverlay>>(emptyList()) }
    var cachedAfadMarker by remember { mutableStateOf<Marker?>(null) }
    var cachedAfadPulse by remember { mutableStateOf<PulsingCircleOverlay?>(null) }
    var cachedVehicleMarker by remember { mutableStateOf<Marker?>(null) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(showEnkaz, showAfad) {
        if (showEnkaz || showAfad) {
            while (isActive) {
                delay(32L) // ~30 FPS
                mapViewRef?.invalidate()
            }
        }
    }

    LaunchedEffect(enkazData) {
        cachedEnkazMarkers = emptyList()
        cachedEnkazPulses = emptyList()
        cachedDangerZone = null // Yeni veri gelince kapsayıcı alanı sıfırla ki baştan çizilsin
    }

    var standardPolyline by remember { mutableStateOf<Polyline?>(null) }
    var safePolyline by remember { mutableStateOf<Polyline?>(null) }
    var dangerZoneCenter by remember { mutableStateOf<GeoPoint?>(null) }
    var dangerZoneRadius by remember { mutableDoubleStateOf(0.0) }

    var safeRoadPoints by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var enkazDetailsMap by remember { mutableStateOf<Map<GeoPoint, JSONObject>>(emptyMap()) }

    var clickedEnkazInfo by remember { mutableStateOf<JSONObject?>(null) }
    var showAfadPopUp by remember { mutableStateOf(false) }

    var showInteractiveHUD by remember { mutableStateOf(false) }
    var isSafeRouteActiveHUD by remember { mutableStateOf(false) }
    var isRoutingOverlayActive by remember { mutableStateOf(false) }

    var triggerStandardRoute by remember { mutableStateOf(false) }
    var triggerSafeRoute by remember { mutableStateOf(false) }
    var currentTargetGps by remember { mutableStateOf<GeoPoint?>(null) }
    var currentSafePath by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }

    var activeRoutePoints by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var currentPointIndex by remember { mutableIntStateOf(0) }
    var vehicleLocation by remember { mutableStateOf<GeoPoint?>(null) }
    var vehicleBearing by remember { mutableFloatStateOf(0f) }

    var totalDistanceRemaining by remember { mutableIntStateOf(0) }
    var nextTurnDistance by remember { mutableIntStateOf(0) }

    var hudInstruction by remember { mutableStateOf("ROTA OLUŞTURULDU") }
    var hudManeuverType by remember { mutableIntStateOf(1) }

    val startGps = GeoPoint(37.5065, 36.9934)

    LaunchedEffect(mapCenter) {
        mapCenter?.let {
            if (!showInteractiveHUD) mapViewRef?.controller?.animateTo(it, 12.5, 1200L)
        }
    }

    LaunchedEffect(focusAfadTrigger) {
        if (focusAfadTrigger > 0 && !showInteractiveHUD) {
            mapViewRef?.controller?.animateTo(startGps, 15.5, 1200L)
        }
    }

    LaunchedEffect(showEnkaz) {
        if (showEnkaz) {
            withContext(Dispatchers.IO) {
                try {
                    val jsonString = context.assets.open("destruction_data.json").bufferedReader().use { it.readText() }
                    val jsonObject = JSONObject(jsonString)

                    if (jsonObject.has("danger_zone")) {
                        val dz = jsonObject.getJSONObject("danger_zone")
                        dangerZoneCenter = GeoPoint(dz.getDouble("center_lat"), dz.getDouble("center_lon"))
                        dangerZoneRadius = dz.getDouble("radius_m")
                    }

                    if (jsonObject.has("ai_path")) {
                        val pathArray = jsonObject.getJSONArray("ai_path")
                        val tempPath = mutableListOf<GeoPoint>()
                        for (i in 0 until pathArray.length()) {
                            val pt = pathArray.getJSONObject(i)
                            tempPath.add(GeoPoint(pt.getDouble("lat"), pt.getDouble("lon")))
                        }
                        safeRoadPoints = tempPath
                    }

                    val details = mutableMapOf<GeoPoint, JSONObject>()
                    val enkazArray = jsonObject.getJSONArray("enkazlar")
                    for (i in 0 until enkazArray.length()) {
                        val obj = enkazArray.getJSONObject(i)
                        details[GeoPoint(obj.getDouble("lat"), obj.getDouble("lon"))] = obj
                    }
                    enkazDetailsMap = details
                } catch (e: Exception) {
                    Log.e(TAG, "JSON Hatası: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(showEnkaz, enkazData) {
        if (showEnkaz && enkazData.isNotEmpty() && isDisasterDate && !showInteractiveHUD) {
            withContext(Dispatchers.Main) {
                delay(600L)
                val allPoints = mutableListOf<GeoPoint>()
                allPoints.add(startGps)
                allPoints.addAll(enkazData)
                val boundingBox = BoundingBox.fromGeoPoints(allPoints)
                mapViewRef?.zoomToBoundingBox(boundingBox, true, 150)
            }
        }
    }

    fun snapToRoadStart(points: List<GeoPoint>): Int {
        var distAccum = 0.0
        for (i in 0 until points.size - 1) {
            distAccum += points[i].distanceToAsDouble(points[i+1])
            if (distAccum > 40.0) return i + 1
        }
        return 0
    }

    fun calculateRouteDistances() {
        if (activeRoutePoints.isEmpty() || vehicleLocation == null) return

        var totalRemain = 0.0
        if (currentPointIndex < activeRoutePoints.size - 1) {
            totalRemain += vehicleLocation!!.distanceToAsDouble(activeRoutePoints[currentPointIndex + 1])
            for (i in currentPointIndex + 1 until activeRoutePoints.size - 1) {
                totalRemain += activeRoutePoints[i].distanceToAsDouble(activeRoutePoints[i + 1])
            }
        }
        totalDistanceRemaining = totalRemain.toInt()

        var turnDist = 0.0
        var futureIndex = currentPointIndex + 1
        var foundTurn = false
        var turnDiff = 0f

        if (currentPointIndex < activeRoutePoints.size - 1) {
            turnDist += vehicleLocation!!.distanceToAsDouble(activeRoutePoints[currentPointIndex + 1])
            while (futureIndex < activeRoutePoints.size - 1) {
                val pt1 = activeRoutePoints[futureIndex - 1]
                val pt2 = activeRoutePoints[futureIndex]
                val pt3 = activeRoutePoints[futureIndex + 1]

                val bearing1 = pt1.bearingTo(pt2).toFloat()
                val bearing2 = pt2.bearingTo(pt3).toFloat()

                var fDiff = (bearing2 - bearing1) % 360f
                if (fDiff <= -180f) fDiff += 360f
                if (fDiff > 180f) fDiff -= 360f

                if (fDiff < -25f || fDiff > 25f) {
                    foundTurn = true
                    turnDiff = fDiff
                    break
                }
                turnDist += pt2.distanceToAsDouble(pt3)
                futureIndex++
            }
        }

        if (!foundTurn) {
            hudManeuverType = 1
            if (totalDistanceRemaining < 50) hudManeuverType = 26
            nextTurnDistance = totalDistanceRemaining
            hudInstruction = if (isSafeRouteActiveHUD) "KILCAL KORİDORU TAKİP EDİN" else "ANA YOLU TAKİP EDİN"
        } else {
            hudManeuverType = if (turnDiff < -25f) 3 else 4
            nextTurnDistance = turnDist.toInt()
            hudInstruction = if (hudManeuverType == 3) "İLERİDEKİ VİRAJDAN SOLA DÖNÜN" else "İLERİDEKİ VİRAJDAN SAĞA DÖNÜN"
        }
    }

    LaunchedEffect(triggerStandardRoute, triggerSafeRoute) {
        if (triggerStandardRoute || triggerSafeRoute) {
            onRoutingStatusChange(true)
            isRoutingOverlayActive = true
            showInteractiveHUD = false

            withContext(Dispatchers.IO) {
                val roadManager = OSRMRoadManager(context, "AstroRota")

                if (triggerStandardRoute && currentTargetGps != null) {
                    val road = roadManager.getRoad(arrayListOf(startGps, currentTargetGps))
                    if (road.mStatus == Road.STATUS_OK) {
                        standardPolyline = RoadManager.buildRoadOverlay(road).apply {
                            outlinePaint.color = AndroidColor.RED
                            outlinePaint.strokeWidth = 16f
                            outlinePaint.isAntiAlias = true
                            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                            outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                        }

                        withContext(Dispatchers.Main) {
                            activeRoutePoints = road.mRouteHigh
                            currentPointIndex = snapToRoadStart(activeRoutePoints)
                            vehicleLocation = activeRoutePoints[currentPointIndex]
                            vehicleBearing = if (currentPointIndex < activeRoutePoints.size - 1)
                                activeRoutePoints[currentPointIndex].bearingTo(activeRoutePoints[currentPointIndex + 1]).toFloat() else 0f

                            isSafeRouteActiveHUD = false
                            calculateRouteDistances()
                            showInteractiveHUD = true

                            mapViewRef?.setMapCenterOffset(0, 300)
                            mapViewRef?.controller?.animateTo(vehicleLocation, 17.5, 2000L, 360f - vehicleBearing)
                        }
                    }
                }

                if (triggerSafeRoute && currentSafePath.isNotEmpty()) {
                    safePolyline = Polyline().apply {
                        setPoints(currentSafePath)
                        outlinePaint.color = AndroidColor.parseColor("#22D3EE")
                        outlinePaint.strokeWidth = 16f
                        outlinePaint.isAntiAlias = true
                        outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                        outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                    }

                    withContext(Dispatchers.Main) {
                        activeRoutePoints = currentSafePath
                        currentPointIndex = snapToRoadStart(activeRoutePoints)
                        vehicleLocation = activeRoutePoints[currentPointIndex]
                        vehicleBearing = if (currentPointIndex < activeRoutePoints.size - 1)
                            activeRoutePoints[currentPointIndex].bearingTo(activeRoutePoints[currentPointIndex + 1]).toFloat() else 0f

                        isSafeRouteActiveHUD = true
                        calculateRouteDistances()
                        showInteractiveHUD = true

                        mapViewRef?.setMapCenterOffset(0, 300)
                        mapViewRef?.controller?.animateTo(vehicleLocation, 17.5, 2000L, 360f - vehicleBearing)
                    }
                }
            }

            triggerStandardRoute = false
            triggerSafeRoute = false
            isRoutingOverlayActive = false
            onRoutingStatusChange(false)
        }
    }

    fun advanceVehicle(action: String) {
        if (activeRoutePoints.isEmpty() || currentPointIndex >= activeRoutePoints.size - 1 || vehicleLocation == null) {
            hudInstruction = "HEDEFE ULAŞILDI. OPERASYON BAŞLIYOR."
            hudManeuverType = 26
            return
        }

        val nextPt = activeRoutePoints[currentPointIndex + 1]
        val distToNext = vehicleLocation!!.distanceToAsDouble(nextPt)

        var upcomingBearing = vehicleBearing
        if (distToNext < 20.0 && currentPointIndex + 2 < activeRoutePoints.size) {
            val futurePt = activeRoutePoints[currentPointIndex + 2]
            upcomingBearing = nextPt.bearingTo(futurePt).toFloat()
        } else {
            upcomingBearing = vehicleLocation!!.bearingTo(nextPt).toFloat()
        }

        var angleDiff = (upcomingBearing - vehicleBearing) % 360f
        if (angleDiff <= -180f) angleDiff += 360f
        if (angleDiff > 180f) angleDiff -= 360f

        val requiresLeft = angleDiff < -30f
        val requiresRight = angleDiff > 30f
        val isTurnApproaching = distToNext < 25.0 && (requiresLeft || requiresRight)

        when (action) {
            "FORWARD" -> {
                if (isTurnApproaching) {
                    if (requiresLeft) hudInstruction = "VİRAJA GİRDİNİZ: SOLA DÖNÜN!"
                    if (requiresRight) hudInstruction = "VİRAJA GİRDİNİZ: SAĞA DÖNÜN!"
                    return
                }
            }
            "LEFT" -> {
                if (!requiresLeft || distToNext > 40.0) { hudInstruction = "SOLA SAPILAMAZ! YOL DÜZ."; return }
            }
            "RIGHT" -> {
                if (!requiresRight || distToNext > 40.0) { hudInstruction = "SAĞA SAPILAMAZ! YOL DÜZ."; return }
            }
        }

        val stepDistance = 15.0

        if (distToNext <= stepDistance) {
            currentPointIndex++
            vehicleLocation = nextPt
            if (currentPointIndex < activeRoutePoints.size - 1) {
                vehicleBearing = activeRoutePoints[currentPointIndex].bearingTo(activeRoutePoints[currentPointIndex+1]).toFloat()
            }
        } else {
            val fraction = stepDistance / distToNext
            val newLat = vehicleLocation!!.latitude + (nextPt.latitude - vehicleLocation!!.latitude) * fraction
            val newLon = vehicleLocation!!.longitude + (nextPt.longitude - vehicleLocation!!.longitude) * fraction
            vehicleLocation = GeoPoint(newLat, newLon)
            vehicleBearing = vehicleLocation!!.bearingTo(nextPt).toFloat()
        }

        calculateRouteDistances()
        val currentZoom = mapViewRef?.zoomLevelDouble ?: 17.5
        mapViewRef?.controller?.animateTo(vehicleLocation, currentZoom, 600L, 360f - vehicleBearing)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                Configuration.getInstance().apply {
                    load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
                    userAgentValue = ctx.packageName
                    tileDownloadThreads = 4
                    tileFileSystemCacheMaxBytes = 500L * 1024 * 1024
                    tileFileSystemCacheTrimBytes = 400L * 1024 * 1024
                }

                MapView(ctx).apply {
                    mapViewRef = this
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)

                    controller.setZoom(6.0)
                    controller.setCenter(GeoPoint(39.0, 35.0))
                }
            },
            update = { mapView ->
                mapView.setMapCenterOffset(0, if (showInteractiveHUD) 300 else 0)
                mapView.overlays.clear()

                // 1. Tıklama Olayları Overlay'i
                if (cachedMapEvents == null) {
                    cachedMapEvents = MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            if (!showInteractiveHUD) {
                                clickedEnkazInfo = null
                                showAfadPopUp = false
                            }
                            return true
                        }
                        override fun longPressHelper(p: GeoPoint?): Boolean = false
                    })
                }
                mapView.overlays.add(cachedMapEvents!!)

                // 2. Rotalar
                standardPolyline?.let { mapView.overlays.add(it) }
                safePolyline?.let { mapView.overlays.add(it) }

                // 3. Tehlike Çemberi (DİNAMİK OLARAK TÜM ENKAZLARI KAPSAYACAK ŞEKİLDE HESAPLANDI)
                if (showEnkaz && dangerZoneCenter != null && enkazData.isNotEmpty()) {
                    if (cachedDangerZone == null) {
                        var maxDist = dangerZoneRadius
                        // Bütün enkaz noktalarını tek tek dolaş ve en uzağını bul
                        enkazData.forEach { p ->
                            val dist = dangerZoneCenter!!.distanceToAsDouble(p)
                            if (dist > maxDist) maxDist = dist
                        }
                        // En uzak enkaza %20 ekstra güvenlik payı ekle
                        val finalRadius = maxDist * 1.2

                        cachedDangerZone = Polygon().apply {
                            points = Polygon.pointsAsCircle(dangerZoneCenter, finalRadius)
                            fillPaint.color = AndroidColor.parseColor("#250D47A1")
                            outlinePaint.color = AndroidColor.parseColor("#0D47A1")
                            outlinePaint.strokeWidth = 4f
                        }
                    }
                    mapView.overlays.add(cachedDangerZone!!)
                }

                // 4. Enkaz İşaretleri ve MAVİ PULSING ÇEMBERLER (KÜÇÜLTÜLDÜ)
                if (showEnkaz) {
                    if (cachedEnkazMarkers.isEmpty() && enkazData.isNotEmpty()) {
                        cachedEnkazMarkers = enkazData.map { p ->
                            Marker(mapView).apply {
                                position = p
                                icon = enkazIcon
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                setOnMarkerClickListener { _, _ ->
                                    if (!showInteractiveHUD) {
                                        showAfadPopUp = false
                                        clickedEnkazInfo = enkazDetailsMap[p]
                                        mapView.controller.animateTo(p, 16.0, 800L)
                                    }
                                    true
                                }
                            }
                        }

                        cachedEnkazPulses = enkazData.map { p ->
                            PulsingCircleOverlay(
                                center = p,
                                baseColor = Color(0xFF00BFFF), // Mavi
                                baseRadiusMeters = 40f, // KAPTAN İSTEĞİ: Küçültüldü
                                pulseDurationMs = 1500L
                            )
                        }
                    }
                    mapView.overlays.addAll(cachedEnkazPulses)
                    mapView.overlays.addAll(cachedEnkazMarkers)
                }

                // 5. AFAD İşareti ve KIRMIZI PULSING ÇEMBER (BAYAĞI BÜYÜTÜLDÜ)
                if (showAfad) {
                    if (cachedAfadMarker == null) {
                        cachedAfadMarker = Marker(mapView).apply {
                            position = startGps
                            icon = afadIcon
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            setOnMarkerClickListener { _, _ ->
                                if(!showInteractiveHUD) {
                                    clickedEnkazInfo = null
                                    showAfadPopUp = true
                                }
                                true
                            }
                        }

                        cachedAfadPulse = PulsingCircleOverlay(
                            center = startGps,
                            baseColor = Color.Red, // Kırmızı
                            baseRadiusMeters = 600f, // KAPTAN İSTEĞİ: Bayağı Büyütüldü
                            pulseDurationMs = 2000L
                        )
                    }
                    cachedAfadPulse?.let { mapView.overlays.add(it) }
                    mapView.overlays.add(cachedAfadMarker!!)
                }

                // 6. Otonom Araç İşareti
                if (showInteractiveHUD && vehicleLocation != null) {
                    if (cachedVehicleMarker == null) {
                        cachedVehicleMarker = Marker(mapView).apply {
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            isFlat = false
                            rotation = 0f
                        }
                    }
                    cachedVehicleMarker!!.position = vehicleLocation
                    cachedVehicleMarker!!.icon = if (isSafeRouteActiveHUD) vehicleSafeIcon else vehicleStdIcon
                    mapView.overlays.add(cachedVehicleMarker!!)
                }
            }
        )

        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            RouteLoadingOverlay(isRouting = isRoutingOverlayActive)
        }

        InteractiveNavigationHUD(
            visible = showInteractiveHUD,
            isSafeRoute = isSafeRouteActiveHUD,
            nextTurnDistance = nextTurnDistance,
            totalDistance = totalDistanceRemaining,
            instructionText = hudInstruction,
            maneuverType = hudManeuverType,
            onClose = {
                showInteractiveHUD = false
                standardPolyline = null
                safePolyline = null
                activeRoutePoints = emptyList()
                vehicleLocation = null
                currentTargetGps = null
                currentSafePath = emptyList()

                mapViewRef?.setMapCenterOffset(0, 0)
                mapViewRef?.controller?.animateTo(startGps, 13.0, 1000L, 0f)
            },
            onForwardClick = { advanceVehicle("FORWARD") },
            onLeftClick = { advanceVehicle("LEFT") },
            onRightClick = { advanceVehicle("RIGHT") },
            onZoomIn = { mapViewRef?.controller?.zoomIn() },
            onZoomOut = { mapViewRef?.controller?.zoomOut() }
        )

        if (!showInteractiveHUD) {
            val enterAnim = fadeIn(animationSpec = tween(400, easing = LinearOutSlowInEasing)) +
                    slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(400, easing = LinearOutSlowInEasing)) +
                    scaleIn(initialScale = 0.85f, animationSpec = tween(400, easing = LinearOutSlowInEasing))

            val exitAnim = fadeOut(animationSpec = tween(300, easing = FastOutLinearInEasing)) +
                    slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(300, easing = FastOutLinearInEasing)) +
                    scaleOut(targetScale = 0.85f, animationSpec = tween(300, easing = FastOutLinearInEasing))

            AnimatedVisibility(
                visible = clickedEnkazInfo != null,
                enter = enterAnim,
                exit = exitAnim,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)
            ) {
                clickedEnkazInfo?.let { info ->
                    AstroPopUpContainer(borderColor = RedNeon, onClose = { clickedEnkazInfo = null }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = RedNeon, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "YIKILAN BİNA TESPİTİ", color = RedNeon, fontSize = 16.sp, fontWeight = FontWeight.Black)
                            }
                            AstroDivider()
                            PopUpDataRow(label = "KOORDİNAT", value = "${info.optDouble("lat").toString().take(7)}, ${info.optDouble("lon").toString().take(7)}")
                            PopUpDataRow(label = "MERKEZE UZAKLIK", value = "${info.optString("distance_m")} Metre")

                            AstroDivider()

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF310A31))
                                        .clickable {
                                            currentTargetGps = GeoPoint(info.optDouble("lat"), info.optDouble("lon"))
                                            standardPolyline = null
                                            triggerStandardRoute = true
                                            clickedEnkazInfo = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text("STANDART ROTA ÇİZ", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0D47A1))
                                        .clickable {
                                            currentTargetGps = GeoPoint(info.optDouble("lat"), info.optDouble("lon"))

                                            val coords = mutableListOf<GeoPoint>()
                                            if (info.has("safe_path_coords")) {
                                                val arr = info.getJSONArray("safe_path_coords")
                                                for (i in 0 until arr.length()) {
                                                    val pt = arr.getJSONObject(i)
                                                    coords.add(GeoPoint(pt.getDouble("lat"), pt.getDouble("lon")))
                                                }
                                            }

                                            currentSafePath = coords
                                            safePolyline = null
                                            triggerSafeRoute = true
                                            clickedEnkazInfo = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text("GÜVENLİ ROTA (AI)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                EtaColumn(label = "STANDART YOL", eta = info.optString("eta_standard"), color = Color.White)
                                EtaColumn(label = "GÜVENLİ YOL (AI)", eta = info.optString("eta_safe"), color = CyanNeon)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showAfadPopUp,
                enter = enterAnim,
                exit = exitAnim,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)
            ) {
                AstroPopUpContainer(borderColor = CyanNeon, onClose = { showAfadPopUp = false }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                            AfadIconIllustrative(modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(text = "AFAD BÖLGESİ", color = CyanNeon, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                        AstroDivider()
                        PopUpDataRow(label = "YER ADI", value = "Kahramanmaraş AFAD Merkez")
                        PopUpDataRow(label = "KOORDİNAT", value = "${startGps.latitude}, ${startGps.longitude}")
                    }
                }
            }
        }
    }
}

fun getVehicleDrawable(context: Context, isSafeRoute: Boolean): Drawable {
    val size = 80
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val carColor = if (isSafeRoute) AndroidColor.parseColor("#EF4444") else AndroidColor.parseColor("#22D3EE")

    paint.color = if (isSafeRoute) AndroidColor.parseColor("#33EF4444") else AndroidColor.parseColor("#3322D3EE")
    paint.style = Paint.Style.FILL
    canvas.drawCircle(size / 2f, size / 2f, size / 2.2f, paint)

    paint.color = carColor
    val path = android.graphics.Path().apply {
        moveTo(size / 2f, size * 0.1f)
        lineTo(size * 0.85f, size * 0.8f)
        lineTo(size / 2f, size * 0.65f)
        lineTo(size * 0.15f, size * 0.8f)
        close()
    }

    paint.style = Paint.Style.FILL_AND_STROKE
    paint.strokeWidth = 3f
    paint.strokeJoin = Paint.Join.ROUND
    canvas.drawPath(path, paint)

    return BitmapDrawable(context.resources, bitmap)
}

fun getEnkazMarkerDrawable(context: Context): Drawable {
    val size = 60
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = AndroidColor.parseColor("#4DEF4444")
    paint.style = Paint.Style.FILL
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)

    paint.color = AndroidColor.parseColor("#111827")
    canvas.drawCircle(size / 2f, size / 2f, size / 2.5f, paint)

    paint.color = AndroidColor.parseColor("#EF4444")
    canvas.drawCircle(size / 2f, size / 2f, size / 4f, paint)

    return BitmapDrawable(context.resources, bitmap)
}

fun getAfadMarkerDrawable(context: Context): Drawable {
    val size = 70
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = AndroidColor.parseColor("#4D22D3EE")
    paint.style = Paint.Style.FILL
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)

    paint.color = AndroidColor.parseColor("#111827")
    canvas.drawCircle(size / 2f, size / 2f, size / 2.5f, paint)

    paint.color = AndroidColor.parseColor("#22D3EE")
    canvas.drawCircle(size / 2f, size / 2f, size / 3.5f, paint)

    paint.color = AndroidColor.WHITE
    paint.strokeWidth = 4f
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(size/2f, size/2.8f, size/2f, size - size/2.8f, paint)
    canvas.drawLine(size/2.8f, size/2f, size - size/2.8f, size/2f, paint)

    return BitmapDrawable(context.resources, bitmap)
}

@Composable
fun AfadIconIllustrative(modifier: Modifier = Modifier) {
    val afadBlue = CyanNeon

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val center = Offset(width / 2f, height / 2f)

        drawCircle(color = afadBlue, radius = width / 2.1f, style = Stroke(width = 3.dp.toPx()))
        drawCircle(color = Color.White, radius = width / 2.3f, style = Fill)

        val crescentOuterRadius = width * 0.28f
        val crescentOffset = width * 0.08f

        val crescentPath = Path().apply {
            addOval(Rect(center = center.copy(x = center.x - crescentOffset), radius = crescentOuterRadius))
        }
        val crescentInnerPath = Path().apply {
            addOval(Rect(center = center.copy(x = center.x - crescentOffset * 0.3f), radius = crescentOuterRadius * 0.85f))
        }

        drawPath(path = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, crescentPath, crescentInnerPath), color = RedNeon)

        val starPath = Path()
        val outerRadius = width * 0.14f
        val innerRadius = outerRadius * 0.4f
        val starCenter = center.copy(x = center.x + width * 0.22f, y = center.y - height * 0.02f)

        for (i in 0 until 10) {
            val angle = (Math.PI / 5f) * i - (Math.PI / 2f)
            val radius = if (i % 2 == 0) outerRadius else innerRadius
            val x = starCenter.x + Math.cos(angle).toFloat() * radius
            val y = starCenter.y + Math.sin(angle).toFloat() * radius
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
        drawPath(path = starPath, color = RedNeon)
    }
}

@Composable
fun AstroPopUpContainer(
    borderColor: Color,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .shadow(15.dp, RoundedCornerShape(24.dp), ambientColor = borderColor, spotColor = borderColor)
            .clip(RoundedCornerShape(24.dp))
            .background(DarkPopUpBg)
            .border(2.dp, Brush.verticalGradient(listOf(borderColor, borderColor.copy(alpha = 0.3f))), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-10).dp).size(30.dp).background(DarkPopUpBg.copy(alpha = 0.8f), CircleShape)
        ) {
            Icon(Icons.Default.Close, contentDescription = "Kapat", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
        }
        content()
    }
}

@Composable
fun AstroDivider() {
    Spacer(modifier = Modifier.height(16.dp))
    Box(modifier = Modifier.fillMaxWidth(0.6f).height(1.dp).background(Color.Gray.copy(alpha = 0.3f)))
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
fun PopUpDataRow(label: String, value: String, valueColor: Color = Color.White) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EtaColumn(label: String, eta: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "⏱️", fontSize = 14.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = eta, color = color, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}