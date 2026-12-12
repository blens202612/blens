package com.blens.ui.scan

/**
 * 按设备名称做模糊匹配（纯函数，无 Android 依赖，可单测）。
 *
 * 规则（v2 + 复审回归）：
 * - 整名精确优先：`airpods pro` / `mi band 8` 必须命中并给满分（原实现会被"下限"误杀）。
 * - 多词 AND：每个 token 都要命中。
 * - 命中优先级：整名相等 100 > 前缀 85（短名 +5）> 词首命中 80 > 连续子串 65 > 子序列 35。
 * - 单字符只允许"前缀"或"独立单词"（如 `band 8` 的 `8`），禁止子序列。
 * - 子序列仅在 token ≥3 字符、且总分过下限时入选。
 * - 下限按"最长 token"计算：`max(12, 8 × 最长 token 长度)`。
 * - 预处理只做"全角转半角 + 逐字符小写"，长度保持，命中下标可直接用于原文高亮。
 */
object DeviceNameMatcher {

    data class Match(
        val score: Int,
        val ranges: List<IntRange>,
    )

    private const val EXACT_SCORE = 100
    private const val PREFIX_SCORE = 85
    private const val WORD_START_SCORE = 80
    private const val SUBSTRING_SCORE = 65
    private const val SUBSEQUENCE_SCORE = 35
    private const val ALIAS_SCORE = 70
    private const val MIN_SCORE = 12

    /** 多词奖励门槛：每个 token 至少是"词首命中"级别。 */
    private const val MULTI_TOKEN_BONUS_THRESHOLD = 70

    fun match(
        displayName: String,
        query: String,
        aliases: List<String> = emptyList(),
    ): Match? {
        val normalizedQuery = normalizeQuery(query)
        if (normalizedQuery.isEmpty()) return null
        val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val preparedName = prepareIndex(displayName)

        // 整名精确：多词完整名称也必须命中（`airpods pro`、`mi band 8`）
        if (preparedName == normalizedQuery) {
            return Match(EXACT_SCORE, listOf(preparedName.indices))
        }

        val preparedAliases = aliases.map { prepareIndex(it) }
        val perToken = ArrayList<Match>(tokens.size)

        for (token in tokens) {
            val hit = matchToken(preparedName, token)
                ?: preparedAliases.firstNotNullOfOrNull { matchAlias(it, token) }
                ?: return null
            perToken += hit
        }

        val average = perToken.sumOf { it.score } / perToken.size
        val bonus = if (
            tokens.size > 1 &&
            perToken.all { it.score >= MULTI_TOKEN_BONUS_THRESHOLD }
        ) {
            10
        } else {
            0
        }
        val score = average + bonus
        val floor = maxOf(MIN_SCORE, 8 * tokens.maxOf { it.length })
        if (score < floor) return null

        return Match(score, perToken.flatMap { it.ranges }.sortedBy { it.first })
    }

    /** 长度保持预处理：全角转半角 + 逐字符小写（不使用 `lowercase()`，避免个别字符扩长导致下标偏移）。 */
    fun prepareIndex(text: String): String {
        val out = StringBuilder(text.length)
        for (ch in text) {
            out.append(halfWidth(ch).lowercaseChar())
        }
        return out.toString()
    }

    fun normalizeQuery(query: String): String {
        val prepared = prepareIndex(query)
        val out = StringBuilder(prepared.length)
        var lastWasSeparator = false
        for (ch in prepared) {
            if (isSeparator(ch)) {
                if (!lastWasSeparator) {
                    out.append(' ')
                    lastWasSeparator = true
                }
            } else {
                out.append(ch)
                lastWasSeparator = false
            }
        }
        return out.toString().trim()
    }

    private fun matchToken(name: String, token: String): Match? {
        if (name == token) return Match(EXACT_SCORE, listOf(name.indices))

        if (name.startsWith(token)) {
            val bonus = if (name.length <= 6) 5 else 0
            return Match(PREFIX_SCORE + bonus, listOf(0 until token.length))
        }

        if (token.length >= 2) {
            val index = name.indexOf(token)
            if (index >= 0) {
                val score = if (isWordBoundary(name, index)) {
                    wordStartScore(index)
                } else {
                    (SUBSTRING_SCORE - 2 * index).coerceAtLeast(45)
                }
                return Match(score, listOf(index until index + token.length))
            }
        }

        if (token.length == 1) {
            val index = findStandaloneChar(name, token[0])
            if (index >= 0) {
                return Match(wordStartScore(index), listOf(index..index))
            }
        }

        if (token.length >= 3) return matchSubsequence(name, token)

        return null
    }

    private fun matchAlias(alias: String, token: String): Match? {
        val hit = alias.startsWith(token) || (token.length >= 2 && alias.contains(token))
        return if (hit) Match(ALIAS_SCORE, emptyList()) else null
    }

    private fun matchSubsequence(name: String, token: String): Match? {
        val indices = ArrayList<Int>(token.length)
        var cursor = 0
        for (ch in token) {
            val at = name.indexOf(ch, cursor)
            if (at < 0) return null
            indices += at
            cursor = at + 1
        }

        val ranges = ArrayList<IntRange>()
        var runStart = indices[0]
        var runEnd = indices[0]
        var consecutive = 0
        for (i in 1 until indices.size) {
            val current = indices[i]
            if (current == runEnd + 1) {
                consecutive++
                runEnd = current
            } else {
                ranges += runStart..runEnd
                runStart = current
                runEnd = current
            }
        }
        ranges += runStart..runEnd

        val span = ranges.last().last - ranges.first().first + 1
        val score = (SUBSEQUENCE_SCORE + 4 * consecutive - (span - token.length))
            .coerceAtLeast(MIN_SCORE)
        return Match(score, ranges)
    }

    private fun wordStartScore(index: Int): Int =
        (WORD_START_SCORE - index / 4).coerceAtLeast(70)

    private fun isWordBoundary(name: String, index: Int): Boolean =
        index == 0 || isSeparator(name[index - 1])

    private fun findStandaloneChar(name: String, ch: Char): Int {
        var index = name.indexOf(ch)
        while (index >= 0) {
            val startOk = isWordBoundary(name, index)
            val endOk = index == name.length - 1 || isSeparator(name[index + 1])
            if (startOk && endOk) return index
            index = name.indexOf(ch, index + 1)
        }
        return -1
    }

    private fun halfWidth(ch: Char): Char = when {
        ch in '\uFF01'..'\uFF5E' -> (ch.code - 0xFEE0).toChar()
        ch == '\u3000' -> ' '
        else -> ch
    }

    private fun isSeparator(ch: Char): Boolean =
        ch.isWhitespace() || ch == '-' || ch == '_' || ch == '.' || ch == '\u00B7'
}
