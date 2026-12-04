package com.retrivedmods.wclient.game

import androidx.compose.runtime.mutableStateListOf
import com.retrivedmods.wclient.application.AppContext
import java.io.File

/** Modulos marcados con estrella; se guardan en configs/favorites.txt (uno por linea). */
object Favorites {
    val names = mutableStateListOf<String>()

    fun isFav(name: String) = names.contains(name)

    fun toggle(name: String) {
        if (!names.remove(name)) names.add(name)
        save()
    }

    fun load() {
        val f = file() ?: return
        if (!f.exists()) return
        runCatching {
            names.clear()
            names.addAll(f.readLines().map { it.trim() }.filter { it.isNotEmpty() })
        }
    }

    private fun save() {
        val f = file() ?: return
        runCatching { f.writeText(names.joinToString("\n")) }
    }

    private fun file(): File? {
        if (!AppContext.isInitialized) return null
        val dir = AppContext.instance.filesDir.resolve("configs")
        dir.mkdirs()
        return dir.resolve("favorites.txt")
    }
}
