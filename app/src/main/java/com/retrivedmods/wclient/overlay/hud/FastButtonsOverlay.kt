package com.retrivedmods.wclient.overlay.hud

import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrivedmods.wclient.game.module.misc.FastCommands
import com.retrivedmods.wclient.overlay.OverlayManager
import com.retrivedmods.wclient.overlay.OverlayWindow

/** Botones en pantalla para los comandos rapidos: un toque y se envia al chat/servidor sin abrir el chat. */
class FastButtonsOverlay : OverlayWindow() {

    private val _layoutParams by lazy {
        super.layoutParams.apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 160
        }
    }

    override val layoutParams: WindowManager.LayoutParams
        get() = _layoutParams

    private var onSend: ((String) -> Unit)? = null
    private var maxButtons by mutableStateOf(6)
    private var textSize by mutableStateOf(14)

    companion object {
        val instance by lazy { FastButtonsOverlay() }
        private var shown = false

        fun setEnabled(enabled: Boolean) {
            if (enabled == shown) return
            shown = enabled
            try {
                if (enabled) OverlayManager.showOverlayWindow(instance)
                else OverlayManager.dismissOverlayWindow(instance)
            } catch (_: Exception) {}
        }

        fun configure(max: Int, size: Int, sender: (String) -> Unit) {
            instance.maxButtons = max
            instance.textSize = size
            instance.onSend = sender
        }
    }

    @Composable
    override fun Content() {
        FastCommands.load()
        val rev = FastCommands.rev // lectura para recomponer al cambiar la lista
        val entries = FastCommands.map.entries.take(maxButtons).map { it.key to it.value }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(0.dp)
        ) {
            // asa para mover el grupo de botones
            Box(
                modifier = Modifier
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .pointerInput(rev) {
                        detectDragGestures { _, drag ->
                            _layoutParams.x += drag.x.toInt()
                            _layoutParams.y += drag.y.toInt()
                            try { windowManager.updateViewLayout(composeView, _layoutParams) } catch (_: Exception) {}
                        }
                    }
            ) { Text("✥", color = Color(0xFFC0C6CF), fontSize = textSize.sp) }

            entries.forEach { (key, text) ->
                Box(
                    modifier = Modifier
                        .background(Color(0xCC1B1D22), RoundedCornerShape(8.dp))
                        .clickable { onSend?.invoke(text) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(key.uppercase(), color = Color(0xFFE6E8EC), fontSize = textSize.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
