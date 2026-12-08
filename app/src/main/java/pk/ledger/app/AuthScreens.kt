package pk.ledger.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthScreen(vm: AppViewModel) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        // Ink header with the app mark.
        Column(Modifier.fillMaxWidth().background(Ledger.colors.band).systemBarsPadding().padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 32.dp)) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(LedgerIcons.Khata, null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Ledger", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Khata, cash, bills, stock and staff in one place.", color = Ledger.colors.onBandSoft, fontSize = 15.sp)
        }

        Column(Modifier.padding(24.dp)) {
            Text(if (register) "Create your account" else "Sign in", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            if (register) {
                Field(name, { name = it }, "Your name")
                Field(business, { business = it }, "Business name")
            }
            Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
            OutlinedTextField(
                value = pass, onValueChange = { pass = it },
                label = { Text(if (register) "Password (8 or more characters)" else "Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            SaveButton(if (register) "Create account" else "Sign in", enabled = vm.busy == 0 && phone.isNotBlank() && pass.isNotBlank()) {
                if (register) vm.register(name.trim(), business.trim(), phone.trim(), pass) else vm.login(phone.trim(), pass)
            }
            TextButton(onClick = { register = !register }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                Text(if (register) "I already have an account" else "New here? Create an account")
            }
        }
    }
}

/** 4-digit PIN pad used for unlocking and for setting the PIN. */
@Composable
fun PinPad(title: String, subtitle: String, error: String?, onDone: (String) -> Unit, extra: @Composable () -> Unit = {}) {
    var pin by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(LedgerIcons.Khata, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < pin.length) MaterialTheme.colorScheme.primary else Ledger.colors.rule))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(error ?: " ", color = Ledger.colors.loss, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
        for (row in keys.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                for (k in row) {
                    Box(
                        Modifier.size(72.dp).clip(CircleShape)
                            .background(if (k.isEmpty()) Color.Transparent else MaterialTheme.colorScheme.surface)
                            .clickable(enabled = k.isNotEmpty()) {
                                if (k == "<") pin = pin.dropLast(1)
                                else if (pin.length < 4) {
                                    pin += k
                                    if (pin.length == 4) { val p = pin; pin = ""; onDone(p) }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(if (k == "<") "⌫" else k, fontSize = 26.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
        extra()
    }
}

@Composable
fun LockScreen(vm: AppViewModel) {
    var err by remember { mutableStateOf<String?>(null) }
    PinPad("Enter PIN", vm.bizName, err, onDone = { if (!vm.unlock(it)) err = "Wrong PIN. Try again." }) {
        TextButton(onClick = { vm.setPin(null); vm.logout() }, modifier = Modifier.padding(top = 12.dp)) { Text("Forgot PIN? Sign out") }
    }
}
