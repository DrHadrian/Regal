package com.drhadrian.regal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drhadrian.regal.ui.RegalTheme
import com.drhadrian.regal.ui.Root

class MainActivity : ComponentActivity() {
    private val model: RegalModel by viewModels { viewModelFactory { initializer { RegalModel(PhoneStore(applicationContext), Catalogue()) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // With the three-button navigation, too, our own bar reaches down to the edge.
        window.isNavigationBarContrastEnforced = false
        setContent { RegalTheme { Root(model) } }
    }
}
