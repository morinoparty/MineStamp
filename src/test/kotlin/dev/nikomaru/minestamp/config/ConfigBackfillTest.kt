/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config

import dev.nikomaru.minestamp.utils.Utils.json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * 既存の config.json に欠けているセクションやキーを検出できることを確認するテスト
 */
class ConfigBackfillTest {
    private val defaults = json.encodeToJsonElement(LocalConfig())

    @Test
    @DisplayName("Missing section or nested key is detected, complete config is not")
    fun detectsMissingKeys() {
        // boop セクションが丸ごと無い古い config
        val withoutBoop =
            json.parseToJsonElement(
                """{"version":"1.0.0","lang":"en_US","storage":{"type":"LOCAL","s3":null},"stamp":{},"font":{}}"""
            )
        assertTrue(Config.hasMissingKeys(withoutBoop, defaults))
        // 書き出した config そのものには欠けているキーが無い
        assertFalse(Config.hasMissingKeys(defaults, defaults))
        // セクション内のキーが 1 つだけ欠けている場合も検出する
        val raw = json.encodeToString(LocalConfig()).replace("\"cooldownSeconds\": 10.0,", "")
        assertTrue(Config.hasMissingKeys(json.parseToJsonElement(raw), defaults))
        // 入れ子のセクション（boop.animation）のキーが欠けている場合も検出する
        val nested = json.encodeToString(LocalConfig()).replace("\"riseHeight\": 0.8,", "")
        assertTrue(nested != json.encodeToString(LocalConfig()))
        assertTrue(Config.hasMissingKeys(json.parseToJsonElement(nested), defaults))
    }

    @Test
    @DisplayName("Merge adds missing defaults and keeps unknown keys")
    fun mergeKeepsUnknownKeys() {
        // 打ち間違いのキー（cooldownSecond）や LocalConfig が知らないキーは消さず、欠けているキーだけを足す
        val existing = json.parseToJsonElement("""{"lang":"ja_JP","boop":{"foo":1,"cooldownSecond":30}}""")
        val merged = Config.mergeMissingKeys(existing, defaults).jsonObject
        val boop = merged.getValue("boop").jsonObject
        assertEquals(1, boop.getValue("foo").jsonPrimitive.int)
        assertEquals(30, boop.getValue("cooldownSecond").jsonPrimitive.int)
        assertTrue("cooldownSeconds" in boop)
        // 既存の値は上書きしない
        assertEquals(JsonPrimitive("ja_JP"), merged["lang"])
        assertFalse(Config.hasMissingKeys(merged, defaults))
    }
}