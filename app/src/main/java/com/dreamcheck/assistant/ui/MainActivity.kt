package com.dreamcheck.assistant.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dreamcheck.assistant.DreamCheckApplication
import com.dreamcheck.assistant.ui.theme.DreamCheckTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = (application as DreamCheckApplication).appContainer.mainViewModel
        setContent {
            DreamCheckTheme {
                DreamCheckApp(viewModel)
            }
        }
    }
}