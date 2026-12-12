package comedorapp.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Paleta cálida inspirada en la comida de la cafetería.
private val Terracota = Color(0xFFB4532A)
private val TerracotaOscuro = Color(0xFF8A3A1E)
private val Crema = Color(0xFFFFF8F0)
private val CremaSombra = Color(0xFFF2E0D4)
private val Cafe = Color(0xFF221A14)
private val CafeSuave = Color(0xFF52443C)
private val Ambar = Color(0xFF7A5900)
private val AmbarClaro = Color(0xFFF0C048)
private val Verde = Color(0xFF3F6B3A)
private val VerdeClaro = Color(0xFFA5D49A)

val LightColorScheme = lightColorScheme(
    primary = Terracota,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCB),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Ambar,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDEA1),
    onSecondaryContainer = Color(0xFF261A00),
    tertiary = Verde,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC0F0B4),
    onTertiaryContainer = Color(0xFF002204),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Crema,
    onBackground = Cafe,
    surface = Crema,
    onSurface = Cafe,
    surfaceVariant = CremaSombra,
    onSurfaceVariant = CafeSuave,
    outline = Color(0xFF85736A),
    outlineVariant = Color(0xFFD7C2B6),
)

val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB59A),
    onPrimary = Color(0xFF5F1600),
    primaryContainer = TerracotaOscuro,
    onPrimaryContainer = Color(0xFFFFDBCB),
    secondary = AmbarClaro,
    onSecondary = Color(0xFF402D00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFDEA1),
    tertiary = VerdeClaro,
    onTertiary = Color(0xFF0B390F),
    tertiaryContainer = Color(0xFF24502A),
    onTertiaryContainer = Color(0xFFC0F0B4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1C1108),
    onBackground = Color(0xFFF1DFD4),
    surface = Color(0xFF1C1108),
    onSurface = Color(0xFFF1DFD4),
    surfaceVariant = Color(0xFF4E3A2E),
    onSurfaceVariant = Color(0xFFD7C2B6),
    outline = Color(0xFFA08D82),
    outlineVariant = Color(0xFF52443C),
)
