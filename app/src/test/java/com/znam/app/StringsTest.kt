package com.znam.app

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {

    @Test
    fun everyXpLabelHasItsOwnStringInValues() {
        val source = File("src/main/java/com/znam/app/GamificationManager.kt").readText()
        val labels = Regex("XpComponent\\(\\s*\"([^\"]+)\"").findAll(source).map { it.groupValues[1] }.toList()
        assertTrue("no XP labels found", labels.isNotEmpty())
        val ui = File("src/main/java/com/znam/app/ui/GamificationComponents.kt").readText()
        val bulgarian = resourceNames("src/main/res/values/strings.xml")
        for (label in labels) {
            val name = "xp_label_" + label.lowercase().replace(' ', '_')
            assertTrue("$name missing in values", name in bulgarian)
            assertTrue("\"$label\" is not mapped to $name in GamificationComponents.kt",
                ui.contains("\"$label\" -> R.string.$name"))
        }
    }

    @Test
    fun xpLabelTextsAreBulgarian() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
        val nodes = document.documentElement.childNodes
        val labels = (0 until nodes.length).map { nodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE }
            .filter { it.attributes.getNamedItem("name").nodeValue.startsWith("xp_label_") }
        assertTrue("no xp_label_* strings found", labels.isNotEmpty())
        for (node in labels) {
            val name = node.attributes.getNamedItem("name").nodeValue
            val text = node.textContent
            assertTrue("$name has no Cyrillic letter: $text", Regex("\\p{IsCyrillic}").containsMatchIn(text))
            assertTrue("$name has a Latin letter: $text", !Regex("[A-Za-z]").containsMatchIn(text))
        }
    }

    private fun resourceNames(path: String): Set<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = document.documentElement.childNodes
        return (0 until nodes.length)
            .map { nodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE }
            .map { it.attributes.getNamedItem("name").nodeValue }
            .toSet()
    }
}
