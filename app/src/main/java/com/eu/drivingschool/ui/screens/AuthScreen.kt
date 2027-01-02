package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.eu.drivingschool.ui.motion.liquid
import com.eu.drivingschool.ui.motion.rememberLiquidSwap
import com.eu.drivingschool.ui.motion.ActionButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.eu.drivingschool.R
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.GateState

@Composable
fun AuthScreen(state: GateState.SignedOut, onSignIn: (String, String) -> Unit, onSignUp: (String, String) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    // Not saveable: the password should never be written to saved instance state.
    var password by remember { mutableStateOf("") }

    val swap = rememberLiquidSwap()
    Column(
        modifier = Modifier.fillMaxSize().liquid(swap).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Header(creating)
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (creating) "Create account" else "Sign in", style = MaterialTheme.typography.headlineSmall)
            Text("Students: use the email you gave the school to open your course videos.")
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ActionButton(
                if (state.busy) "Please wait..." else if (creating) "Create account" else "Sign in",
                onClick = { if (creating) onSignUp(email, password) else onSignIn(email, password) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = { swap.play { creating = !creating } }) {
                Text(if (creating) "I already have an account" else "Create an account")
            }
        }
    }
}

/** The blue welcome panel with its wavy edge and glass balls. */
@Composable
private fun Header(creating: Boolean) {
    Box(Modifier.fillMaxWidth().height(220.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val panel = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.72f)
                cubicTo(w * 0.70f, h * 1.08f, w * 0.36f, h * 0.70f, 0f, h * 0.92f)
                close()
            }
            drawPath(panel, Brush.verticalGradient(listOf(Color(0xFF2458C7), Color(0xFF0A2F80))))
            listOf(Triple(0.82f, 0.38f, 0.17f), Triple(0.05f, 0.04f, 0.13f), Triple(0.62f, 0.82f, 0.05f)).forEach { (x, y, r) ->
                val at = Offset(w * x, h * y)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF7FA6F5), Color(0xFF123C96)),
                        center = at - Offset(w * r * 0.35f, w * r * 0.35f),
                        radius = w * r * 1.6f,
                    ),
                    radius = w * r,
                    center = at,
                )
            }
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(
                painter = painterResource(R.drawable.eu_logo),
                contentDescription = "E&U Driving School logo",
                modifier = Modifier.size(52.dp).clip(MaterialTheme.shapes.small).background(Color.White).padding(5.dp),
            )
            Text(
                if (creating) "HELLO, FRIEND" else "WELCOME BACK",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Text(if (creating) "Start your driving journey" else "Drive with confidence", color = Color.White.copy(alpha = 0.85f))
        }
    }
}
