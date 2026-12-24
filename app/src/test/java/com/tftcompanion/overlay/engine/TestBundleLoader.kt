package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.TftJsonParser
import java.io.File

internal object TestBundleLoader {
    val bundle: TftBundle by lazy {
        val candidates = listOf(File("../data"), File("data"))
        val dir = candidates.firstOrNull { File(it, "tft_static.min.json").exists() }
            ?: error("Không tìm thấy thư mục data/")
        TftBundle(
            staticData = TftJsonParser.parseStatic(File(dir, "tft_static.min.json").readText(Charsets.UTF_8)),
            metaBrain = TftJsonParser.parseMetaBrain(File(dir, "tft_meta_brain.json").readText(Charsets.UTF_8))
        )
    }
}
