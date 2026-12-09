package com.app.ecos.domain.model

enum class TrackingQualityLevel {
    EXCELLENT,
    GOOD,
    LOW
}

enum class TrackingQualityIssue(val guidanceMessage: String) {
    TOO_DARK("A imagem está muito escura. Escolha um momento mais iluminado."),
    TOO_BRIGHT("A imagem está estourada de luz. Evite áreas totalmente brancas."),
    BLURRY("O frame parece borrado. Pause em um instante com menos movimento."),
    LOW_CONTRAST("Poucos detalhes ou contraste baixo. Fotos muito lisas dificultam o rastreamento.")
}

data class TrackingQualityReport(
    val score: Int,
    val level: TrackingQualityLevel,
    val issues: List<TrackingQualityIssue> = emptyList()
) {
    init {
        require(score in 0..100) {
            "A pontuação de rastreamento deve estar entre 0 e 100."
        }
    }

    val hasWarnings: Boolean
        get() = level == TrackingQualityLevel.LOW || issues.isNotEmpty()
}