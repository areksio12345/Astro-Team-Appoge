package com.izgisoft.astrorota

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// --- 1. GELİŞMİŞ ROTA HESAPLAMA EKRANI (RADAR UI) ---
@Composable
fun RouteLoadingOverlay(isRouting: Boolean) {
    AnimatedVisibility(
        visible = isRouting,
        enter = fadeIn(tween(400)) + scaleIn(initialScale = 0.8f),
        exit = fadeOut(tween(400)) + scaleOut(targetScale = 0.8f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 60.dp)
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "")
        val glowAlpha by infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = LinearOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ), label = ""
        )

        Box(
            modifier = Modifier
                .shadow(25.dp, RoundedCornerShape(16.dp), ambientColor = CyanNeon, spotColor = CyanNeon)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xE6111827))
                .border(2.dp, CyanNeon.copy(alpha = glowAlpha), RoundedCornerShape(16.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SatelliteAlt,
                    contentDescription = null,
                    tint = CyanNeon.copy(alpha = glowAlpha),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "UYDU BAĞLANTISI AKTİF",
                        color = CyanNeon,
                        fontFamily = TechFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Kılcal Koridor ve Asfalt Verisi İndiriliyor...",
                        color = Color.LightGray,
                        fontFamily = TechFont,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

// --- 2. İNTERAKTİF 3D NAVİGASYON MANEVRA PANELİ (HUD KOKPİT) ---
@Composable
fun InteractiveNavigationHUD(
    visible: Boolean,
    isSafeRoute: Boolean,
    nextTurnDistance: Int,
    totalDistance: Int,
    instructionText: String,
    maneuverType: Int,
    onClose: () -> Unit,
    onForwardClick: () -> Unit,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {}
) {
    val themeColor = if (isSafeRoute) CyanNeon else RedNeon
    val bgGradient = if (isSafeRoute) {
        listOf(Color(0xE60D47A1), Color(0xE6111827))
    } else {
        listOf(Color(0xE65C0000), Color(0xE6111827))
    }

    // --- DİNAMİK ETA VE BİLGİ MATEMATİĞİ (PYTHON İLE TAM SENKRONİZE EDİLDİ) ---
    // Python analiz.py'deki yeni gerçekçi hızlarla birebir aynı:
    val speedMpm = if (isSafeRoute) 300.0 else 100.0

    // Python'daki hazırlık/gecikme payı (+8 ve +12 dakika).
    // UX Açısından: Araç hedefe 500 metreden yakınlaştıkça bu pay erir, böylece ETA hedefe varıldığında kusursuzca 0'a iner.
    val basePrepTime = if (isSafeRoute) 8 else 12
    val dynamicPrep = if (totalDistance > 500) basePrepTime else (basePrepTime * (totalDistance / 500f)).toInt()

    val etaMinutes = if (totalDistance > 20) {
        maxOf(1, (totalDistance / speedMpm).toInt() + dynamicPrep)
    } else {
        0
    }

    val formattedTotal = if (totalDistance >= 1000) {
        String.format(java.util.Locale.US, "%.1f KM", totalDistance / 1000f)
    } else {
        "$totalDistance M"
    }

    val distanceSuffix = if (maneuverType == 1 || maneuverType == 2 || maneuverType == 26) "METRE BOYUNCA" else "METRE SONRA"

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {

            // --- ÜST ANA PANEL (SADECE VİRAJ BİLGİSİ) ---
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .shadow(15.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(bgGradient))
                    .border(1.5.dp, themeColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(themeColor.copy(alpha = 0.15f))
                                .border(1.dp, themeColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = getManeuverIcon(maneuverType),
                                contentDescription = "Manevra",
                                tint = themeColor,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "$nextTurnDistance",
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = TechFont
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = distanceSuffix,
                                    color = themeColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = TechFont,
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                            Text(
                                text = instructionText,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = TechFont,
                                maxLines = 2,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.1f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Sürüşü Bitir",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // --- DİNAMİK ETA VE YAKINLAŞTIRMA BUTONLARI ---
            if (totalDistance > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 115.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    // SOL KISIM: Kalan Yol ve Altındaki Zoom Butonları
                    Column(horizontalAlignment = Alignment.Start) {
                        // Kalan Yol Paneli
                        Box(
                            modifier = Modifier
                                .shadow(8.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xE6111827))
                                .border(1.dp, themeColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "📍 KALAN YOL: $formattedTotal",
                                color = Color.White,
                                fontFamily = TechFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ZoomButton(icon = Icons.Default.Add, color = themeColor, onClick = onZoomIn)
                            ZoomButton(icon = Icons.Default.Remove, color = themeColor, onClick = onZoomOut)
                        }
                    }

                    // SAĞ KISIM: Dinamik ETA (Tahmini Varış Süresi)
                    Box(
                        modifier = Modifier
                            .shadow(8.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xE6111827))
                            .border(1.dp, themeColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "⏱️ VARIŞ: $etaMinutes DK",
                            color = Color.White,
                            fontFamily = TechFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // --- ALT PANEL (D-PAD KONTROLLERİ) ---
            if (totalDistance > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp)
                        .fillMaxWidth(0.75f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DirectionButton(
                        text = "SOLA DÖN",
                        icon = Icons.Default.TurnLeft,
                        color = themeColor,
                        onClick = onLeftClick
                    )

                    DirectionButton(
                        text = "İLERİ",
                        icon = Icons.Default.KeyboardDoubleArrowUp,
                        color = Color.White,
                        isLarge = true,
                        onClick = onForwardClick
                    )

                    DirectionButton(
                        text = "SAĞA DÖN",
                        icon = Icons.Default.TurnRight,
                        color = themeColor,
                        onClick = onRightClick
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF166534))
                        .border(2.dp, Color(0xFF4ADE80), RoundedCornerShape(12.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "HEDEFE VARILDI.\nOPERASYON BAŞLIYOR.",
                        color = Color.White,
                        fontFamily = TechFont,
                        fontWeight = FontWeight.Black,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

// Şık ve Askeri Görünümlü Yön Butonları
@Composable
fun DirectionButton(
    text: String,
    icon: ImageVector,
    color: Color,
    isLarge: Boolean = false,
    onClick: () -> Unit
) {
    val buttonSize = if (isLarge) 60.dp else 45.dp
    val iconSize = if (isLarge) 32.dp else 24.dp
    val fontSize = if (isLarge) 10.sp else 9.sp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .shadow(if (isLarge) 10.dp else 6.dp, CircleShape, spotColor = color)
                .clip(CircleShape)
                .background(Color(0xE6111827))
                .border(if (isLarge) 2.dp else 1.5.dp, color.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = color,
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = text,
            color = Color.Red,
            fontFamily = TechFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 12.sp
        )
    }
}

@Composable
fun ZoomButton(
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .shadow(6.dp, CircleShape, spotColor = color)
            .clip(CircleShape)
            .background(Color(0xE6111827))
            .border(1.5.dp, color.copy(alpha = 0.6f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Zoom",
            tint = color,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun getManeuverIcon(maneuverType: Int): ImageVector {
    return when (maneuverType) {
        1, 2 -> Icons.Default.ArrowUpward
        3, 7 -> Icons.Default.TurnLeft
        4, 8 -> Icons.Default.TurnRight
        5 -> Icons.Default.KeyboardDoubleArrowLeft
        6 -> Icons.Default.KeyboardDoubleArrowRight
        24, 27, 28, 29, 30, 31, 32, 33, 34 -> Icons.Default.Sync
        26 -> Icons.Default.Place
        else -> Icons.Default.ArrowUpward
    }
}