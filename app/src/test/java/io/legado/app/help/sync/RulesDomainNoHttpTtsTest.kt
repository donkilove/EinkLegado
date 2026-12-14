package io.legado.app.help.sync

import io.legado.app.utils.GSON
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rules 同步域不得再携带 httpTTS 字段。
 *
 * ## 背景
 *
 * 朗读 / 在线 TTS 已从墨水屏版彻底移除，`HttpTTS` 实体、数据表与 `rules.json`
 * 同步域字段一并删除（用户 2026-12-14 决策）。
 *
 * ## 为什么需要这条断言
 *
 * `rules.json` 是 WebDAV 同步的正式载荷。若 `RulesDomain` 仍保留 `httpTTS` 字段，
 * 本机导出的载荷会带着一个恒空的数组，三方合并会把它判为「本机删除了全部 TTS」，
 * 从而把云端配置删掉——但代码里已无任何 TTS 读写方，这个字段纯属误导。
 *
 * 因此这里直接断言序列化后的 JSON 里不出现 `httpTTS` 键，
 * 钉住「同步域已彻底移除 TTS」这一决策。
 */
class RulesDomainNoHttpTtsTest {

    private fun serialized(): String = GSON.toJson(RulesDomain())

    @Test
    fun `rules 域序列化后不含 httpTTS 键`() {
        val json = serialized()
        assertFalse(
            "rules.json 载荷不应再出现 httpTTS 字段（朗读已彻底移除）",
            json.contains("httpTTS")
        )
    }

    @Test
    fun `rules 域序列化后仍含其余字段`() {
        val json = serialized()
        // 确认不是把整个域清空了——只是去掉 TTS
        assertTrue("应仍含 replaceRules", json.contains("replaceRules"))
        assertTrue("应仍含 dictRules", json.contains("dictRules"))
        assertTrue("应仍含 txtTocRules", json.contains("txtTocRules"))
    }
}
