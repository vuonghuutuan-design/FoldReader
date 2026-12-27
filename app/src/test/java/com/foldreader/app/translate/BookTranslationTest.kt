package com.foldreader.app.translate

import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.parser.epub.ChapterBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTranslationTest {

    @Test
    fun computeSourceHash_normalizesWhitespaceAndIsStable() {
        val h1 = BookTranslationClient.computeSourceHash("  Hello   world!\nThis is a test. ")
        val h2 = BookTranslationClient.computeSourceHash("Hello world! This is a test.")
        val h3 = BookTranslationClient.computeSourceHash("Hello world! Different text.")

        assertEquals(32, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun partitionBatches_respectsMaxCountAndMaxChars() {
        val entries = linkedMapOf(
            "k1" to "A".repeat(40),
            "k2" to "B".repeat(40),
            "k3" to "C".repeat(40),
            "k4" to "D".repeat(40),
            "k5" to "E".repeat(40)
        ).entries.toList()

        // Max 2 items per batch
        val byCount = BookTranslationClient.partitionBatches(entries, maxCount = 2, maxChars = 1000)
        assertEquals(3, byCount.size)
        assertEquals(2, byCount[0].size)
        assertEquals(2, byCount[1].size)
        assertEquals(1, byCount[2].size)

        // Max 75 chars per batch -> each 40-char item fits alone
        val byChars = BookTranslationClient.partitionBatches(entries, maxCount = 10, maxChars = 75)
        assertEquals(5, byChars.size)
    }

    @Test
    fun parseGoogleTranslateV2Response_parsesAndUnescapesHtmlEntities() {
        val json = """
            {
              "data": {
                "translations": [
                  {
                    "translatedText": "Anh ấy nói: &quot;Đọc sách&#39;s niềm vui &amp; tri thức&#8217;s!&quot;",
                    "detectedSourceLanguage": "en"
                  },
                  {
                    "translatedText": "Chương 1: Khởi đầu &lt;mới&gt;\nDòng hai \"trích dẫn\""
                  }
                ]
              }
            }
        """.trimIndent()

        val result = BookTranslationClient.parseGoogleTranslateV2Response(json)
        assertEquals(2, result.size)
        assertEquals("Anh ấy nói: \"Đọc sách's niềm vui & tri thức’s!\"", result[0])
        assertEquals("Chương 1: Khởi đầu <mới>\nDòng hai \"trích dẫn\"", result[1])
    }

    @Test
    fun parseGeminiTranslatedArray_handlesJsonFenceAndFallbacks() {
        val fenced = """
            ```json
            [
              "Chương một: Người lữ hành",
              "Ông bước vào căn phòng ngập tràn \"ánh sáng\"."
            ]
            ```
        """.trimIndent()
        val parsedFenced = BookTranslationClient.parseGeminiTranslatedArray(fenced, expectedSize = 2)
        assertEquals("Chương một: Người lữ hành", parsedFenced[0])
        assertEquals("Ông bước vào căn phòng ngập tràn \"ánh sáng\".", parsedFenced[1])

        val numbered = """
            1. Đoạn dịch thứ nhất
            2. Đoạn dịch thứ hai
        """.trimIndent()
        val parsedNumbered = BookTranslationClient.parseGeminiTranslatedArray(numbered, expectedSize = 2)
        assertEquals("Đoạn dịch thứ nhất", parsedNumbered[0])
        assertEquals("Đoạn dịch thứ hai", parsedNumbered[1])

        val singlePlain = "Một bản dịch văn học duy nhất."
        val parsedSingle = BookTranslationClient.parseGeminiTranslatedArray(singlePlain, expectedSize = 1)
        assertEquals("Một bản dịch văn học duy nhất.", parsedSingle[0])
    }

    @Test
    fun transformer_handlesMissingDetectionAndAllDisplayModes() {
        val heading = ChapterBlock.Heading(level = 1, text = "Chapter 1", startChar = 0, endChar = 9)
        val p1 = ChapterBlock.Paragraph(text = "The rain fell softly.", spans = emptyList(), startChar = 10, endChar = 31)
        val div = ChapterBlock.Divider(startChar = 32, endChar = 33)
        val img = ChapterBlock.Image(relativePath = "img/cover.png", alt = "cover", startChar = 34, endChar = 35)
        val p2 = ChapterBlock.Paragraph(text = "She opened the old book.", spans = emptyList(), startChar = 36, endChar = 60)
        val blocks = listOf(heading, p1, div, img, p2)

        val extracted = ChapterTranslationTransformer.extractTranslatableTexts(blocks)
        assertEquals(listOf("Chapter 1", "The rain fell softly.", "She opened the old book."), extracted)

        val hHeading = BookTranslationClient.computeSourceHash(heading.text)
        val hP1 = BookTranslationClient.computeSourceHash(p1.text)
        val partialCache = mapOf(
            hHeading to "Chương 1",
            hP1 to "Cơn mưa rơi khe khẽ."
        )

        val missing = ChapterTranslationTransformer.findMissingTexts(extracted + p2.text, partialCache)
        assertEquals(listOf("She opened the old book."), missing)

        // Unfolded BILINGUAL_SPREAD keeps left page 100% original (right page renders Vietnamese separately)
        val spreadUnfolded = ChapterTranslationTransformer.applyInlineOrReplaceMode(
            blocks = blocks,
            mode = TranslationDisplayMode.BILINGUAL_SPREAD,
            isBilingualSpreadActive = true,
            translationsByHash = partialCache
        )
        assertEquals(blocks, spreadUnfolded)

        // Folded BILINGUAL_SPREAD falls back gracefully to INLINE_BELOW
        val spreadFolded = ChapterTranslationTransformer.applyInlineOrReplaceMode(
            blocks = blocks,
            mode = TranslationDisplayMode.BILINGUAL_SPREAD,
            isBilingualSpreadActive = false,
            translationsByHash = partialCache
        )
        assertEquals(blocks.size + 2, spreadFolded.size)
        assertEquals("🇻🇳 Chương 1", (spreadFolded[1] as ChapterBlock.Paragraph).text)
        assertEquals("Cơn mưa rơi khe khẽ.", (spreadFolded[3] as ChapterBlock.Paragraph).text)
        assertTrue((spreadFolded[3] as ChapterBlock.Paragraph).isQuote)

        // VIETNAMESE_ONLY replaces translated blocks in-place and preserves original for untranslated blocks
        val viOnly = ChapterTranslationTransformer.applyInlineOrReplaceMode(
            blocks = blocks,
            mode = TranslationDisplayMode.VIETNAMESE_ONLY,
            isBilingualSpreadActive = false,
            translationsByHash = partialCache
        )
        assertEquals(blocks.size, viOnly.size)
        assertEquals("Chương 1", (viOnly[0] as ChapterBlock.Heading).text)
        assertEquals("Cơn mưa rơi khe khẽ.", (viOnly[1] as ChapterBlock.Paragraph).text)
        assertEquals("She opened the old book.", (viOnly[4] as ChapterBlock.Paragraph).text)
    }
}
