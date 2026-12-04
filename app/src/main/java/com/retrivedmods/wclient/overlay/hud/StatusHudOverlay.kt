package com.retrivedmods.wclient.overlay.hud

import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrivedmods.wclient.overlay.OverlayManager
import com.retrivedmods.wclient.overlay.OverlayWindow

/** Panel abajo a la izquierda: vida, armadura (con durabilidad) y totems. Solo lectura, no bloquea toques. */
class StatusHudOverlay : OverlayWindow() {

    data class Row(val text: String, val color: Color)

    private val _layoutParams by lazy {
        super.layoutParams.apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.BOTTOM or Gravity.START
            x = 24
            y = 24
        }
    }

    override val layoutParams: WindowManager.LayoutParams
        get() = _layoutParams

    private var rows by mutableStateOf<List<Row>>(emptyList())

    companion object {
        val instance by lazy { StatusHudOverlay() }
        private var shown = false

        fun setEnabled(enabled: Boolean) {
            if (enabled == shown) return
            shown = enabled
            try {
                if (enabled) OverlayManager.showOverlayWindow(instance)
                else OverlayManager.dismissOverlayWindow(instance)
            } catch (_: Exception) {}
        }

        fun update(rows: List<Row>) { instance.rows = rows }
    }

    @Composable
    override fun Content() {
        val list = rows
        if (list.isEmpty()) return
        Column(
            modifier = Modifier
                .background(Color(0x99000000), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            list.forEach {
                Text(it.text, color = it.color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
