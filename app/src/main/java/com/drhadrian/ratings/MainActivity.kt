package com.drhadrian.ratings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drhadrian.ratings.ui.RatingsTheme
import com.drhadrian.ratings.ui.Root

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels { viewModelFactory { initializer { AppModel(PhoneStore(applicationContext), catalogue()) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // With the three-button navigation, too, our own bar reaches down to the edge.
        window.isNavigationBarContrastEnforced = false
        setContent { RatingsTheme { Root(model) } }
    }
}

/** Films come from TMDB when the build was given a key, and otherwise from Wikipedia. */
private fun catalogue(): Catalogue {
    val web = Web()
    val pause = 1_100L
    val films = listOfNotNull(BuildConfig.TMDB_TOKEN.takeIf { it.isNotBlank() }?.let { Tmdb(web, "https://api.themoviedb.org", it, pause) }, Wikipedia(web, "https://en.wikipedia.org", pause))
    return Catalogue(
        listOf(
            listOf(Deezer(web, "https://api.deezer.com", pause), Apple(web, "https://itunes.apple.com", pause)),
            films,
            listOf(TvMaze(web, "https://api.tvmaze.com", pause)),
        ),
    )
}
