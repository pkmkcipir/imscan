package com.imanmn.imscan.data

import java.util.UUID

enum class EnhancementPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    FLATBED_SCAN(
        id = "flatbed",
        label = "Mesin Scan",
        shortLabel = "Mesin Scan",
        description = "Kertas putih bersih & teks tajam seperti mesin scanner"
    ),
    AUTO_CLEAR(
        id = "auto_clear",
        label = "Jernih Pro",
        shortLabel = "Jernih Pro",
        description = "Hapus bayangan & pertajam teks secara natural"
    ),
    CRISP_BW(
        id = "crisp_bw",
        label = "Dokumen H/P",
        shortLabel = "Hitam Putih",
        description = "Hitam putih kontras tinggi untuk cetak & fotokopi"
    ),
    GRAYSCALE_PRINT(
        id = "grayscale",
        label = "Abu-abu Cetak",
        shortLabel = "Abu-abu",
        description = "Kontras cetak halus untuk struk & kontrak"
    ),
    VIVID_COLOR(
        id = "vivid",
        label = "Warna Cerah",
        shortLabel = "Warna Cerah",
        description = "Ideal untuk KTP, ijazah & stempel warna"
    ),
    ORIGINAL(
        id = "original",
        label = "Asli",
        shortLabel = "Asli",
        description = "Tanpa filter warna, hanya diluruskan"
    );

    companion object {
        fun fromId(id: String): EnhancementPreset =
            entries.firstOrNull { it.id == id } ?: FLATBED_SCAN
    }
}

data class EnhancementParams(
    val preset: EnhancementPreset = EnhancementPreset.FLATBED_SCAN,
    val brightness: Float = 0f,       // -40f .. +40f
    val contrast: Float = 16f,        // -40f .. +50f
    val sharpness: Float = 72f,       // 0f .. 100f
    val shadowRemoval: Float = 88f    // 0f .. 100f
)

data class NormalizedPoint(
    val x: Float, // 0f .. 1f
    val y: Float  // 0f .. 1f
)

data class QuadCorners(
    val topLeft: NormalizedPoint = NormalizedPoint(0.06f, 0.06f),
    val topRight: NormalizedPoint = NormalizedPoint(0.94f, 0.06f),
    val bottomRight: NormalizedPoint = NormalizedPoint(0.94f, 0.94f),
    val bottomLeft: NormalizedPoint = NormalizedPoint(0.06f, 0.94f)
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    companion object {
        val FULL = QuadCorners(
            NormalizedPoint(0f, 0f),
            NormalizedPoint(1f, 0f),
            NormalizedPoint(1f, 1f),
            NormalizedPoint(0f, 1f)
        )
    }
}

enum class DocumentTag(val id: String, val label: String) {
    ALL("all", "Semua"),
    WORK("work", "Kerja"),
    IDENTITY("identity", "Identitas"),
    RECEIPT("receipt", "Struk"),
    ARCHIVE("archive", "Arsip");

    companion object {
        fun fromId(id: String): DocumentTag =
            entries.firstOrNull { it.id == id } ?: ARCHIVE
    }
}

enum class PaperSize(val id: String, val label: String, val widthPt: Int, val heightPt: Int) {
    A4("a4", "A4 (210×297 mm)", 595, 842),
    F4("f4", "F4 / Folio (215×330 mm)", 610, 935),
    LETTER("letter", "Letter (8.5×11 in)", 612, 792),
    FIT("fit", "Sesuai Gambar", 0, 0)
}

enum class ExportQuality(val id: String, val label: String, val dpiLabel: String, val maxDim: Int, val jpegQuality: Int) {
    HIGH("high", "Tinggi (Arsip)", "300 DPI", 2480, 94),
    BALANCED("balanced", "Seimbang", "200 DPI", 1654, 86),
    COMPACT("compact", "Ringkas", "120 DPI", 1080, 74)
}

enum class ImageExportFormat(val id: String, val label: String, val ext: String, val mimeType: String) {
    JPG("jpg", "JPG (Cepat & Ringan)", "jpg", "image/jpeg"),
    PNG("png", "PNG (Lossless Tajam)", "png", "image/png")
}

data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val originalPath: String,
    val processedPath: String,
    val corners: QuadCorners = QuadCorners(),
    val rotationDegrees: Int = 0,
    val params: EnhancementParams = EnhancementParams(),
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

data class ScannedDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val tag: DocumentTag = DocumentTag.ARCHIVE,
    val pages: List<ScannedPage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
