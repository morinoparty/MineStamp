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
 * POST /boop のレスポンス。演出の開始を受け付けたことを表す（演出の終了は待たない）
 *
 * @property target 相手の UUID
 * @property targetName 相手のプレイヤー名
 * @property stamp 送ったスタンプのショートコード
 * @property durationSeconds 演出全体の長さ（秒）
 */
@Serializable
data class BoopResponse(
    val target: String,
    val targetName: String,
    val stamp: String,
    val durationSeconds: Double
)