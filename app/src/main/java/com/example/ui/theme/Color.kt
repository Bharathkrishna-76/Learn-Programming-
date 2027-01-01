package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Vibrant Energetic Modern Campus Palette
val CobaltPrimary = Color(0xFF2B50EC)
val CobaltDark = Color(0xFF1D38B8)
val CobaltContainer = Color(0xFFE3E9FF)
val OnCobaltContainer = Color(0xFF0A1D6E)

val CoralSecondary = Color(0xFFFF5D3A)
val CoralDark = Color(0xFFD93E1E)
val CoralContainer = Color(0xFFFFE5DF)
val OnCoralContainer = Color(0xFF5D1300)

val AmberTertiary = Color(0xFFFFB020)
val AmberContainer = Color(0xFFFFF1D0)
val OnAmberContainer = Color(0xFF4D3100)

val IvoryCanvas = Color(0xFFF7F8FC)
val SurfaceWhite = Color(0xFFFFFFFF)
val SurfaceSubtle = Color(0xFFEEF1F9)
val SurfaceVariantTint = Color(0xFFE6EAF5)

val InkPrimary = Color(0xFF111827)
val InkSecondary = Color(0xFF4B5563)
val InkTertiary = Color(0xFF6B7280)
val OutlineSoft = Color(0xFFD7DCEA)
val OutlineSubtle = Color(0xFFE7EAF3)

val ErrorRed = Color(0xFFDC2626)
val ErrorContainer = Color(0xFFFEE2E2)
val SuccessMint = Color(0xFF059669)
val SuccessContainer = Color(0xFFD1FAE5)

// Dark Reader Palette (Code Viewer toggle)
val CodeDarkBg = Color(0xFF0F172A)
val CodeDarkSurface = Color(0xFF1E293B)
val CodeDarkBorder = Color(0xFF334155)
val CodeDarkText = Color(0xFFE2E8F0)
val CodeDarkLineNum = Color(0xFF64748B)
val CodeDarkKeyword = Color(0xFF93C5FD)
val CodeDarkString = Color(0xFF86EFAC)
val CodeDarkComment = Color(0xFF94A3B8)
val CodeDarkNumber = Color(0xFFFCD34D)
val CodeDarkType = Color(0xFFC4B5FD)

// Light Reader Palette (Code Viewer)
val CodeLightBg = Color(0xFFFFFFFF)
val CodeLightSurface = Color(0xFFF1F5F9)
val CodeLightBorder = Color(0xFFE2E8F0)
val CodeLightText = Color(0xFF0F172A)
val CodeLightLineNum = Color(0xFF94A3B8)
val CodeLightKeyword = Color(0xFF2563EB)
val CodeLightString = Color(0xFF047857)
val CodeLightComment = Color(0xFF64748B)
val CodeLightNumber = Color(0xFFD97706)
val CodeLightType = Color(0xFF7C3AED)

// Subject Card Vibrant Color Pairs (Gradient start, Gradient end, Soft pill bg)
data class SubjectVisual(
    val key: String,
    val start: Color,
    val end: Color,
    val accentTint: Color,
    val onCard: Color = Color.White,
)

val SubjectVisuals: List<SubjectVisual> = listOf(
    SubjectVisual("teal", Color(0xFF0E7C86), Color(0xFF0AA1A7), Color(0xFFD5F3F4)),
    SubjectVisual("coral", Color(0xFFE85437), Color(0xFFFF7A59), Color(0xFFFFE5DF)),
    SubjectVisual("amber", Color(0xFFD98200), Color(0xFFF5A623), Color(0xFFFFF1D0)),
    SubjectVisual("sky", Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFE0F2FE)),
    SubjectVisual("violet", Color(0xFF6D4AFF), Color(0xFF9377FF), Color(0xFFEDE9FE)),
    SubjectVisual("magenta", Color(0xFFD63384), Color(0xFFEC4899), Color(0xFFFCE7F3)),
    SubjectVisual("emerald", Color(0xFF0D9488), Color(0xFF10B981), Color(0xFFD1FAE5)),
    SubjectVisual("cobalt", Color(0xFF2B50EC), Color(0xFF4F73FF), Color(0xFFE3E9FF)),
    SubjectVisual("indigo", Color(0xFF4338CA), Color(0xFF6366F1), Color(0xFFE0E7FF)),
    SubjectVisual("rose", Color(0xFFE11D48), Color(0xFFFB7185), Color(0xFFFFE4E6)),
)

fun subjectVisualFor(colorKey: String): SubjectVisual {
    return SubjectVisuals.firstOrNull { it.key == colorKey } ?: SubjectVisuals[7]
}
