package com.mwatch.watch

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

class MainActivity : ComponentActivity() {

    private val audioHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WatchTelemetry.registerPassiveSensors(this)
        LocationPollService.start(this)

        val autoSendLocation = intent?.getBooleanExtra(EXTRA_SEND_LOCATION, false) == true
        if (autoSendLocation) {
            intent?.removeExtra(EXTRA_SEND_LOCATION)
        }

        intent?.getStringExtra(EXTRA_CALL_NUMBER)?.let { number ->
            intent.removeExtra(EXTRA_CALL_NUMBER)
            callNumber(number)
        }

        setContent {
            MaterialTheme {
                val initialPage = if (autoSendLocation) 1 else 0
                val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 3 })
                var gpsStatus by remember {
                    mutableStateOf(
                        if (autoSendLocation) "Envoi de la position…"
                        else LocationReporter.lastStatus
                    )
                }
                var telemetry by remember { mutableStateOf(WatchTelemetry.snapshot(this@MainActivity)) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { /* Permissions gérées */ }

                LaunchedEffect(Unit) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.ANSWER_PHONE_CALLS,
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACTIVITY_RECOGNITION
                        )
                    )
                    if (autoSendLocation) {
                        LocationReporter.sendCurrentLocation(this@MainActivity) { msg ->
                            runOnUiThread {
                                gpsStatus = msg
                                telemetry = WatchTelemetry.snapshot(this@MainActivity)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (page) {
                            0 -> EmergencyScreen(
                                onCallJoseph = { callNumber(BuildConfig.GUARDIAN_NUMBER) },
                                onCallBureau = { callNumber(BuildConfig.OFFICE_NUMBER) }
                            )
                            1 -> LocationScreen(
                                status = gpsStatus,
                                onSendLocation = {
                                    gpsStatus = "Localisation…"
                                    LocationReporter.sendCurrentLocation(this@MainActivity) { msg ->
                                        runOnUiThread {
                                            gpsStatus = msg
                                            telemetry = WatchTelemetry.snapshot(this@MainActivity)
                                        }
                                    }
                                }
                            )
                            2 -> StatusScreen(
                                telemetry = telemetry,
                                onRefresh = { telemetry = WatchTelemetry.snapshot(this@MainActivity) }
                            )
                        }
                    }

                    // Indicateurs de page discrets en bas
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(3) { idx ->
                            Box(
                                modifier = Modifier
                                    .size(if (pagerState.currentPage == idx) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (pagerState.currentPage == idx) Color.White
                                        else Color(0xFF475569)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun callNumber(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$phoneNumber")
        }
        startActivity(intent)
        // Force systématiquement le haut-parleur de la montre pour les appels sortants
        CallAudioHelper.forceWatchSpeaker(this)
        audioHandler.postDelayed({ CallAudioHelper.forceWatchSpeaker(this) }, 1_200L)
        audioHandler.postDelayed({ CallAudioHelper.forceWatchSpeaker(this) }, 2_500L)
    }

    companion object {
        const val EXTRA_CALL_NUMBER = "call_number"
        const val EXTRA_SEND_LOCATION = "send_location"
    }
}

@Composable
private fun EmergencyScreen(onCallJoseph: () -> Unit, onCallBureau: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Button(
            onClick = onCallJoseph,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = Color(0xFFDC2626),
                contentColor = Color.White
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.joseph_zacharie),
                    contentDescription = "Joseph Zacharie",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("🚨 URGENCE", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Joseph · 06 63 14 42 69", fontSize = 9.sp, color = Color(0xFFFEE2E2))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onCallBureau,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = Color(0xFF2563EB),
                contentColor = Color.White
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📞 BUREAU", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("06 99 94 51 52", fontSize = 9.sp)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Décrochage auto : 4 sonneries",
            color = Color(0xFF94A3B8),
            fontSize = 9.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LocationScreen(status: String, onSendLocation: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "LOCALISATION",
            color = Color(0xFF2DD4BF),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onSendLocation,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = Color(0xFF0F766E),
                contentColor = Color.White
            )
        ) {
            Text("📍 ENVOYER MA POSITION", fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = status,
            color = Color.White,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Auto : 5 min (07h–22h)",
            color = Color(0xFF94A3B8),
            fontSize = 9.sp,
            textAlign = TextAlign.Center
        )
        LocationReporter.lastAccuracyM?.let {
            Text(
                text = "Précision : ${it} m · ${LocationReporter.lastSentTime}",
                color = Color(0xFF64748B),
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun StatusScreen(telemetry: WatchTelemetrySnapshot, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "ÉTAT & CAPTEURS",
            color = Color(0xFF38BDF8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        val charge = if (telemetry.isCharging == true) " ⚡" else ""
        Text("Batterie : ${telemetry.batteryPct ?: "—"} %$charge", color = Color.White, fontSize = 12.sp)
        Text("Temp. : ${telemetry.batteryTempC?.let { "%.1f °C".format(it) } ?: "—"}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
        Text("Réseau : ${telemetry.networkType}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
        Text(
            "Poignet : ${when (telemetry.wearDetected) { true -> "Portée"; false -> "Posée"; null -> "—" }}",
            color = Color(0xFFCBD5E1),
            fontSize = 11.sp
        )
        Text("Pas : ${telemetry.stepsToday ?: "—"}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onRefresh,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(30.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = Color(0xFF334155),
                contentColor = Color.White
            )
        ) {
            Text("Actualiser", fontSize = 10.sp)
        }
    }
}
