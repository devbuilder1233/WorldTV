package com.worldtv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.worldtv.app.ui.WorldColors
import com.worldtv.app.ui.WorldTvRoot
import com.worldtv.app.ui.WorldTvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WorldTvApp
        setContent {
            WorldTvTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = WorldColors.Background) {
                    WorldTvRoot(prefs = app.prefs, repository = app.repository)
                }
            }
        }
    }
}
