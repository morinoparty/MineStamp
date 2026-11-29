/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config.migration

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * version の無い旧形式（0.0.0）の config.json を 1.0.0 のスキーマへ移行する。
 *
 * - type → storage.type、s3Config → storage.s3（null も null のまま移す）
 * - stamp.second → stamp.durationSeconds、stamp.waitSecond → stamp.cooldownSeconds
 * - lang・font・stamp のその他のキー・boop・未知のキーはそのまま残す
 *
 * 移動は「元のキーがあり、かつ移動先が無いときだけ移し、元のキーを消す」ため冪等になる。
 */
object LegacyConfigMigration : ConfigMigration {
    override val version: KotlinVersion = KotlinVersion(1, 0, 0)

    override fun migrate(config: JsonObject): JsonObject {
        val root = config.toMutableMap()
        // 保存先の 2 つのキーを storage セクションにまとめる（storage が無ければ作る）
        val storage = (root["storage"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        moveKey(root, "type", storage, "type")
        moveKey(root, "s3Config", storage, "s3")
        // 移すものが無く元から storage も無い場合は、空のセクションを作らずに back-fill に任せる
        if (storage.isNotEmpty() || "storage" in root) root["storage"] = JsonObject(storage)
        // stamp の秒数のキーを boop と同じ命名に改名する（stamp がオブジェクトでなければ触らない）
        (root["stamp"] as? JsonObject)?.let { stampObject ->
            val stamp = stampObject.toMutableMap()
            moveKey(stamp, "second", stamp, "durationSeconds")
            moveKey(stamp, "waitSecond", stamp, "cooldownSeconds")
            root["stamp"] = JsonObject(stamp)
        }
        return JsonObject(root)
    }

    /**
     * [from] の [fromKey] があり、[to] に [toKey] が無いときだけ値を移し、元のキーを消す。
     *
     * 移動先が既にある場合は管理者が新しい形式で書いた値を優先し、元のキーも消さずに残す（デコード時に無視される）。
     */
    private fun moveKey(
        from: MutableMap<String, JsonElement>,
        fromKey: String,
        to: MutableMap<String, JsonElement>,
        toKey: String
    ) {
        if (fromKey !in from || toKey in to) return
        // remove の戻り値は null 値（JsonNull）を含めて元の値そのもの
        to[toKey] = from.remove(fromKey)!!
    }
}