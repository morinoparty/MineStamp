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
 * ワールド座標系のベクトル（または対象プレイヤーからの相対位置）。
 *
 * Bukkit の Vector に依存させず、演出の幾何計算を純粋関数としてテストできるようにするための型。
 *
 * @property x X 成分（東が正）
 * @property y Y 成分（上が正）
 * @property z Z 成分（南が正）
 */
data class BoopOffset(
    val x: Double,
    val y: Double,
    val z: Double
)