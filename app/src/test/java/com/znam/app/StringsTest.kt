package com.znam.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {

    @Test
    fun bothStringsFilesHaveTheSameNames() {
        val bulgarian = resourceNames("src/main/res/values/strings.xml")
        val english = resourceNames("src/main/res/values-en/strings.xml")

        assertEquals(bulgarian, english)
    }

    @Test
    fun englishTextsHaveNoCyrillicExceptTheTitles() {
        val offenders = resourceTexts("src/main/res/values-en/strings.xml")
            .filter { (name, _) -> name != "home_title" && name != "welcome_title" }
            .filter { (_, texts) -> texts.any { text -> text.any { it in '\u0400'..'\u04FF' } } }
            .keys
        assertEquals(emptySet<String>(), offenders.toSet())
    }

    @Test
    fun formatArgumentsAreTheSameInBothFiles() {
        val bulgarian = resourceTexts("src/main/res/values/strings.xml")
        val english = resourceTexts("src/main/res/values-en/strings.xml")
        val argument = Regex("%(\\d+\\$)?[a-zA-Z]")
        for (name in bulgarian.keys) {
            val expected = bulgarian.getValue(name).map { t -> argument.findAll(t).map { it.value }.sorted().toList() }
            val actual = english.getValue(name).map { t -> argument.findAll(t).map { it.value }.sorted().toList() }
            assertEquals("format arguments of $name", expected.toSet(), actual.toSet())
        }
    }

    @Test
    fun everyXpLabelHasItsOwnStringInBothFiles() {
        val source = File("src/main/java/com/znam/app/GamificationManager.kt").readText()
        val labels = Regex("XpComponent\\(\\s*\"([^\"]+)\"").findAll(source).map { it.groupValues[1] }.toList()
        assertTrue("no XP labels found", labels.isNotEmpty())
        val ui = File("src/main/java/com/znam/app/ui/GamificationComponents.kt").readText()
        val bulgarian = resourceNames("src/main/res/values/strings.xml")
        val english = resourceNames("src/main/res/values-en/strings.xml")
        for (label in labels) {
            val name = "xp_label_" + label.lowercase().replace(' ', '_')
            assertTrue("$name missing in values", name in bulgarian)
            assertTrue("$name missing in values-en", name in english)
            assertTrue("\"$label\" is not mapped to $name in GamificationComponents.kt",
                ui.contains("\"$label\" -> R.string.$name"))
        }
    }

    /** Name to the texts of the element: one for a string, one per item for plurals. */
    private fun resourceTexts(path: String): Map<String, List<String>> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = document.documentElement.childNodes
        return (0 until nodes.length)
            .map { nodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE }
            .associate { element ->
                val items = element.childNodes
                val itemTexts = (0 until items.length).map { items.item(it) }
                    .filter { it.nodeType == Node.ELEMENT_NODE }.map { it.textContent }
                element.attributes.getNamedItem("name").nodeValue to
                    if (element.nodeName == "plurals") itemTexts else listOf(element.textContent)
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
