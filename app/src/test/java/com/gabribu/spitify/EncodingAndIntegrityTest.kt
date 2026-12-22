package com.gabribu.spitify

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EncodingAndIntegrityTest {

    @Test
    fun productionSourcesContainNoKnownMojibakeOrOldBrand() {
        val projectRoot = sequenceOf(File("."), File(".."), File("../.."))
            .firstOrNull { it.resolve("app/src/main").isDirectory }
            ?: error("Could not locate project root")
        val sourceRoots = listOf(
            projectRoot.resolve("app/src/main"),
            projectRoot.resolve("audio/decent-usb-audio-driver/src/main"),
            projectRoot.resolve("core/src/main"),
            projectRoot.resolve("wear/src/main"),
            projectRoot.resolve("desktop/src"),
            projectRoot.resolve("website"),
        ).filter(File::isDirectory)

        val forbidden = listOf(
            "em-dash and smart-quote corruption" to "\u00E2\u20AC",
            "broken Unicode arrow" to "\u00E2\u2020",
            "broken microseconds symbol" to "\u00C2\u00B5",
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

        sourceRoots.forEach { rootDir ->
            rootDir.walkTopDown()
                .filter {
                    it.isFile && it.extension.lowercase() in setOf(
                        "c", "cc", "cpp", "h", "hpp", "java", "kt", "xml",
                        "html", "js", "ts", "svelte", "css",
                    )
                }
                .forEach { file ->
                    file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                        forbidden.forEach { (description, token) ->
                            if (line.contains(token, ignoreCase = description == "old brand name")) {
                                violations += "${file.relativeTo(rootDir).invariantSeparatorsPath}:${index + 1}: $description"
                            }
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
