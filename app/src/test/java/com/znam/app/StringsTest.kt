package com.znam.app

import org.junit.Assert.assertEquals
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

    @Test
    fun appNameIsCyrillicInBothBuilds() {
        val codePoints = intArrayOf(0x0417, 0x041D, 0x0410, 0x041C, 0x0020, 0x041B, 0x0418, 0x003F)
        val expected = String(codePoints, 0, codePoints.size)
        for (path in listOf("src/main/res/values/strings.xml", "src/debug/res/values/strings.xml")) {
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
            val nodes = document.getElementsByTagName("string")
            val name = (0 until nodes.length).map { nodes.item(it) }
                .single { it.attributes.getNamedItem("name").nodeValue == "app_name" }
                .textContent
            assertTrue("$path: app_name does not start with $expected: $name", name.startsWith(expected))
            val characters = name.codePoints().toArray()
            assertTrue("$path: app_name has a letter that is not Cyrillic: $name", characters.all {
                !Character.isLetter(it) || Character.UnicodeScript.of(it) == Character.UnicodeScript.CYRILLIC
            })
            assertTrue("$path: app_name has a digit: $name", characters.none { Character.isDigit(it) })
        }
    }

    @Test
    fun appMeasurementWaitsForConsent() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
        val nodes = document.getElementsByTagName("meta-data")
        val delay = (0 until nodes.length).map { nodes.item(it) }.single {
            it.attributes.getNamedItem("android:name").nodeValue == "com.google.android.gms.ads.DELAY_APP_MEASUREMENT_INIT"
        }
        assertEquals("application", delay.parentNode.nodeName)
        assertEquals("true", delay.attributes.getNamedItem("android:value").nodeValue)
    }

    /** MainActivity is unreachable old code. */
    @Test
    fun everyAdLoadIsBehindTheConsentCheck() {
        val loaders = File("src/main/java").walk()
            .filter { it.extension in setOf("kt", "java") && it.name != "MainActivity.kt" }
            .map { it.name to it.readText() }
            .filter { (_, source) -> Regex("InterstitialAd\\.load\\(|loadAd\\(").containsMatchIn(source) }
            .toList()
        assertTrue("no file loads an ad", loaders.isNotEmpty())
        for ((file, source) in loaders) {
            val guards = Regex("if \\(adConsent\\.canRequestAds\\(\\)\\) \\{[^{}]*\\}").findAll(source).map { it.range }.toList()
            for (load in Regex("InterstitialAd\\.load\\(|loadAd\\(").findAll(source)) {
                val function = Regex("(private )?fun (\\w+)\\(").findAll(source.substring(0, load.range.first)).last()
                val (modifier, name) = function.destructured
                assertTrue("$file: $name is not private", modifier.isNotEmpty())
                val calls = Regex("(?<!fun )\\b$name\\(").findAll(source).map { it.range.first }.toList()
                assertEquals("$file: calls of $name", 1, calls.size)
                assertTrue("$file: $name is called without canRequestAds()", guards.any { calls.single() in it })
            }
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
