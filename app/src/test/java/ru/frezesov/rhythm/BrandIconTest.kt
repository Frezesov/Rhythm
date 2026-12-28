package ru.frezesov.rhythm

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandIconTest {
    @Test fun arcFlagsAreSeparateNumbers() {
        val icons = File("src/main/res/drawable").listFiles().orEmpty()
            .filter { it.name.startsWith("brand_") && it.extension == "xml" }
        assertTrue("Не найдены иконки сервисов", icons.isNotEmpty())
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val arc = Regex("""[Aa][-+0-9.,eE\s]*""")
        val number = Regex("""[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")
        val flags = setOf("0", "1")
        val errors = mutableListOf<String>()
        for (icon in icons) {
            val paths = parser.parse(icon).getElementsByTagName("path")
            for (i in 0 until paths.length) {
                val data = paths.item(i).attributes.getNamedItem("android:pathData").nodeValue
                for (command in arc.findAll(data)) {
                    // SVG допускает слитные флаги 01. Compose читает их как одно число.
                    val args = number.findAll(command.value).map { it.value }.toList()
                    val valid = args.isNotEmpty() && args.chunked(7).all {
                        it.size == 7 && it[3] in flags && it[4] in flags
                    }
                    if (!valid) errors += "${icon.name} ${command.value}"
                }
            }
        }
        assertTrue("Проверь параметры дуг и раздели флаги пробелами\n" + errors.joinToString("\n"), errors.isEmpty())
    }
}
