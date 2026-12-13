package com.mwatch.watch

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
                var status by remember {
                    mutableStateOf(
                        if (autoSendLocation) "Envoi de la position…"
                        else "Auto : ${BuildConfig.RINGS_BEFORE_ANSWER} sonneries"
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { /* Permissions accordées/refusées par l'utilisateur */ }

                LaunchedEffect(Unit) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.ANSWER_PHONE_CALLS,
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                    if (autoSendLocation) {
                        LocationReporter.sendCurrentLocation(this@MainActivity) { msg ->
                            runOnUiThread { status = msg }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Bouton principal URGENCE (rouge haute visibilité + photo Joseph)
                    Button(
                        onClick = { callNumber(BuildConfig.GUARDIAN_NUMBER) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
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
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "🚨 URGENCE JOSEPH",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "06 63 14 42 69",
                                    fontSize = 9.sp,
                                    color = Color(0xFFFEE2E2)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Contact secondaire : Bureau
                    Button(
                        onClick = { callNumber(BuildConfig.OFFICE_NUMBER) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = Color(0xFF2563EB),
                            contentColor = Color.White
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "📞 BUREAU",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "06 99 94 51 52",
                                fontSize = 9.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Menu Localisation bien séparé
                    Button(
                        onClick = {
                            status = "Localisation…"
                            LocationReporter.sendCurrentLocation(this@MainActivity) { msg ->
                                runOnUiThread { status = msg }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(36.dp),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = Color(0xFF0F766E),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = "📍 ENVOYER POSITION",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = status,
                        color = Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    private fun callNumber(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$phoneNumber")
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_CALL_NUMBER = "call_number"
        const val EXTRA_SEND_LOCATION = "send_location"
    }
}
