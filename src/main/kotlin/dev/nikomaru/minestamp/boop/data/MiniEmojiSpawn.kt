/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop.data

/**
 * boop で浮かび上がる小さな絵文字 1 つ分の出現情報。
 *
 * @property angle 対象プレイヤーを中心とした出現位置の角度（ラジアン、+X 方向が 0、+Z 方向が π/2）
 * @property radius 対象プレイヤーからの水平距離（ブロック）
 * @property heightOffset 出現時の高さ（足元からのブロック数）
 * @property startTick 演出開始から出現するまでの tick 数
 * @property lifetimeTicks 出現してから消えるまでの tick 数
 */
data class MiniEmojiSpawn(
    val angle: Double,
    val radius: Double,
    val heightOffset: Double,
    val startTick: Int,
    val lifetimeTicks: Int
) {
    /** 消える tick（この tick 以降は表示しない） */
    val endTick: Int get() = startTick + lifetimeTicks
}