package com.znam.app

import org.junit.Assert.assertEquals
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
