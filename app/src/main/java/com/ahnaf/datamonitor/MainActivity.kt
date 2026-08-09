package com.ahnaf.datamonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.ahnaf.datamonitor.ui.DataMonitorApp
import com.ahnaf.datamonitor.ui.theme.DataMonitorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DataMonitorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    DataMonitorApp()
                }
            }
        }
    }
}
