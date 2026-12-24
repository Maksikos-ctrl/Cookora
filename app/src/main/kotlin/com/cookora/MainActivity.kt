package com.cookora

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.cookora.domain.repository.RecipeRepository
import com.cookora.platform.Notifications
import com.cookora.ui.CookoraRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Extends AppCompatActivity because per-app languages need it on Android 12 and older. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var recipes: RecipeRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A language change recreates the activity, so this is where new texts are picked up.
        recipes.refreshLanguage()
        Notifications.createChannels(this)
        setContent { CookoraRoot() }
    }
}
