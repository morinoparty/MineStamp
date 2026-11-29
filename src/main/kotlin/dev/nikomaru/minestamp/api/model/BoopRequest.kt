/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.api.model

import kotlinx.serialization.Serializable

/**
 * POST /boop のリクエストボディ
 *
 * MineStamp は kotlinx-serialization を自前（Paper の libraries）で読み込むため、MineAuth は既定の Json 設定で
 * ボディを読む。未知のキーは無視されず 400 になるので、ここで宣言したキーだけを送ること。
 *
 * @property target boop する相手のプレイヤー名または UUID（オンラインであること）
 * @property stamp 送るスタンプのショートコード（例: ":thinking-face:"）
 */
@Serializable
data class BoopRequest(
    val target: String,
    val stamp: String
)