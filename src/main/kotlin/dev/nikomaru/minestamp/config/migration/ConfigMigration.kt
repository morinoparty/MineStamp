/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config.migration

import kotlinx.serialization.json.JsonObject

/**
 * config.json を [version] のスキーマへ書き換える 1 段の移行処理（純粋関数、Strategy パターン）。
 *
 * 実装の規約:
 * - キー名は文字列リテラルで固定し、data class や既定値を参照しない。参照すると、将来 data class が変わったときに
 *   過去の段の意味まで変わってしまうため。
 * - 冪等にする（同じ入力に 2 回適用しても結果が変わらない）。
 * - 欠けた値は埋めない。既定値の補完はデコード後の back-fill に任せる。
 */
interface ConfigMigration {
    /** この段で到達するスキーマバージョン */
    val version: KotlinVersion

    /**
     * 1 つ前のスキーマの JsonObject を受け取り、[version] のスキーマで返す。version キーには触れない。
     *
     * @param config 1 つ前のスキーマの config.json
     * @return [version] のスキーマに書き換えた config.json
     */
    fun migrate(config: JsonObject): JsonObject
}