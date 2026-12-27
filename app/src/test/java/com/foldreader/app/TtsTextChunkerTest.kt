package com.foldreader.app

import com.foldreader.app.tts.TtsTextChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsTextChunkerTest {

    @Test
    fun joinBrokenLinesMergesMidSentenceWrapsAndKeepsDialogue() {
        val raw = "Hắn bước chậm vào\ncăn phòng tối.\n— Ai đó?\nTôi đứng lặng\nim nhìn anh."
        val joined = TtsTextChunker.joinBrokenLines(raw)
        assertEquals(
            "Hắn bước chậm vào căn phòng tối.\n— Ai đó?\nTôi đứng lặng im nhìn anh.",
            joined
        )
    }

    @Test
    fun chunkTextsGroupsSmallParagraphsAndSplitsOversizedOnes() {
        val blocks = listOf(
            "Câu thứ nhất.",
            "Câu thứ hai.",
            "Đây là một đoạn rất dài. ".repeat(30)
        )
        val chunks = TtsTextChunker.chunkTexts(blocks, maxChunkChars = 200)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.first().contains("Câu thứ nhất."))
        assertTrue(chunks.all { it.length <= 200 })
    }

    @Test
    fun chunkTextsSkipsEmptyAndPunctuationOnlyBlocks() {
        val chunks = TtsTextChunker.chunkTexts(listOf("   ", "***", "...", "Chương 1"))
        assertEquals(listOf("Chương 1"), chunks)
    }

    @Test
    fun parseAndMaskApiKeysWorkCleanly() {
        val raw = " AIzaKeyOne12345 \n\nAIzaKeyTwo67890, AIzaKeyOne12345; AIzaKeyThree0000 "
        val parsed = TtsTextChunker.parseApiKeys(raw)
        assertEquals(listOf("AIzaKeyOne12345", "AIzaKeyTwo67890", "AIzaKeyThree0000"), parsed)
        assertEquals("AIzaK••••2345", TtsTextChunker.maskApiKey("AIzaKeyOne12345"))
        assertEquals("•••••", TtsTextChunker.maskApiKey("12345"))
    }
}
