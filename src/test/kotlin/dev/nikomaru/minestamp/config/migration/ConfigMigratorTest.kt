/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config.migration

import dev.nikomaru.minestamp.config.LocalConfig
import dev.nikomaru.minestamp.config.StampRenderConfig
import dev.nikomaru.minestamp.config.storage.FileType
import dev.nikomaru.minestamp.config.storage.S3Config
import dev.nikomaru.minestamp.utils.Utils.json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * config.json のバージョン判定と移行処理を確認するテスト
 */
class ConfigMigratorTest {
    /** 文字列を JsonObject として読む */
    private fun parse(raw: String): JsonObject = json.parseToJsonElement(raw).jsonObject

    /** 生の JSON を Config と同じ手順（version を読んでから移行）でデコードする */
    private fun migrateAndDecode(obj: JsonObject): LocalConfig =
        json.decodeFromJsonElement<LocalConfig>(ConfigMigrator.migrate(obj, ConfigMigrator.readVersion(obj)))

    @Test
    @DisplayName("Legacy S3 config keeps credentials, lang, stamp and font")
    fun legacyS3Config() {
        // v0.1.4 形式で、既定値と違う値を入れた config
        val legacy =
            parse(
                """
                {
                  "type": "S3",
                  "s3Config": {"url": "http://minio:9000/", "bucket": "stamps", "accessKey": "ak", "secretKey": "sk"},
                  "lang": "ja_JP",
                  "stamp": {"second": 7, "size": 2.5, "particleSize": 0.5, "accuracy": 16, "waitSecond": 2.5},
                  "font": {"file": "Custom.ttf"}
                }
                """.trimIndent()
            )
        // ignoreUnknownKeys があるため、JSON の形ではなくデコードしたオブジェクトで確かめる
        val config = migrateAndDecode(legacy)
        assertEquals("1.0.0", config.version)
        assertEquals(FileType.S3, config.storage.type)
        assertEquals(S3Config("http://minio:9000/", "stamps", "ak", "sk"), config.storage.s3)
        assertEquals("ja_JP", config.lang)
        assertEquals(
            StampRenderConfig(
                durationSeconds = 7,
                cooldownSeconds = 2.5,
                size = 2.5,
                particleSize = 0.5,
                accuracy = 16
            ),
            config.stamp
        )
        assertEquals("Custom.ttf", config.font.file)
    }

    @Test
    @DisplayName("Partial legacy config migrates with defaults")
    fun partialLegacyConfig() {
        // stamp / font / s3Config の無い古い config でも例外にならない
        val config = migrateAndDecode(parse("""{"type":"LOCAL","lang":"en_US"}"""))
        assertEquals(FileType.LOCAL, config.storage.type)
        assertNull(config.storage.s3)
        assertEquals(StampRenderConfig(), config.stamp)
    }

    @Test
    @DisplayName("Legacy migration is idempotent")
    fun legacyMigrationIsIdempotent() {
        val legacy = parse("""{"type":"LOCAL","s3Config":null,"stamp":{"second":4,"waitSecond":1.0},"unknown":1}""")
        val once = LegacyConfigMigration.migrate(legacy)
        // version を消してもう一度適用しても結果は変わらない
        val twice = LegacyConfigMigration.migrate(JsonObject(once - "version"))
        assertEquals(once, twice)
    }

    @Test
    @DisplayName("Current version is left unchanged")
    fun currentVersionIsUnchanged() {
        // CURRENT と同じなら Config は migrate を呼ばない
        val current = json.encodeToString(LocalConfig())
        assertEquals(ConfigMigrator.CURRENT, ConfigMigrator.readVersion(parse(current)))
        // version は出力の先頭に来る
        assertEquals(listOf("version", "lang", "storage", "stamp", "font", "boop"), parse(current).keys.toList())
    }

    @Test
    @DisplayName("Version parsing rejects malformed values")
    fun versionParsing() {
        listOf("1", "1.0", "v1.0.0", "01.0.0", "256.0.0").forEach { raw ->
            assertThrows(IllegalStateException::class.java) { ConfigMigrator.parseVersion(raw) }
        }
        // 数値で書かれた version も不正とみなす
        assertThrows(IllegalStateException::class.java) { ConfigMigrator.readVersion(parse("""{"version":1}""")) }
        assertTrue(ConfigMigrator.parseVersion("2.0.0") > ConfigMigrator.CURRENT)
        assertEquals(ConfigMigrator.CURRENT.major, ConfigMigrator.parseVersion("1.2.0").major)
        assertEquals(ConfigMigrator.LEGACY, ConfigMigrator.readVersion(parse("{}")))
    }

    @Test
    @DisplayName("Migration steps are ordered and within CURRENT")
    fun stepsAreOrdered() {
        val versions = ConfigMigrator.steps.map { it.version }
        assertEquals(versions.sorted(), versions)
        assertTrue(versions.last() <= ConfigMigrator.CURRENT)
    }
}