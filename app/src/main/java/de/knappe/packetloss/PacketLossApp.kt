package de.knappe.packetloss

import android.app.Application
import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.FileStore
import java.io.File

/** Hält die Engine über Konfigurationswechsel (Drehen, Dunkelmodus) hinweg. */
class PacketLossApp : Application() {
    @Volatile private var engine: Engine? = null

    /** Lädt Inhalte aus assets/content/<quelle>/ und den Lernstand aus dem App-Speicher (einmal pro Prozess). */
    fun engine(): Engine = engine ?: synchronized(this) {
        engine ?: run {
            val ids = assets.list("content")?.toList() ?: emptyList()
            val content = Content.load({ p -> assets.open("content/$p").use { it.readBytes().toString(Charsets.UTF_8) } }, ids, BuildConfig.VERSION_NAME)
            Engine(content, FileStore(File(filesDir, "learning"))).also { engine = it }
        }
    }
}
