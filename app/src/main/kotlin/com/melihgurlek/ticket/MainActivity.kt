package com.melihgurlek.ticket

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.melihgurlek.ticket.ui.App
import com.melihgurlek.ticket.ui.TicketModel

class MainActivity : ComponentActivity() {
    private val model by viewModels<TicketModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { App(model) }
    }

    override fun onStart() {
        super.onStart()
        model.onStart()
    }
}
