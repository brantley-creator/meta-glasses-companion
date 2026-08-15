package com.smartglasses.companion.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartglasses.companion.data.AppSettings
import com.smartglasses.companion.ui.theme.Accent
import com.smartglasses.companion.ui.theme.Background
import com.smartglasses.companion.ui.theme.Border
import com.smartglasses.companion.ui.theme.Success
import com.smartglasses.companion.ui.theme.Surface
import com.smartglasses.companion.ui.theme.SurfaceElevated
import com.smartglasses.companion.ui.theme.TextMuted
import com.smartglasses.companion.ui.theme.TextPrimary
import com.smartglasses.companion.ui.theme.TextSecondary
import com.smartglasses.companion.ui.theme.Warning
import kotlinx.coroutines.delay

private const val SETUP_PROMPT_DOCS =
    "https://github.com/brantley-creator/meta-glasses-companion/blob/main/docs/harnesses/setup-prompt.md"
private const val URL_HINT = "ws://100.x.x.x:7443"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRegisterMetaAi: (Activity) -> Unit,
    onRequestWearableCamera: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var url by remember(settings.wsUrl) { mutableStateOf(settings.wsUrl) }
    var token by remember(settings.authToken) { mutableStateOf(settings.authToken) }
    var showToken by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var saveTick by remember { mutableIntStateOf(0) }
    val trimmedUrl = url.trim()
    val trimmedToken = token.trim()
    val unsaved = trimmedUrl != settings.wsUrl || trimmedToken != settings.authToken

    LaunchedEffect(saveTick) {
        if (saveTick == 0) return@LaunchedEffect
        delay(2_500)
        saveMessage = null
    }

    fun saveConnection() {
        val nextUrl = url.trim()
        val nextToken = token.trim()
        url = nextUrl
        token = nextToken
        onUpdate { it.copy(wsUrl = nextUrl, authToken = nextToken) }
        focusManager.clearFocus()
        saveMessage =
            when {
                nextUrl.isBlank() || nextToken.isBlank() ->
                    "Saved. URL and token are both required to start a session."
                else -> "Connection saved."
            }
        saveTick++
    }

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

        SectionTitle("Adapter connection")
        Text(
            "Paste the sidecar WebSocket URL and adapter token. This phone speaks only the glasses protocol — not OpenClaw, Hermes, or any other harness. Do not use port 18789.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SETUP_PROMPT_DOCS)))
        }) {
            Text("Copy the setup prompt", color = Accent)
        }
        OutlinedTextField(
            value = url,
            onValueChange = {
                url = it
                saveMessage = null
            },
            label = { Text("WebSocket URL") },
            placeholder = { Text(URL_HINT) },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = token,
            onValueChange = {
                token = it
                saveMessage = null
            },
            label = { Text("Adapter auth token") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { saveConnection() }),
            trailingIcon = {
                TextButton(onClick = { showToken = !showToken }) {
                    Text(if (showToken) "Hide" else "Show", color = Accent, fontSize = 12.sp)
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { saveConnection() },
            enabled = unsaved,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Background,
                    disabledContainerColor = SurfaceElevated,
                    disabledContentColor = TextMuted,
                ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(if (unsaved) "Save connection" else "Saved")
        }
        saveMessage?.let { message ->
            Text(
                message,
                color = Success,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (unsaved) {
            Text(
                "Unsaved changes. Tap Save connection, or they will be lost if you leave Settings.",
                color = Warning,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Text(
            "URL and token are both required. The app sends Authorization: Bearer only. Use the sidecar token, not the harness’s own API key.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp),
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
        SectionTitle("Pocket mode")
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
        val power = context.getSystemService(PowerManager::class.java)
        val screenOffAllowed =
            remember(lifecycleState) {
                power.isIgnoringBatteryOptimizations(context.packageName)
            }
        Text(
            if (screenOffAllowed) {
                "Screen-off listening is allowed for this app."
            } else {
                "Android may kill the session when you lock the phone until you allow it below."
            },
            color = if (screenOffAllowed) Success else Warning,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Button(
            onClick = {
                context.startActivitySafely(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}"),
                    ),
                    fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Allow listening with the screen off")
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                context.startActivitySafely(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    ),
                    fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Open Android battery settings")
        }
        Text(
            "First button: system prompt to ignore battery optimizations. Second: this app’s Android page — on Samsung open Battery and set Unrestricted, or add the app under Never sleeping apps.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp),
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
        modifier = Modifier.padding(bottom = 8.dp, top = 4.dp),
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

private fun android.content.Context.startActivitySafely(intent: Intent, fallback: Intent) {
    try {
        startActivity(intent)
    } catch (_: Exception) {
        startActivity(fallback)
    }
}
