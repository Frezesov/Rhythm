package ru.frezesov.rhythm

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    @Test fun everyServiceResolvesToItselfInBothLanguages() {
        assertEquals(brands.size, brands.distinctBy { it.name }.size)
        for (service in brands) {
            for (w in listOf(Words(true), Words(false))) {
                val name = service.title(w)
                assertEquals(name, service, knownBrand(name))
                assertEquals(name, service, knownBrand(name + " " + service.tariff(w)))
                assertEquals(service, catalogMatches(name).first())
            }
            assertTrue(service.name.length <= 60 && service.plan.length <= 60)
        }
    }

    @Test fun matchingIgnoresPunctuationButRespectsWordBoundaries() {
        assertEquals("YouTube Music", brand("youtube music premium").name)
        assertEquals("GitHub Copilot", brand("GitHub Copilot Business").name)
        assertEquals("Apple Music", brand("  Apple-Music  Family ").name)
        assertEquals("Яндекс Музыка", brand("Yandex Music").name)
        assertEquals("ChatGPT", brand("openAI").name)
        assertEquals("ChatGPT", catalogMatches("чат гпт").first().name)
        assertEquals("Telegram", catalogMatches("телега").first().name)
        assertEquals("Яндекс", catalogMatches("yandex plus").first().name)
        assertEquals("Microsoft 365", catalogMatches("office 365").first().name)
        assertNull(knownBrand("Xylophone"))
        assertNull(knownBrand("Appleton"))
        assertNull(knownBrand(""))
    }

    @Test fun filtersAndNotesUseTheManuallyChosenCategory() {
        val s = Subscription(1, "Telegram", "Premium", 1500, due = LocalDate.now(),
            category = Category.WORK, note = "Для коллег")
        assertEquals(s, subscriptionsMatching(listOf(s), "телеграм", Category.WORK).single())
        assertEquals(s, subscriptionsMatching(listOf(s), "КОЛЛЕГ").single())
        assertTrue(subscriptionsMatching(listOf(s), "Telegram", Category.SOCIAL).isEmpty())
        assertTrue(subscriptionsMatching(listOf(s), "общение").isEmpty())
        assertTrue(catalogMatches("vpn", Category.SECURITY).all { it.category == Category.SECURITY })
        assertTrue(catalogMatches("spotify", Category.AI).isEmpty())
    }

    @Test fun truncationDoesNotLeaveHalfOfAnEmoji() {
        assertEquals("тест", "тест🌞".limited(5))
        assertEquals("тест🌞", "тест🌞".limited(6))
    }
}
