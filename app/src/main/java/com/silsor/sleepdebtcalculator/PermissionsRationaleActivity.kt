package com.silsor.sleepdebtcalculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.silsor.sleepdebtcalculator.ui.theme.SleepDebtCalculatorTheme

class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SleepDebtCalculatorTheme {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Dlaczego potrzebujemy Twoich danych?")
                    Text(
                        "Aplikacja Sleep Debt Calculator potrzebuje dostępu do Twoich danych o śnie, " +
                        "aby móc automatycznie obliczać Twój aktualny dług senny na podstawie danych " +
                        "z Twojego zegarka."
                    )
                }
            }
        }
    }
}
