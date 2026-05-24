package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.AppDatabase
import com.example.data.DeviceRepository
import com.example.ui.MainAppContainer
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private lateinit var database: AppDatabase
    private lateinit var repository: DeviceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 1. Initialize local SQLite Room Database singleton
        database = AppDatabase.getDatabase(applicationContext)
        
        // 2. Initialize repository coordinating live simulations and alerts
        repository = DeviceRepository(applicationContext, database)

        // 3. System edge-to-edge support with custom secure dynamic themes
        enableEdgeToEdge()

        val sharedPrefs = getSharedPreferences("meowlabs_prefs", Context.MODE_PRIVATE)

        setContent {
            var themePref by remember {
                mutableStateOf(sharedPrefs.getString("theme_pref", "system") ?: "system")
            }

            val isDark = when (themePref) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            MyApplicationTheme(darkTheme = isDark) {
                MainAppContainer(
                    repository = repository,
                    database = database,
                    themePref = themePref,
                    onThemeChange = { newTheme ->
                        themePref = newTheme
                        sharedPrefs.edit().putString("theme_pref", newTheme).apply()
                    }
                )
            }
        }
    }
}
