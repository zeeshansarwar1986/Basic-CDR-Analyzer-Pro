package com.cdr.analyzer.keygen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val EmeraldPrimary = Color(0xFF047857)
private val DeepGreen = Color(0xFF064E3B)
private val BrightEmerald = Color(0xFF10B981)
private val SoftMintBg = Color(0xFFF3FAF6)

// Must match LicenseManager.HMAC_SECRET in :app
private const val HMAC_SECRET = "BCPRO-ZSS-OFFLINE-HMAC-V1-2026-SECRET-KEY-98F4A2"

data class HistoryEntry(val deviceId: String, val tier: String, val key: String, val timestamp: String)

fun generateKey(deviceId: String, tier: String): String {
    val cleanId = deviceId.trim().uppercase().replace(" ", "")
    val cleanTier = if (tier.uppercase() == "STD") "STD" else "PRO"
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(HMAC_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val raw = mac.doFinal("$cleanId|$cleanTier".toByteArray(Charsets.UTF_8))
    val hex = raw.joinToString("") { "%02X".format(it) }
    val prefix = if (cleanTier == "STD") "CDRSTD" else "CDRPRO"
    return "$prefix-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
}

class KeyGenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = EmeraldPrimary,
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD1FAE5),
                    onPrimaryContainer = DeepGreen,
                    background = SoftMintBg,
                    surface = Color.White,
                    surfaceVariant = Color(0xFFE9F5EE),
                    onBackground = Color(0xFF0F241C),
                    onSurface = Color(0xFF0F241C)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    KeyGenScreen()
                }
            }
        }
    }
}

@Composable
private fun KeyGenScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("keygen_history", Context.MODE_PRIVATE) }
    val history = remember {
        mutableStateListOf<HistoryEntry>().apply {
            val saved = prefs.getString("entries", "") ?: ""
            saved.lines().filter { it.isNotBlank() }.forEach { line ->
                val parts = line.split("|")
                if (parts.size == 4) add(HistoryEntry(parts[0], parts[1], parts[2], parts[3]))
            }
        }
    }

    var deviceIdInput by remember { mutableStateOf("") }
    var selectedTier by remember { mutableStateOf("PRO") }
    var generatedKey by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(BrightEmerald, EmeraldPrimary, DeepGreen)))
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("CDR Analyzer KeyGen", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Offline HMAC-SHA256 Developer License Generator", style = MaterialTheme.typography.bodySmall, color = Color(0xFFD1FAE5))
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Client Device ID", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = deviceIdInput,
                        onValueChange = {
                            deviceIdInput = it.uppercase()
                            errorMsg = null
                        },
                        label = { Text("Enter Device ID (CDR-XXXX-XXXX-XXXX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Text("License Tier", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PRO", "STD").forEach { tier ->
                            FilterChip(
                                selected = selectedTier == tier,
                                onClick = { selectedTier = tier },
                                label = { Text(if (tier == "PRO") "PRO (Full)" else "STD (Standard)") }
                            )
                        }
                    }

                    errorMsg?.let { Text(it, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall) }

                    Button(
                        onClick = {
                            val clean = deviceIdInput.trim().uppercase()
                            if (clean.length < 6) {
                                errorMsg = "Please enter a valid Device ID (e.g. CDR-1A2B-3C4D-5E6F)."
                                return@Button
                            }
                            val key = generateKey(clean, selectedTier)
                            generatedKey = key
                            copied = false
                            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                            history.add(0, HistoryEntry(clean, selectedTier, key, ts))
                            prefs.edit()
                                .putString("entries", history.take(30).joinToString("\n") { "${it.deviceId}|${it.tier}|${it.key}|${it.timestamp}" })
                                .apply()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Generate Activation Key")
                    }
                }
            }
        }

        generatedKey?.let { key ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFD1FAE5))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Generated Activation Key ($selectedTier)", style = MaterialTheme.typography.labelMedium, color = DeepGreen, fontWeight = FontWeight.Bold)
                        Text(
                            text = key,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = DeepGreen
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Activation Key", key))
                                    copied = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (copied) "Copied!" else "Copy Key")
                            }
                            Button(
                                onClick = {
                                    val msg = """
                                        Basic CDR Analyzer Pro — Activation Details
                                        Device ID: ${deviceIdInput.trim().uppercase()}
                                        Tier: $selectedTier
                                        Activation Key: $key
                                        
                                        Open the app and paste this key once to activate permanently on your device.
                                    """.trimIndent()
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share Activation Key"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item { Text("Recent Generated Keys", style = MaterialTheme.typography.titleMedium) }
            items(history.take(20)) { h ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(h.deviceId, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Text("${h.tier} • ${h.timestamp}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF335246))
                        }
                        Text(h.key, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
