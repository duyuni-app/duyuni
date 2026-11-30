package com.duyuni.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.duyuni.app.R
import com.duyuni.app.ui.components.AppBackground
import com.duyuni.app.util.LocalStrings

/**
 * Permanent Welcome / Intro Screen displayed on application launch.
 * Displays duyuni_welcome_image.png in a vertically scrollable container.
 * Preserves the image's aspect ratio without distortion or cropping.
 * Remains visible permanently until the user explicitly presses "دخول إلى التطبيق".
 */
@Composable
fun WelcomeScreen(
    onEnterApp: () -> Unit
) {
    val strings = LocalStrings.current

    AppBackground {
        Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF011643))
            .verticalScroll(rememberScrollState())
            .testTag("welcome_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Full-width visual: duyuni_welcome_image.png preserving natural aspect ratio
        Image(
            painter = painterResource(id = R.drawable.duyuni_welcome_image),
            contentDescription = strings.appName,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth()
        )

        // Bottom action area below image
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = onEnterApp,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 450.dp)
                    .heightIn(min = 54.dp)
                    .testTag("welcome_enter_button")
            ) {
                Text(
                    text = strings.buttonEnterApp,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
}
