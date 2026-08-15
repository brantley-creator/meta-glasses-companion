package com.smartglasses.companion.ui.settings

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartglasses.companion.data.AppSettings
import com.smartglasses.companion.ui.theme.Accent
import com.smartglasses.companion.ui.theme.Background
import com.smartglasses.companion.ui.theme.Border
import com.smartglasses.companion.ui.theme.Surface
import com.smartglasses.companion.ui.theme.SurfaceElevated
import com.smartglasses.companion.ui.theme.TextMuted
import com.smartglasses.companion.ui.theme.TextPrimary
import com.smartglasses.companion.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRegisterMetaAi: (Activity) -> Unit,
    onRequestWearableCamera: () -> Unit,
) {
    val context = LocalContext.current
    var url by remember(settings.wsUrl) { mutableStateOf(settings.wsUrl) }
    var token by remember(settings.authToken) { mutableStateOf(settings.authToken) }
    var showToken by remember { mutableStateOf(false) }

    val fieldColors =
        OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent,
            unfocusedBorderColor = Border,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = Accent,
            focusedLabelColor = Accent,
            unfocusedLabelColor = TextSecondary,
        )

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Settings", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(20.dp))

        SectionTitle("Agent")
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("WebSocket URL") },
            placeholder = { Text("wss://your-adapter.example") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true,
        )
        TextButton(onClick = { onUpdate { it.copy(wsUrl = url.trim()) } }) {
            Text("Save URL", color = Accent)
        }
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Auth token") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showToken = !showToken }) {
                    Text(if (showToken) "Hide" else "Show", color = Accent, fontSize = 12.sp)
                }
            },
        )
        TextButton(onClick = { onUpdate { it.copy(authToken = token.trim()) } }) {
            Text("Save token", color = Accent)
        }
        Text(
            "URL and token are both required. The app sends Authorization: Bearer only — never on the query string.",
            color = TextMuted,
            fontSize = 12.sp,
        )

        Spacer(Modifier.height(20.dp))
        SectionTitle("Connection")
        SettingsToggle(
            label = "Auto-reconnect",
            checked = settings.autoReconnect,
            onCheckedChange = { value -> onUpdate { it.copy(autoReconnect = value) } },
        )
        SettingsToggle(
            label = "Phone mic (debug)",
            checked = settings.phoneMicDebug,
            onCheckedChange = { value -> onUpdate { it.copy(phoneMicDebug = value) } },
        )
        Text(
            "Leave this off unless you are testing at a desk without glasses. Sessions fail closed unless the Meta glasses HFP mic is actually routed.",
            color = TextMuted,
            fontSize = 12.sp,
        )

        Spacer(Modifier.height(20.dp))
        SectionTitle("Meta glasses")
        Button(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            },
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Bluetooth settings")
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val activity = context as? Activity ?: return@Button
                onRegisterMetaAi(activity)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Register with Meta AI")
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onRequestWearableCamera,
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Request glasses camera permission")
        }
        Text(
            "Voice uses Bluetooth Hands-Free. Camera needs DAT registration plus a wearable camera grant in Meta AI.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun SettingsToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent),
        )
    }
    Spacer(Modifier.height(8.dp))
}
