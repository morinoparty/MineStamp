/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config

import kotlinx.serialization.Serializable

/**
 * スタンプ召喚時の描画パラメータ。/minestamp advance では引数で上書きできる。
 *
 * @property durationSeconds スタンプを表示する秒数（1 秒あたり 8 フレーム送るため整数で持つ）
 * @property cooldownSeconds 表示が終わってから次のスタンプを送れるまでの秒数
 * @property size スタンプの大きさ
 * @property particleSize パーティクル 1 つの大きさ
 * @property accuracy 描画の細かさ（画像を縮小するピクセル数）
 */
@Serializable
data class StampRenderConfig(
    val durationSeconds: Int = 3,
    val cooldownSeconds: Double = 5.0,
    val size: Double = 1.8,
    val particleSize: Double = 1.0,
    val accuracy: Int = 32
)