package com.jmdargere.ticketsmart

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.jmdargere.ticketsmart.ui.App
import com.jmdargere.ticketsmart.ui.TicketSmartTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.jmdargere.ticketsmart.ui.Tr.langue = vm.reglages.langue.ifBlank { if (java.util.Locale.getDefault().language == "th") "th" else "fr" }
        setContent { TicketSmartTheme { App(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.verifierMaj()
    }
}
