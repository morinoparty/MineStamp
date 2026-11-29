/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config.storage

import kotlinx.serialization.Serializable

/**
 * スタンプ画像・プレイヤーデータ・共有設定の保存先。config.json の storage セクションに対応する。
 *
 * @property type 保存先の種類
 * @property s3 [type] が [FileType.S3] のときの接続先（LOCAL のときは null でよい）
 */
@Serializable
data class StorageConfig(
    val type: FileType = FileType.LOCAL,
    val s3: S3Config? = null
)