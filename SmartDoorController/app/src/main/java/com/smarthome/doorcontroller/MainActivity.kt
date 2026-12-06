package com.smarthome.doorcontroller

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.smarthome.doorcontroller.ui.SmartDoorApp
import com.smarthome.doorcontroller.ui.SmartHomeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DoorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so keep the system bar icons light regardless of the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            SmartHomeTheme {
                SmartDoorApp(viewModel)
            }
        }
    }
}
