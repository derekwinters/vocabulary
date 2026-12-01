package com.derekwinters.vocabulary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.derekwinters.vocabulary.ui.VocabularyNavHost
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VocabularyTheme {
                VocabularyNavHost()
            }
        }
    }
}
