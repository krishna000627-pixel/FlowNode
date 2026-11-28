package com.krishna.flownode

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.krishna.flownode.ui.FlowNodeRoot
import com.krishna.flownode.ui.theme.FlowNodeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FlowNodeTheme {
                FlowNodeRoot()
            }
        }
    }
}
