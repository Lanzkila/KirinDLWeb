package com.kirin.desktop.engine

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ExtractorHealthStoreTest {
    @Test
    fun remembersExtractorByNormalizedHostAndSurvivesRestart() {
        val directory = Files.createTempDirectory("kirindl-extractor-health")
        try {
            val store = ExtractorHealthStore(directory) { 100L }
            store.remember("https://www.example.com/watch/1", "ExampleVideo")
            val restored = ExtractorHealthStore(directory) { 200L }

            assertEquals("ExampleVideo", restored.previousExtractor("https://example.com/other"))
            assertEquals(null, restored.previousExtractor("https://other.example.com/video"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun decoratesOnlyUnsupportedOrUnavailableExtractorErrors() {
        val directory = Files.createTempDirectory("kirindl-extractor-errors")
        try {
            val store = ExtractorHealthStore(directory)
            store.remember("https://www.example.com/video", "ExampleVideo")

            val unsupported = IllegalStateException("ERROR: Unsupported URL")
            val decorated = store.decorateFailure("https://example.com/video", unsupported)
            assertIs<IllegalStateException>(decorated)
            assertTrue(decorated.message.orEmpty().contains("ExampleVideo"))
            assertTrue(decorated.message.orEmpty().contains("removed or disabled upstream"))
            assertSame(unsupported, decorated.cause)

            val network = IllegalStateException("HTTP Error 503: Service Unavailable")
            assertSame(network, store.decorateFailure("https://example.com/video", network))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun malformedOrMissingHealthFileDoesNotBreakLookup() {
        val directory = Files.createTempDirectory("kirindl-extractor-corrupt")
        try {
            val path = directory.resolve("extractor-health.json")
            Files.writeString(path, "{invalid")
            assertEquals(null, ExtractorHealthStore(directory).previousExtractor("https://example.com/video"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
