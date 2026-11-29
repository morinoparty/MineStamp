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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * config.json のスキーマバージョンを読み取り、登録された移行処理を順に適用する。
 *
 * キーを足すだけの minor 上げでは段を追加しない（back-fill がキーを補い、[migrate] が version を [CURRENT] に上げる）。
 * キーの移動・改名・削除・型や意味の変更では major を上げ、[steps] に段を 1 つ追加する。
 */
object ConfigMigrator {
    /** MAJOR.MINOR.PATCH に厳密に一致する形式（各桁は 3 桁まで） */
    private val VERSION_PATTERN = Regex("""^(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})$""")

    /** KotlinVersion が各桁で受け付ける最大値 */
    private const val MAX_COMPONENT = 255

    /** version キーの無い旧形式の config.json を表すバージョン */
    val LEGACY = KotlinVersion(0, 0, 0)

    /** 移行の段。version の昇順に並べる */
    internal val steps: List<ConfigMigration> = listOf(LegacyConfigMigration)

    /** このプラグインが扱う config.json のスキーマバージョン */
    val CURRENT: KotlinVersion = parseVersion(LocalConfig.CURRENT_VERSION)

    /**
     * "1.0.0" 形式の文字列をバージョンに変換する。
     *
     * @param raw config.json の version の値
     * @return 変換したバージョン
     * @throws IllegalStateException 形式が正しくないか、桁が 255 を超える場合
     */
    fun parseVersion(raw: String): KotlinVersion {
        val match = VERSION_PATTERN.matchEntire(raw) ?: throw invalidVersion(raw)
        val (major, minor, patch) = match.destructured.toList().map { it.toInt() }
        // KotlinVersion は各桁 0..255 しか受け付けない
        if (listOf(major, minor, patch).any { it > MAX_COMPONENT }) throw invalidVersion(raw)
        return KotlinVersion(major, minor, patch)
    }

    /**
     * 生の config.json から version を読む。必ずデコードより前に呼ぶ。
     *
     * @param obj ファイルから読んだ config.json
     * @return version が無ければ [LEGACY]、あればその値
     * @throws IllegalStateException version が文字列でない、または形式が正しくない場合
     */
    fun readVersion(obj: JsonObject): KotlinVersion {
        val element = obj["version"] ?: return LEGACY
        // 数値や null、オブジェクトは文字列として書かれていないため不正とみなす
        val primitive = element as? JsonPrimitive
        if (primitive == null || !primitive.isString) throw invalidVersion(element.toString())
        return parseVersion(primitive.content)
    }

    /**
     * [from] より新しく [CURRENT] 以下の段を昇順に適用し、version を [CURRENT] にする。
     *
     * @param config 生の config.json
     * @param from [readVersion] で読んだバージョン
     * @return [CURRENT] のスキーマに移行した config.json
     */
    fun migrate(
        config: JsonObject,
        from: KotlinVersion
    ): JsonObject {
        val migrated =
            steps
                .filter { it.version > from && it.version <= CURRENT }
                .fold(config) { acc, step -> withVersion(step.migrate(acc), step.version) }
        // 段の無い minor / patch 上げでもファイルの version を CURRENT にそろえる
        return withVersion(migrated, CURRENT)
    }

    /** version キーを先頭に置き直した JsonObject を返す（その他のキーの並び順は保つ） */
    private fun withVersion(
        config: JsonObject,
        version: KotlinVersion
    ): JsonObject = JsonObject(mapOf("version" to JsonPrimitive(version.toString())) + (config - "version"))

    /** 不正な version に対する例外 */
    private fun invalidVersion(raw: String) =
        IllegalStateException("config.json has an invalid version: \"$raw\" (expected e.g. \"1.0.0\")")
}