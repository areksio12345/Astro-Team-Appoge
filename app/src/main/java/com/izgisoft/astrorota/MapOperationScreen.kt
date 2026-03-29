package com.izgisoft.astrorota

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.util.Calendar
import java.util.Locale

val TechFont = FontFamily.Monospace

@Composable
fun MapOperationScreen() {
    val context = LocalContext.current
    var isSystemActive by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf("TARİH BELİRLENMEDİ") }
    var isDisasterDate by remember { mutableStateOf(false) } // 6 Şubat 2023 Sonrası mı?

    var showCityPicker by remember { mutableStateOf(false) }
    var showDistrictPicker by remember { mutableStateOf(false) }
    var selectedCity by remember { mutableStateOf<String?>(null) }
    var selectedDistrict by remember { mutableStateOf<String?>(null) }

    var mapCenter by remember { mutableStateOf<GeoPoint?>(null) }
    var locationText by remember { mutableStateOf("MEVCUT KONUMU KULLAN") }

    var isScanning by remember { mutableStateOf(false) }
    var scanFinished by remember { mutableStateOf(false) }
    var isRouting by remember { mutableStateOf(false) }

    var afadMarkerActive by remember { mutableStateOf(false) }

    var focusAfadTrigger by remember { mutableIntStateOf(0) }

    val enkazlar = remember { mutableStateListOf<GeoPoint>() }
    val aiSafePath = remember { mutableStateListOf<GeoPoint>() }

    val blurRadius by animateDpAsState(
        targetValue = if (isScanning) 16.dp else 0.dp,
        animationSpec = tween(1200, easing = FastOutSlowInEasing),
        label = "blur"
    )

    val isReadyToScan = selectedDate != "TARİH BELİRLENMEDİ" && selectedCity != null && selectedDistrict != null

    val calendar = Calendar.getInstance()
    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val formattedDay = dayOfMonth.toString().padStart(2, '0')
            val formattedMonth = (month + 1).toString().padStart(2, '0')
            selectedDate = "$formattedDay / $formattedMonth / $year"

            val selectedCalendar = Calendar.getInstance().apply { set(year, month, dayOfMonth) }
            val eqCalendar = Calendar.getInstance().apply { set(2023, 1, 6) }
            isDisasterDate = !selectedCalendar.before(eqCalendar)

            isSystemActive = true
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    fun fetchLocation() {
        locationText = "SİNYAL ARANIYOR..."
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = locationManager.getProviders(true)
            var bestLocation: Location? = null
            for (provider in providers) {
                val l = locationManager.getLastKnownLocation(provider)
                if (l != null && (bestLocation == null || l.accuracy < bestLocation.accuracy)) {
                    bestLocation = l
                }
            }
            if (bestLocation != null) {
                val lat = String.format(java.util.Locale.US, "%.4f", bestLocation.latitude)
                val lon = String.format(java.util.Locale.US, "%.4f", bestLocation.longitude)
                locationText = "LAT:$lat LON:$lon"
            } else {
                locationText = "SİNYAL YOK (GPS AÇIN)"
            }
        } catch (e: Exception) {
            locationText = "SİSTEM HATASI"
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val isGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (isGranted) fetchLocation() else locationText = "ERİŞİM REDDEDİLDİ"
    }

    LaunchedEffect(selectedCity, selectedDistrict) {
        if (selectedCity != null && selectedDistrict != null) {
            withContext(Dispatchers.IO) {
                try {
                    val geocoder = Geocoder(context, Locale("tr", "TR"))
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocationName("$selectedDistrict, $selectedCity, Turkey", 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        withContext(Dispatchers.Main) {
                            mapCenter = GeoPoint(addr.latitude, addr.longitude)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFF4ECD6), Color(0xFF310A31))
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .blur(blurRadius)
                .background(backgroundBrush)
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CanvasSettingsIcon()
                Text(
                    text = "ASTROROTA",
                    fontSize = 30.sp,
                    fontFamily = TechFont,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF310A31)
                )
                CanvasLanguageIcon()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0x45000000))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSystemActive) Color(0xFF310A31) else Color(0xFFE53935))
                                .clickable { datePickerDialog.show() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSystemActive) selectedDate else "KRİTİK: TARİH SEÇİNİZ",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = TechFont,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AnimatedVisibility(visible = isSystemActive) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .border(1.5.dp, Color(0xFF22D3EE), RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x1522D3EE))
                                        .clickable {
                                            val hasPermission = ContextCompat.checkSelfPermission(
                                                context, Manifest.permission.ACCESS_FINE_LOCATION
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPermission) fetchLocation() else locationPermissionLauncher.launch(
                                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                            )
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CanvasGpsIcon(color = Color(0xFF22D3EE))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = locationText,
                                        color = Color(0xFF22D3EE),
                                        fontSize = 12.sp,
                                        fontFamily = TechFont,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LockedButton(text = selectedCity ?: "ŞEHİR SEÇ", isActive = true, modifier = Modifier.weight(1f)) { showCityPicker = true }
                                    LockedButton(text = selectedDistrict ?: "İLÇE SEÇ", isActive = selectedCity != null, modifier = Modifier.weight(1f)) { if (selectedCity != null) showDistrictPicker = true }
                                }
                            }
                        }
                    }

                    // HARİTA ALANI
                    Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))) {
                        if (mapCenter != null || scanFinished) {
                            AstroMapLogic(
                                city = selectedCity,
                                district = selectedDistrict,
                                mapCenter = mapCenter,
                                isDisasterDate = isDisasterDate,
                                showEnkaz = scanFinished && isDisasterDate,
                                enkazData = enkazlar,
                                aiPathData = aiSafePath,
                                showAfad = scanFinished,
                                drawStandard = false, // Artık popup içinden dinamik çizilecek
                                drawSafe = false,     // Artık popup içinden dinamik çizilecek
                                focusAfadTrigger = focusAfadTrigger,
                                onRoutingStatusChange = { isRouting = it }
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if(isSystemActive) "LÜTFEN İL VE İLÇE SEÇİNİZ..." else "SİSTEM TARAMA BEKLİYOR...",
                                    color = Color(0x40FFFFFF),
                                    fontSize = 11.sp,
                                    fontFamily = TechFont,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                )
                            }
                        }

                        // --- GÜNCELLENEN BUTON GİZLEME MANTIĞI ---
                        if (scanFinished && isDisasterDate) {
                            // Sadece "YETKİLİ MERKEZE GİT" butonu kaldı, diğer gereksiz global butonlar tamamen SİLİNDİ!
                            this@Column.AnimatedVisibility(
                                visible = !afadMarkerActive,
                                enter = fadeIn(tween(300)),
                                exit = fadeOut(tween(300)),
                                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFE53935))
                                            .clickable {
                                                afadMarkerActive = true
                                                focusAfadTrigger++
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("YETKİLİ MERKEZE GİT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TARAMA BAŞLAT BUTONU
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
                    .alpha(if (isReadyToScan) 1f else 0.5f),
                contentAlignment = Alignment.Center
            ) {
                AstroButton(
                    text = "TARAMA BAŞLAT",
                    onClick = {
                        if (isReadyToScan) {
                            scanFinished = false
                            afadMarkerActive = false
                            isScanning = true
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = isScanning,
            enter = fadeIn(tween(1200)),
            exit = fadeOut(tween(1200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AstroRotaCombinedIcon()
                    Spacer(modifier = Modifier.height(30.dp))
                    val infiniteTransition = rememberInfiniteTransition(label = "")
                    val scale by infiniteTransition.animateFloat(
                        initialValue = 0.9f,
                        targetValue = 1.1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(800, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = ""
                    )

                    Text(
                        text = "TARAMA YAPILIYOR LÜTFEN BEKLEYİN",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontFamily = TechFont,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.scale(scale)
                    )
                }
            }

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    delay(5000)
                    try {
                        val jsonString = context.assets.open("destruction_data.json").bufferedReader().use { it.readText() }
                        val jsonObject = org.json.JSONObject(jsonString)

                        val enkazArray = jsonObject.getJSONArray("enkazlar")
                        val tempEnkaz = mutableListOf<GeoPoint>()
                        for (i in 0 until enkazArray.length()) {
                            val obj = enkazArray.getJSONObject(i)
                            tempEnkaz.add(GeoPoint(obj.getDouble("lat"), obj.getDouble("lon")))
                        }

                        val pathArray = jsonObject.getJSONArray("ai_path")
                        val tempPath = mutableListOf<GeoPoint>()
                        for (i in 0 until pathArray.length()) {
                            val obj = pathArray.getJSONObject(i)
                            tempPath.add(GeoPoint(obj.getDouble("lat"), obj.getDouble("lon")))
                        }

                        withContext(Dispatchers.Main) {
                            enkazlar.clear()
                            enkazlar.addAll(tempEnkaz)
                            aiSafePath.clear()
                            aiSafePath.addAll(tempPath)
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                isScanning = false
                scanFinished = true
            }
        }

        AnimatedVisibility(
            visible = isRouting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp)
        ) {
            Text(
                text = "UYDUDAN ROTA HESAPLANIYOR...",
                color = Color(0xFF22D3EE),
                fontFamily = TechFont,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                modifier = Modifier.background(Color(0x88000000), RoundedCornerShape(8.dp)).padding(8.dp)
            )
        }

        if (showCityPicker) {
            SelectionDialog(title = "İL SEÇİNİZ", items = TurkeyData.citiesWithDistricts.keys.toList().sorted(), onDismiss = { showCityPicker = false }) { city -> selectedCity = city; selectedDistrict = null; showCityPicker = false }
        }
        if (showDistrictPicker && selectedCity != null) {
            SelectionDialog(title = "$selectedCity İLÇELERİ", items = TurkeyData.citiesWithDistricts[selectedCity] ?: emptyList(), onDismiss = { showDistrictPicker = false }) { district -> selectedDistrict = district; showDistrictPicker = false }
        }
    }
}

@Composable
fun SelectionDialog(title: String, items: List<String>, onDismiss: () -> Unit, onItemSelected: (String) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box(modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.75f).clip(RoundedCornerShape(32.dp)).background(Color(0xFFF4ECD6)).border(2.dp, Color(0xFF310A31).copy(alpha = 0.1f), RoundedCornerShape(32.dp)).padding(20.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                Text(title, fontWeight = FontWeight.Black, color = Color(0xFF310A31), fontSize = 18.sp, fontFamily = TechFont, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(items.size) { index ->
                        val item = items[index]
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF310A31).copy(alpha = 0.08f)).clickable { onItemSelected(item) }.padding(18.dp), contentAlignment = Alignment.Center) {
                            Text(text = item, color = Color(0xFF310A31), fontFamily = TechFont, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockedButton(text: String, isActive: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier = modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (isActive) Color(0x60FFFFFF) else Color(0x20FFFFFF)).clickable(enabled = isActive) { onClick() }, contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isActive) Text("🔒 ", fontSize = 12.sp)
            Text(text = text, color = Color.White, fontSize = 11.sp, fontFamily = TechFont, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun CanvasGpsIcon(color: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        drawCircle(color = color, radius = size.width * 0.15f)
        drawCircle(color = color, radius = size.width * 0.4f, style = Stroke(width = 2.5f))
    }
}

object TurkeyData {
    val citiesWithDistricts = mapOf(
        "ADANA" to listOf("ALADAĞ", "CEYHAN", "ÇUKUROVA", "FEKE", "İMAMOĞLU", "KARAİSALI", "KARATAŞ", "KOZAN", "POZANTI", "SAİMBEYLİ", "SARIÇAM", "SEYHAN", "TUFANBEYLİ", "YUMURTALIK", "YÜREĞİR"),
        "ADIYAMAN" to listOf("MERKEZ", "BESNİ", "ÇELİKHAN", "GERGER", "GÖLBAŞI", "KAHTA", "SAMSAT", "SİNCİK", "TUT"),
        "AFYONKARAHİSAR" to listOf("MERKEZ", "BAŞMAKÇI", "BAYAT", "BOLVADİN", "ÇAY", "ÇOBANLAR", "DAZKIRI", "DİNAR", "EMİRDAĞ", "EVCİLER", "HOCALAR", "İHSANİYE", "İSCEHİSAR", "KIZILÖREN", "SANDIKLI", "SİNANPAŞA", "SULTANDAĞI", "ŞUHUT"),
        "AĞRI" to listOf("MERKEZ", "DİYADİN", "DOĞUBAYAZIT", "ELEŞKİRT", "HAMUR", "PATNOS", "TAŞLIÇAY", "TUTAK"),
        "AMASYA" to listOf("MERKEZ", "GÖYNÜCEK", "GÜMÜŞHACIKÖY", "HAMAMÖZÜ", "MERZİFON", "SULUOVA", "TAŞOVA"),
        "ANKARA" to listOf("AKYURT", "ALTINDAĞ", "AYAŞ", "BALA", "BEYPAZARI", "ÇAMLIDERE", "ÇANKAYA", "ÇUBUK", "ELMADAĞ", "ETİMESGUT", "EVREN", "GÖLBAŞI", "GÜDÜL", "HAYMANA", "KAHRAMANKAZAN", "KALECİK", "KEÇİÖREN", "KIZILCAHAMAM", "MAMAK", "NALLIHAN", "POLATLI", "PURSaklar", "SİNCAN", "ŞEREFLİKOÇHİSAR", "YENİMAHALLE"),
        "ANTALYA" to listOf("AKSEKİ", "AKSU", "ALANYA", "DEMRE", "DÖŞEMEALTI", "ELMALI", "FİNİKE", "GAZİPAŞA", "GÜNDOĞMUŞ", "İBRADI", "KAŞ", "KEMER", "KEPEZ", "KONYAALTI", "KORKUTELİ", "KUMLUCA", "MANAVGAT", "MURATPAŞA", "SERİK"),
        "ARTVİN" to listOf("MERKEZ", "ARDANUÇ", "ARHAVİ", "BORÇKA", "HOPA", "KEMALPAŞA", "MURGUL", "ŞAVŞAT", "YUSUFELİ"),
        "AYDIN" to listOf("BOZDOĞAN", "BUHARKENT", "ÇİNE", "DİDİM", "EFELER", "GERMENCİK", "İNCİRLİOVA", "KARACASU", "KARPUZLU", "KOÇARLI", "KÖŞK", "KUŞADASI", "KUYUCAK", "NAZİLLİ", "SÖKE", "SULTANHİSAR", "YENİPAZAR"),
        "BALIKESİR" to listOf("ALTIEYLÜL", "AYVALIK", "BALYA", "BANDIRMA", "BİGADİÇ", "BURHANİYE", "DURSUNBEY", "EDREMİT", "ERDEK", "GÖMEÇ", "GÖNEN", "HAVRAN", "İVRİNDİ", "KARESİ", "KEPSUT", "MANYAS", "MARMARA", "SAVAŞTEPE", "SINDIRGI", "SUSURLUK"),
        "BİLECİK" to listOf("MERKEZ", "BOZÜYÜK", "GÖLPAZARI", "İNHİSAR", "OSMANELİ", "PAZARYERİ", "SÖĞÜT", "YENİPAZAR"),
        "BİNGÖL" to listOf("MERKEZ", "ADAKLI", "GENÇ", "KARLIOVA", "KİĞI", "SOLHAN", "YAYLADERE", "YEDİSU"),
        "BİTLİS" to listOf("MERKEZ", "ADİLCEVAZ", "AHLAT", "GÜROYMAK", "HİZAN", "MUTKİ", "TATVAN"),
        "BOLU" to listOf("MERKEZ", "DÖRTDİVAN", "GEREDE", "GÖYNÜK", "KIBRISCIK", "MENGEN", "MUDURNU", "SEBEN", "YENİÇAĞA"),
        "BURDUR" to listOf("MERKEZ", "AĞLASUN", "ALTINYAYLA", "BUCAK", "ÇAVDIR", "ÇELTİKÇİ", "GÖLHİSAR", "KARAMANLI", "KEMER", "TEFENNİ", "YEŞİLOVA"),
        "BURSA" to listOf("BÜYÜKORHAN", "GEMLİK", "GÜRSU", "HARMANCIK", "İNEGÖL", "İZNİK", "KARACABEY", "KELES", "KESTEL", "MUDANYA", "MUSTAFAKEMALPAŞA", "NİLÜFER", "ORHANELİ", "ORHANGAZİ", "OSMANGAZİ", "YENİŞEHİR", "YILDIRIM"),
        "ÇANAKKALE" to listOf("MERKEZ", "AYVACIK", "BAYRAMİÇ", "BİGA", "BOZCAADA", "ÇAN", "ECEABAT", "EZİNE", "GELİBOLU", "GÖKÇEADA", "LAPSEKİ", "YENİCE"),
        "ÇANKIRI" to listOf("MERKEZ", "ATKARACALAR", "BAYRAMÖREN", "ÇERKEŞ", "ELDİVAN", "ILGAZ", "KIZILIRMAK", "KORGUN", "KURŞUNLU", "ORTA", "ŞABANÖZÜ", "YAPRAKLI"),
        "ÇORUM" to listOf("MERKEZ", "ALACA", "BAYAT", "BOĞAZKALE", "DODURGA", "İSKİLİP", "KARGI", "LAÇİN", "MECİTÖZÜ", "OĞUZLAR", "ORTAKÖY", "OSMANCIK", "SUNGURLU", "UĞURLUDAĞ"),
        "DENİZLİ" to listOf("ACIPAYAM", "BABADAĞ", "BAKLAN", "BEKİLLİ", "BEYAĞAÇ", "BOZKURT", "BULDAN", "ÇAL", "ÇAMELİ", "ÇARDAK", "ÇİVRİL", "GÜNEY", "HONAZ", "KALE", "MERKEZEFENDİ", "PAMUKKALE", "SARAYKÖY", "SERİNHİSAR", "TAVAS"),
        "DİYARBAKIR" to listOf("BAĞLAR", "BİSMİL", "ÇERMİK", "ÇINAR", "ÇÜNGÜŞ", "DİCLE", "EĞİL", "ERGANİ", "HANİ", "HAZRO", "KAYAPINAR", "KOCAKÖY", "KULP", "LİCE", "SİLVAN", "SUR", "YENİŞEHİR"),
        "EDİRNE" to listOf("MERKEZ", "ENEZ", "HAVSA", "İPSALA", "KEŞAN", "LALAPAŞA", "MERİÇ", "SÜLOĞLU", "UZUNKÖPRÜ"),
        "ELAZIĞ" to listOf("MERKEZ", "AĞIN", "ALACAKAYA", "ARICAK", "BASKİL", "KARAKOÇAN", "KEBAN", "KOVANCILAR", "MADEN", "PALU", "SİVRİCE"),
        "ERZİNCAN" to listOf("MERKEZ", "ÇAYIRLI", "İLİÇ", "KEMAH", "KEMALİYE", "OTLUKBELİ", "REFAHİYE", "TERCAN", "ÜZÜMLÜ"),
        "ERZURUM" to listOf("AŞKALE", "AZİZİYE", "ÇAT", "HINIS", "HORASAN", "İSPİR", "KARAÇOBAN", "KARAYAZI", "KÖPRÜKÖY", "NARMAN", "OLTU", "OLUR", "PALANDÖKEN", "PASİNLER", "PAZARYOLU", "ŞENKAYA", "TEKMAN", "TORTUM", "UZUNDERE", "YAKUTİYE"),
        "ESKİŞEHİR" to listOf("ALPU", "BEYLİKOVA", "ÇİFTELER", "GÜNYÜZÜ", "HAN", "İNÖNÜ", "MAHMUDİYE", "MİHALGAZİ", "MİHALIÇÇIK", "ODUNPAZARI", "SARICAKAYA", "SEYİTGAZİ", "SİVRİHİSAR", "TEPEBAŞI"),
        "GAZİANTEP" to listOf("ARABAN", "İSLAHİYE", "KARKAMIŞ", "NİZİP", "NURDAĞI", "OĞUZELİ", "ŞAHİNBEY", "ŞEHİTKAMİL", "YAVUZELİ"),
        "GİRESUN" to listOf("MERKEZ", "ALUCRA", "BULANCAK", "ÇAMOLUK", "ÇANAKÇI", "DERELİ", "DOĞANKENT", "ESPİYE", "EYNESİL", "GÖRELE", "GÜCE", "KEŞAP", "MUTUBEY", "PİRAZİZ", "ŞEBİNKARAHİSAR", "TİREBOLU", "YAĞLIDERE"),
        "GÜMÜŞHANE" to listOf("MERKEZ", "KELKİT", "KÖSE", "KÜRTÜN", "ŞİRAN", "TORUL"),
        "HAKKARİ" to listOf("MERKEZ", "ÇUKURCA", "DERECİK", "ŞEMDİNLİ", "YÜKSEKOVA"),
        "HATAY" to listOf("ALTINÖZÜ", "ANTAKYA", "ARSUZ", "BELEN", "DEFNE", "DÖRTYOL", "ERZİN", "HASSA", "İSKENDERUN", "KIRIKHAN", "KUMLU", "PAYAS", "REYHANLI", "SAMANDAĞ", "YAYLADAĞI"),
        "ISPARTA" to listOf("MERKEZ", "AKSU", "ATABEY", "EĞİRDİR", "GELENDOST", "GÖNEN", "KEÇİBORLU", "SENİRKENT", "SÜTÇÜLER", "ŞARKİKARAAĞAÇ", "ULUBORLU", "YALVAÇ", "YENİŞARBADEMLİ"),
        "MERSİN" to listOf("AKDENİZ", "ANAMUR", "AYDINCIK", "BOZYAZI", "ÇAMLIYAYLA", "ERDEMLİ", "GÜLNAR", "MEZİTLİ", "MUT", "SİLİFKE", "TARSUS", "TOROSLAR", "YENİŞEHİR"),
        "İSTANBUL" to listOf("ADALAR", "ARNAVUTKÖY", "ATAŞEHİR", "AVCILAR", "BAĞCILAR", "BAHÇELİEVLER", "BAKIRKÖY", "BAŞAKŞEHİR", "BAYRAMPAŞA", "BEŞİKTAŞ", "BEYKOZ", "BEYLİKDÜZÜ", "BEYOĞLU", "BÜYÜKÇEKMECE", "ÇATALCA", "ÇEKMEKÖY", "ESENLER", "ESENYURT", "EYÜPSULTAN", "FATİH", "GAZİOSMANPAŞA", "GÜNGÖREN", "KADIKÖY", "KAĞITHANE", "KARTAL", "KÜÇÜKÇEKMECE", "MALTEPE", "PENDİK", "SANCAKTEPE", "SARIYER", "SİLİVRİ", "SULTANBEYLİ", "SULTANGAZİ", "ŞİLE", "ŞİŞLİ", "TUZLA", "ÜMRANİYE", "ÜSKÜDAR", "ZEYTİNBURNU"),
        "İZMİR" to listOf("ALİAĞA", "BALÇOVA", "BAYINDIR", "BAYRAKLI", "BERGAMA", "BEYDAĞ", "BORNOVA", "BUCA", "ÇEŞME", "ÇİĞLİ", "DİKİLİ", "FOÇA", "GAZİEMİR", "GÜZELBAHÇE", "KARABAĞLAR", "KARABURUN", "KARŞIYAKA", "KEMALPAŞA", "KINIK", "KİRAZ", "KONAK", "MENDERES", "MENEMEN", "NARLIDERE", "ÖDEMİŞ", "SEFERİHİSAR", "SELÇUK", "TİRE", "TORBALI", "URLA"),
        "KARS" to listOf("MERKEZ", "AKYAKA", "ARPAÇAY", "DİGOR", "KAĞIZMAN", "SARIKAMIŞ", "SELİM", "SUSUZ"),
        "KASTAMONU" to listOf("MERKEZ", "ABANA", "AĞLI", "ARAÇ", "AZDAVAY", "BOZKURT", "CİDE", "ÇATALZEYTİN", "DADAY", "DEVREKANİ", "DOĞANYURT", "HANÖNÜ", "İHSANGAZİ", "İNEBOLU", "KÜRE", "PINARBAŞI", "SEYDİLER", "ŞENPAZAR", "TAŞKÖPRÜ", "TOSYA"),
        "KAYSERİ" to listOf("AKKIŞLA", "BÜNYAN", "DEVELİ", "FELAHİYE", "HACILAR", "İNCESU", "KOCASİNAN", "MELİKGAZİ", "ÖZVATAN", "PINARBAŞI", "SARIOĞLAN", "SARIZ", "TALAS", "TOMARZA", "YAHYALI", "YEŞİLHİSAR"),
        "KIRKLARELİ" to listOf("MERKEZ", "BABAESKİ", "DEMİRKÖY", "KOFÇAZ", "LÜLEBURGAZ", "PEHLİVANKÖY", "PINARHİSAR", "VİZE"),
        "KIRŞEHİR" to listOf("MERKEZ", "AKÇAKENT", "AKPINAR", "BOZTEPE", "ÇİÇEKDAĞI", "KAMAN", "MUCUR"),
        "KOCAELİ" to listOf("BAŞİSKELE", "ÇAYIROVA", "DARICA", "DERİNCE", "DİLOVASI", "GEBZE", "GÖLCÜK", "İZMİT", "KANDIRA", "KARAMÜRSEL", "KARTEPE", "KÖRFEZ"),
        "KONYA" to listOf("AHIRLI", "AKÖREN", "AKŞEHİR", "ALTINEKİN", "BEYŞEHİR", "BOZKIR", "CİHANBEYLİ", "ÇELTİK", "ÇUMRA", "DERBENT", "DEREBUCAK", "DOĞANHİSAR", "EMİRGAZİ", "EREĞLİ", "GÜNEYSINIR", "HADİM", "HALKAPINAR", "HÜYÜK", "ILGIN", "KADINHANI", "KARAPINAR", "KARATAY", "KULU", "MERAM", "SARAYÖNÜ", "SELÇUKLU", "SEYDİŞEHİR", "TAŞKENT", "TUZLUKÇU", "YALIHÜYÜK", "YUNAK"),
        "KÜTAHYA" to listOf("MERKEZ", "ALTINTAŞ", "ASLANAPA", "ÇAVDARHİSAR", "DOMANİÇ", "DUMLUPINAR", "EMET", "GEDİZ", "HİSARCIK", "PAZARLAR", "SİMAV", "ŞAPHANE", "TAVŞANLI"),
        "MALATYA" to listOf("AKÇADAĞ", "ARAPGİR", "ARGUVAN", "BATTALGAZİ", "DARENDE", "DOĞANŞEHİR", "DOĞANYOL", "HEKİMHAN", "KALE", "KULUNCAK", "PÜTÜRGE", "YAZIHAN", "YEŞİLYURT"),
        "MANİSA" to listOf("AHMETLİ", "AKHİSAR", "ALAŞEHİR", "DEMİRCİ", "GÖLMARMARA", "GÖRDES", "KIRKAĞAÇ", "KÖPRÜBAŞI", "KULA", "SALİHLİ", "SARIGÖL", "SARUHANLI", "SELENDİ", "SOMA", "ŞEHZADELER", "TURGUTLU", "YUNUSEMRE"),
        "KAHRAMANMARAŞ" to listOf("AFŞİN", "ANDIRIN", "ÇAĞLAYANCERİT", "DULKADİROĞLU", "EKİNÖZÜ", "ELBİSTAN", "GÖKSUN", "NURHAK", "ONİKİŞUBAT", "PAZARCIK", "TÜRKOĞLU"),
        "MARDİN" to listOf("ARTUKLU", "DARGEÇİT", "DERİK", "KIZILTEPE", "MAZIDAĞI", "MİDYAT", "NUSAYBİN", "ÖMERLİ", "SAVUR", "YEŞİLLİ"),
        "MUĞLA" to listOf("BODRUM", "DALAMAN", "DATÇA", "FETHİYE", "KAVAKLIDERE", "KÖYCEĞİZ", "MARMARİS", "MENTEŞE", "MİLAS", "ORTACA", "SEYDİKEMER", "ULA", "YATAĞAN"),
        "MUŞ" to listOf("MERKEZ", "BULANIK", "HASKÖY", "KORKUT", "MALAZGİRT", "VARTO"),
        "NEVŞEHİR" to listOf("MERKEZ", "ACIGÖL", "AVANOS", "DERİNKUYU", "GÜLŞEHİR", "HACIBEKTAŞ", "KOZAKLI", "ÜRGÜP"),
        "NİĞDE" to listOf("MERKEZ", "ALTUNHİSAR", "BOR", "ÇAMARDI", "ÇİFTLİK", "ULUKIŞLA"),
        "ORDU" to listOf("AKKUŞ", "ALTINORDU", "AYBASTI", "ÇAMAŞ", "ÇATALPINAR", "ÇAYBAŞI", "FATSA", "GÖLKÖY", "GÜLYALI", "GÜRGENTEPE", "İKİZCE", "KABADÜZ", "KABATAŞ", "KORGAN", "KUMRU", "MESUDİYE", "PERŞEMBE", "ULUBEY", "ÜNYE"),
        "RİZE" to listOf("MERKEZ", "ARDEŞEN", "ÇAMLIHEMŞİN", "ÇAYELİ", "DEREPAZARI", "FINDIKLI", "GÜNEYSU", "HEMŞİN", "İKİZDERE", "İYİDERE", "KALKANDERE", "PAZAR"),
        "SAKARYA" to listOf("ADAPAZARI", "AKYAZI", "ARİFİYE", "ERENLER", "FERİZLİ", "GEYVE", "HENDEK", "KARAPÜRÇEK", "KARASU", "KAYNARCA", "KOCAALİ", "PAMUKOVA", "SAPANCA", "SERDİVAN", "SÖĞÜTLÜ", "TARAKLI"),
        "SAMSUN" to listOf("19 MAYIS", "ALAÇAM", "ASARCIK", "ATAKUM", "AYVACIK", "BAFRA", "CANİK", "ÇARŞAMBA", "HAVZA", "İLKADIM", "KAVAK", "LADİK", "SALIPAZARI", "TEKKEKÖY", "TERME", "VEZİRKÖPRÜ", "YAKAKENT"),
        "SİİRT" to listOf("MERKEZ", "BAYKAN", "ERUH", "KURTALAN", "PERVARİ", "ŞİRVAN", "TİLLO"),
        "SİNOP" to listOf("MERKEZ", "AYANCIK", "BOYABAT", "DİKMEN", "DURAĞAN", "ERFELEK", "GERZE", "SARAYDÜZÜ", "TÜRKELİ"),
        "SİVAS" to listOf("MERKEZ", "AKINCILAR", "ALTINYAYLA", "DİVRİĞİ", "DOĞANŞAR", "GEMEREK", "GÖLOVA", "GÜRÜN", "HAFİK", "İMRANLI", "KANGAL", "KOYULHİSAR", "SUŞEHRİ", "ŞARKKIŞLA", "ULAŞ", "YILDIZELİ", "ZARA"),
        "TEKİRDAĞ" to listOf("ÇERKEZKÖY", "ÇORLU", "ERGENE", "HAYRABOLU", "KAPAKLI", "MALKARA", "MARMARAEREĞLİSİ", "MURATLI", "SARAY", "SÜLEYMANPAŞA", "ŞARKÖY"),
        "TOKAT" to listOf("MERKEZ", "ALMUS", "ARTOVA", "BAŞÇİFTLİK", "ERBAA", "NİKSAR", "PAZAR", "REŞADİYE", "SULUSARAY", "TURHAL", "YEŞİLYURT", "ZİLE"),
        "TRABZON" to listOf("AKÇAABAT", "ARAKLI", "ARSİN", "BEŞİKDÜZÜ", "ÇARŞIBAŞI", "ÇAYKARA", "DERNEKPAZARI", "DÜZKÖY", "HAYRAT", "KÖPRÜBAŞI", "MAÇKA", "OF", "ORTAHİSAR", "SÜRMENE", "ŞALPAZARI", "TONYA", "VAKFIKEBİR", "YOMRA"),
        "TUNCELİ" to listOf("MERKEZ", "ÇEMİŞGEZEK", "HOZAT", "MAZGİRT", "NAZIMİYE", "OVACIK", "PERTEK", "PÜLÜMÜR"),
        "ŞANLIURFA" to listOf("AKÇAKALE", "BİRECİK", "BOZOVA", "CEYLANPINAR", "EYYÜBİYE", "HALFETİ", "HALİLİYE", "HARRAN", "HİLVAN", "KARAKÖPRÜ", "SİVEREK", "SURUÇ", "VİRANŞEHİR"),
        "UŞAK" to listOf("MERKEZ", "BANAZ", "EŞME", "KARAHALLI", "SİVASLI", "ULUBEY"),
        "VAN" to listOf("BAHÇESARAY", "BAŞKALE", "ÇALDIRAN", "ÇATAK", "EDREMİT", "ERCİŞ", "GEVAŞ", "GÜRPINAR", "İPEKYOLU", "MURADİYE", "ÖZALP", "SARAY", "TUŞBA"),
        "YOZGAT" to listOf("MERKEZ", "AKDAĞMADENİ", "AYDINCIK", "BOĞAZLIYAN", "ÇANDIR", "ÇAYIRALAN", "ÇEKEREK", "KADIŞEHRİ", "SARIKAYA", "SORGUN", "ŞEFAATLİ", "YENİFAKILI", "YERKÖY"),
        "ZONGULDAK" to listOf("MERKEZ", "ALAPLI", "ÇAYCUMA", "DEVREK", "EREĞLİ", "GÖKÇEBEY", "KİLİMLİ", "KOZLU"),
        "AKSARAY" to listOf("MERKEZ", "AĞAÇÖREN", "ESKİL", "GÜLAĞAÇ", "GÜZELYURT", "ORTAKÖY", "SARIYAHŞİ", "SULTANHANI"),
        "BAYBURT" to listOf("MERKEZ", "AYDINTEPE", "DEMİRÖZÜ"),
        "KARAMAN" to listOf("MERKEZ", "AYRANCI", "BAŞYAYLA", "ERMENEK", "KAZIMKARABEKİR", "SARIVELİLER"),
        "KIRIKKALE" to listOf("MERKEZ", "BAHŞILI", "BALIŞEYH", "ÇELEBİ", "DELİCE", "KARAKEÇİLİ", "KESKİN", "SULAKYURT", "YAHŞİHAN"),
        "BATMAN" to listOf("MERKEZ", "BEŞİRİ", "GERCÜŞ", "HASANKEYF", "KOZLUK", "SASON"),
        "ŞIRNAK" to listOf("MERKEZ", "BEYTÜŞŞEBAP", "CİZRE", "GÜÇLÜKONAK", "İDİL", "SİLOPİ", "ULUDERE"),
        "BARTIN" to listOf("MERKEZ", "AMASRA", "KURUCAŞİLE", "ULUS"),
        "ARDAHAN" to listOf("MERKEZ", "ÇILDIR", "DAMAL", "GÖLE", "HANAK", "POSOF"),
        "IĞDIR" to listOf("MERKEZ", "ARALIK", "KARAKOYUNLU", "TUZLUCA"),
        "YALOVA" to listOf("MERKEZ", "ALTINOVA", "ARMUTLU", "ÇINARCIK", "ÇİFTLİK", "TERMAL"),
        "KARABÜK" to listOf("MERKEZ", "EFLANİ", "ESKİPAZAR", "OVACIK", "SAFRANBOLU", "YENİCE"),
        "KİLİS" to listOf("MERKEZ", "ELBEYLİ", "MUSABEYLİ", "POLATELİ"),
        "OSMANİYE" to listOf("MERKEZ", "BAHÇE", "DÜZİÇİ", "HASANBEYLİ", "KADİRLİ", "SUMBAS", "TOPRAKKALE"),
        "DÜZCE" to listOf("MERKEZ", "AKÇAKOCA", "CUMAYERİ", "ÇİLİMLİ", "GÖLYAKA", "GÜMÜŞOVA", "KAYNAŞLI", "YIĞILCA")
    )
}