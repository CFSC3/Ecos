package com.app.ecos.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object EcosPalette {
    // Superfícies noturnas frias (subtom índigo profundo)
    val DeepNight = Color(0xFF070914)
    val IndigoSurface = Color(0xFF101326)
    val ElevatedSurface = Color(0xFF1B1F3B)

    // Vidro translúcido para o HUD sobre a câmera
    val GlassFill = Color(0xB30B0E1F)
    val GlassBorder = Color(0x42A5B4FC)

    // Textos cristalinos
    val MistWhite = Color(0xFFF2F5FF)
    val LavenderMuted = Color(0xFFA9B2D9)

    // Cores vibrantes da Aura (foco em tons azulados)
    val AuraCyan = Color(0xFF38E2FF)
    val AuraSkyBlue = Color(0xFF24A0FF)
    val AuraBlue = Color(0xFF3664FF)
    val AuraViolet = Color(0xFF8B5CF6)
    val AuraPink = Color(0xFFFF4FD8)

    // Estados semânticos
    val AuraActiveGlow = Color(0xFF2EE6D6)
    val WarningGlow = Color(0xFFFACC15)
    val ErrorRose = Color(0xFFFF4D79)
}

object EcosGradients {
    val LivingEcho = Brush.linearGradient(
        colors = listOf(
            EcosPalette.AuraCyan,
            EcosPalette.AuraSkyBlue,
            EcosPalette.AuraBlue,
            EcosPalette.AuraViolet
        )
    )

    val ActivePulse = Brush.linearGradient(
        colors = listOf(
            EcosPalette.AuraActiveGlow,
            EcosPalette.AuraCyan,
            EcosPalette.AuraBlue
        )
    )

    val GlassStroke = Brush.linearGradient(
        colors = listOf(
            EcosPalette.MistWhite.copy(alpha = 0.28f),
            EcosPalette.AuraSkyBlue.copy(alpha = 0.32f),
            EcosPalette.AuraCyan.copy(alpha = 0.26f)
        )
    )

    // Ciclo contínuo com predominância azulada para a aura animada das bordas
    val AuraCycleColors: List<Color> = listOf(
        EcosPalette.AuraCyan,
        EcosPalette.AuraSkyBlue,
        EcosPalette.AuraBlue,
        EcosPalette.AuraViolet,
        EcosPalette.AuraBlue,
        EcosPalette.AuraSkyBlue,
        EcosPalette.AuraCyan
    )
}