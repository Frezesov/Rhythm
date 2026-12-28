package ru.frezesov.rhythm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

data class Brand(
    val name: String, val plan: String, val bg: Color, val logo: Int = 0,
    val fg: Color = Color.White, val accent: Color = bg, val glyph: String = ""
)

val brands = listOf(
    Brand("ChatGPT", "Plus", Color(0xFF10A37F), R.drawable.brand_openai),
    Brand("Amazon", "Prime", Color(0xFF202C3A), R.drawable.brand_amazon, Color(0xFFFFB142), Color(0xFFFFA329)),
    Brand("Яндекс", "Плюс", Color(0xFFFF4427), glyph = "Я"),
    Brand("Telegram", "Premium", Color(0xFF279FE6), R.drawable.brand_telegram),
    Brand("Spotify", "Premium", Color(0xFF171819), R.drawable.brand_spotify, Color(0xFF36E37E), Color(0xFF20CA6B)),
    Brand("YouTube", "Premium", Color(0xFFFF202A), R.drawable.brand_youtube),
    Brand("Netflix", "", Color(0xFF151419), R.drawable.brand_netflix, Color(0xFFFF2334), Color(0xFFEE2647)),
    Brand("Apple Music", "", Color(0xFFFA355E), R.drawable.brand_applemusic),
    Brand("iCloud+", "", Color(0xFF339CFF), R.drawable.brand_icloud),
    Brand("Claude", "Pro", Color(0xFFD87752), glyph = "✳"),
    Brand("Discord", "Nitro", Color(0xFF5865F2), R.drawable.brand_discord),
    Brand("VK", "Музыка", Color(0xFF117CFF), R.drawable.brand_vk),
    Brand("Кинопоиск", "", Color(0xFFFF721B), R.drawable.brand_kinopoisk),
    Brand("Google One", "", Color(0xFF4285F4), R.drawable.brand_googledrive),
    Brand("Boosty", "", Color(0xFFF56833), R.drawable.brand_boosty),
    Brand("YouTube Music", "Premium", Color(0xFFE62429), R.drawable.brand_youtubemusic),
    Brand("Twitch", "", Color(0xFF8A49FA), R.drawable.brand_twitch),
    Brand("Patreon", "", Color(0xFF222222), R.drawable.brand_patreon, accent = Color(0xFF777798)),
    Brand("PlayStation", "Plus", Color(0xFF2654D6), R.drawable.brand_playstation),
    Brand("Xbox", "Game Pass", Color(0xFF22882C), R.drawable.brand_xbox),
    Brand("Notion", "Plus", Color(0xFF29292E), R.drawable.brand_notion, accent = Color(0xFF858598)),
    Brand("Duolingo", "Super", Color(0xFF57BF20), R.drawable.brand_duolingo),
    Brand("Figma", "", Color(0xFF202026), R.drawable.brand_figma, accent = Color(0xFFAB67FC)),
    Brand("GitHub", "Pro", Color(0xFF24262A), R.drawable.brand_github, accent = Color(0xFF744AF6)),
    Brand("Dropbox", "Plus", Color(0xFF0662FF), R.drawable.brand_dropbox),
    Brand("Proton VPN", "Plus", Color(0xFF6D49F6), R.drawable.brand_protonvpn),
    Brand("Apple", "One", Color(0xFF22222A), R.drawable.brand_apple, accent = Color(0xFF8F8CA7))
)

private val swatches = listOf(0xFF7962EE, 0xFF068D8E, 0xFFDD568C, 0xFF4876E7, 0xFFB05ACB, 0xFFDA6A2F, 0xFF329674)
private val ordered = brands.sortedByDescending { it.name.length }
fun brand(name: String): Brand {
    val key = name.trim().lowercase()
    return ordered.firstOrNull { key.startsWith(it.name.lowercase()) }
        ?: when {
            key.startsWith("yandex") -> brands[2]
            key.startsWith("openai") -> brands[0]
            key.startsWith("icloud") -> brands[8]
            key.startsWith("кинопоиск") -> brands[12]
            else -> Brand(name, "", Color(swatches[Math.floorMod(key.hashCode(), swatches.size)]))
        }
}

@Composable
fun Logo(name: String, size: Int = 44, modifier: Modifier = Modifier) {
    val b = brand(name)
    val color = if (name.isBlank()) C.purple else b.bg
    Box(modifier.size(size.dp).background(Brush.linearGradient(listOf(
        androidx.compose.ui.graphics.lerp(color, Color.White, .12f), color
    )), RoundedCornerShape((size * .30f).dp)), contentAlignment = Alignment.Center) {
        when {
            b.logo != 0 -> Icon(painterResource(b.logo), null, Modifier.size((size * .62f).dp), tint = b.fg)
            name.isBlank() -> Glyph("cards", size / 2, Color.White)
            else -> Txt(b.glyph.ifEmpty { name.trim().take(1).uppercase() }, size / 2, b.fg, 800, lines = 1)
        }
    }
}
