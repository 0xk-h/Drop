package com.drop.expenses.sort

/** The BERT tokenizer MiniLM was trained with: words split into the longest pieces it knows. */
class WordPiece(vocabulary: List<String>) {
    private val ids = HashMap<String, Long>(vocabulary.size * 2).apply {
        vocabulary.forEachIndexed { i, piece -> put(piece, i.toLong()) }
    }
    private val unknown = ids.getValue("[UNK]")
    private val start = ids.getValue("[CLS]")
    private val end = ids.getValue("[SEP]")

    fun encode(text: String): LongArray {
        val pieces = normalize(text).split(' ').filter(String::isNotEmpty).flatMap(::split)
        return longArrayOf(start) + pieces.take(MAX_PIECES) + end
    }

    private fun split(word: String): List<Long> {
        val out = ArrayList<Long>()
        var from = 0
        while (from < word.length) {
            var to = word.length
            var id: Long? = null
            while (to > from) {
                id = ids[(if (from > 0) "##" else "") + word.substring(from, to)]
                if (id != null) break
                to--
            }
            out += id ?: return listOf(unknown)
            from = to
        }
        return out
    }

    private companion object { const val MAX_PIECES = 62 }
}
