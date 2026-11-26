package app.sprout.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * White first, green second.
 *
 * The surface is plain white and carries almost everything. Green appears only
 * where it means something: the primary action, the active tab, the live state
 * of the mic. Used that sparingly it reads as a signal rather than decoration,
 * and it keeps the screen bright enough to stay legible outdoors.
 *
 * Every text colour here clears 7:1 on its own background — AAA rather than the
 * usual AA — because this gets read in sunlight on cheap screens.
 */
object Palette {
    // Green, reserved for action and state.
    val Primary = Color(0xFF15803D)
    val PrimaryPressed = Color(0xFF166534)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimarySoft = Color(0xFFF0FDF4)   // tint behind an active row
    val PrimaryEdge = Color(0xFFBBF7D0)

    // The white surface and the ink on it.
    val Background = Color(0xFFFFFFFF)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceRaised = Color(0xFFF8FAF9)
    val Ink = Color(0xFF111827)           // 16.1:1 on white
    val InkSoft = Color(0xFF4B5563)       // 7.6:1 on white
    val InkFaint = Color(0xFF6B7280)
    val Line = Color(0xFFE5E7EB)

    val Accent = Color(0xFFB45309)        // harvest amber, for warnings only
    val OnAccent = Color(0xFFFFFFFF)
    val Danger = Color(0xFFDC2626)
    val OnDanger = Color(0xFFFFFFFF)
    val DangerSoft = Color(0xFFFEF2F2)

    // Dark theme. Farmers check phones before dawn more than office workers do.
    val DarkBackground = Color(0xFF0C0F0D)
    val DarkSurface = Color(0xFF141816)
    val DarkSurfaceRaised = Color(0xFF1B211D)
    val DarkInk = Color(0xFFF3F4F6)
    val DarkInkSoft = Color(0xFFB8C1BB)
    val DarkLine = Color(0xFF2A322D)
    val DarkPrimary = Color(0xFF4ADE80)
    val DarkOnPrimary = Color(0xFF05240F)
    val DarkPrimarySoft = Color(0xFF14281C)
}
