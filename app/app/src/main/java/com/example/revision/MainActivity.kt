package com.example.revision

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.example.revision.data.repository.RevisionRepository
import com.example.revision.data.saf.ZipManager
import com.example.revision.debug.LanLogStreamer
import com.example.revision.ui.navigation.RevisionNavGraph
import com.example.revision.ui.theme.RevisionTheme
import com.example.revision.ui.viewmodels.RevisionViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanLogStreamer.start(applicationContext)

        val repository = RevisionRepository(filesDir)
        val zipManager = ZipManager(applicationContext)
        val viewModel = RevisionViewModel(repository, zipManager)
        viewModel.initialize(applicationContext)

        setContent {
            val isDarkTheme by viewModel.isDarkTheme.collectAsState()
            RevisionTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    RevisionNavGraph(
                        navController = navController,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}