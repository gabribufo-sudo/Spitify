package com.gabribu.spitify.ui.player

/**
 * Display/scrolling mode for synced lyrics (Settings -> Testi).
 */
enum class LyricsScrollMode(
    val id: String,
    val titleIt: String,
    val subtitleIt: String,
) {
    SYNCED_AUTO_SCROLL(
        id = "synced_auto_scroll",
        titleIt = "Auto-scroll sincronizzato",
        subtitleIt = "Scorrimento automatico centrato sulla riga in riproduzione",
    ),
    CONTINUOUS_SHEET(
        id = "continuous_sheet",
        titleIt = "Foglio continuo verticale",
        subtitleIt = "Tutte le righe visibili con scorrimento libero e riga attiva evidenziata",
    ),
    TELEPROMPTER_HORIZONTAL(
        id = "teleprompter_horizontal",
        titleIt = "Scorrimento orizzontale Teleprompter",
        subtitleIt = "Una sola riga grande scorrevole in orizzontale come gobbo live",
    ),
    TWO_LINE_FOCUS(
        id = "two_line_focus",
        titleIt = "Focus a 2 righe",
        subtitleIt = "Mostra soltanto la riga attuale e quella successiva",
    );

    companion object {
        fun fromId(id: String?): LyricsScrollMode =
            entries.firstOrNull { it.id == id } ?: SYNCED_AUTO_SCROLL
    }
}
