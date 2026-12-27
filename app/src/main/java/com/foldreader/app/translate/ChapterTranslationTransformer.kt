package com.foldreader.app.translate

import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.parser.epub.ChapterBlock

/**
 * Pure transformation helpers that project cached Vietnamese translations (`sourceHash -> viText`)
 * onto parsed [ChapterBlock] lists for Inline Bilingual, Vietnamese-Only, and Z Fold 7 Bilingual Spread modes.
 */
object ChapterTranslationTransformer {

    /**
     * Collects all translatable raw strings from a list of [ChapterBlock]s.
     */
    fun extractTranslatableTexts(blocks: List<ChapterBlock>): List<String> {
        return blocks.mapNotNull { block ->
            when (block) {
                is ChapterBlock.Heading -> block.text.trim().takeIf { it.isNotEmpty() }
                is ChapterBlock.Paragraph -> block.text.trim().takeIf { it.isNotEmpty() }
                is ChapterBlock.Image, is ChapterBlock.Divider -> null
            }
        }
    }

    /**
     * Returns only the distinct texts from [candidates] that are not yet present in [cachedByHash].
     */
    fun findMissingTexts(
        candidates: List<String>,
        cachedByHash: Map<String, String>
    ): List<String> {
        val seen = LinkedHashSet<String>()
        val missing = mutableListOf<String>()
        for (raw in candidates) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val hash = BookTranslationClient.computeSourceHash(clean)
            if (!cachedByHash.containsKey(hash) && seen.add(hash)) {
                missing += clean
            }
        }
        return missing
    }

    /**
     * Transforms [blocks] for single-stream rendering modes:
     * - [TranslationDisplayMode.INLINE_BELOW] (or [TranslationDisplayMode.BILINGUAL_SPREAD] when folded to 1 page):
     *   appends a styled Vietnamese translation block immediately below each translated original block.
     * - [TranslationDisplayMode.VIETNAMESE_ONLY]:
     *   replaces each original block's text with its Vietnamese translation when available.
     * - [TranslationDisplayMode.OFF] or unfolded [TranslationDisplayMode.BILINGUAL_SPREAD]:
     *   keeps original blocks untouched (unfolded bilingual spread renders the Vietnamese side on the right page across the hinge).
     */
    fun applyInlineOrReplaceMode(
        blocks: List<ChapterBlock>,
        mode: TranslationDisplayMode,
        isBilingualSpreadActive: Boolean,
        translationsByHash: Map<String, String>
    ): List<ChapterBlock> {
        if (mode == TranslationDisplayMode.OFF || translationsByHash.isEmpty()) {
            return blocks
        }
        if (mode == TranslationDisplayMode.BILINGUAL_SPREAD && isBilingualSpreadActive) {
            // Left page stays 100% original; right page renders aligned Vietnamese translations across the hinge.
            return blocks
        }

        val effectiveMode = if (mode == TranslationDisplayMode.BILINGUAL_SPREAD) {
            // Gracefully fall back to inline bilingual when Z Fold 7 is folded to 6.5" cover screen or in split/scroll mode.
            TranslationDisplayMode.INLINE_BELOW
        } else {
            mode
        }

        val out = ArrayList<ChapterBlock>(blocks.size * 2)
        for (block in blocks) {
            when (block) {
                is ChapterBlock.Heading -> {
                    val vi = translationsByHash[BookTranslationClient.computeSourceHash(block.text)]
                    when (effectiveMode) {
                        TranslationDisplayMode.VIETNAMESE_ONLY -> {
                            out += if (!vi.isNullOrBlank()) block.copy(text = vi) else block
                        }
                        TranslationDisplayMode.INLINE_BELOW -> {
                            out += block
                            if (!vi.isNullOrBlank()) {
                                out += ChapterBlock.Paragraph(
                                    text = "🇻🇳 $vi",
                                    spans = emptyList(),
                                    isQuote = true,
                                    isListItem = false,
                                    startChar = block.startChar,
                                    endChar = block.endChar
                                )
                            }
                        }
                        else -> out += block
                    }
                }

                is ChapterBlock.Paragraph -> {
                    val vi = translationsByHash[BookTranslationClient.computeSourceHash(block.text)]
                    when (effectiveMode) {
                        TranslationDisplayMode.VIETNAMESE_ONLY -> {
                            out += if (!vi.isNullOrBlank()) {
                                block.copy(text = vi, spans = emptyList())
                            } else {
                                block
                            }
                        }
                        TranslationDisplayMode.INLINE_BELOW -> {
                            out += block
                            if (!vi.isNullOrBlank()) {
                                out += ChapterBlock.Paragraph(
                                    text = vi,
                                    spans = emptyList(),
                                    isQuote = true,
                                    isListItem = block.isListItem,
                                    startChar = block.startChar,
                                    endChar = block.endChar
                                )
                            }
                        }
                        else -> out += block
                    }
                }

                is ChapterBlock.Image, is ChapterBlock.Divider -> out += block
            }
        }
        return out
    }
}
