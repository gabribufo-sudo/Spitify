package com.gabribu.spitify

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EncodingAndIntegrityTest {

    @Test
    fun mainSourceContainsNoKnownMojibakeOrOldBrand() {
        val rootDir = sequenceOf(
            File("src/main"),
            File("app/src/main"),
            File("../app/src/main"),
        ).firstOrNull(File::isDirectory)
            ?: error("Could not locate app/src/main directory")

        val forbidden = listOf(
            "em-dash and smart-quote corruption" to "\u00E2\u20AC",
            "broken e-umlaut" to "\u00C3\u00A8",
            "broken e-acute" to "\u00C3\u00A9",
            "broken a accent" to "\u00C3 ",
            "broken u-grave" to "\u00C3\u00B9",
            "broken o-grave" to "\u00C3\u00B2",
            "broken i-grave" to "\u00C3\u00AC",
            "broken section sign" to "\u00C2\u00A7",
            "broken copyright sign" to "\u00C2\u00A9",
            "broken middle dot" to "\u00C2\u00B7",
            "broken plus-minus sign" to "\u00C2\u00B1",
            "old brand name" to "gabribu_14",
        )
        val violations = mutableListOf<String>()

        rootDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("kt", "xml") }
            .forEach { file ->
                file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                    forbidden.forEach { (description, token) ->
                        if (line.contains(token, ignoreCase = description == "old brand name")) {
                            violations += "${file.relativeTo(rootDir).invariantSeparatorsPath}:${index + 1}: $description"
                        }
                    }
                }
            }

        assertTrue(
            "Found ${violations.size} encoding/branding violations:\n${violations.take(100).joinToString("\n")}",
            violations.isEmpty(),
        )
    }
}
