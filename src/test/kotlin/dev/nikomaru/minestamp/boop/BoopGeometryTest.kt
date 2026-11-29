/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import dev.nikomaru.minestamp.config.boop.BoopAnimationConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import kotlin.math.hypot
import kotlin.random.Random

/**
 * boop の演出の時間・位置の計算と、画像の縮小を確認するテスト
 */
class BoopGeometryTest {
    private val config = BoopAnimationConfig().sanitized()

    @Test
    @DisplayName("Spawns are staggered and all finish within the duration")
    fun spawnsAreStaggered() {
        val spawns = BoopGeometry.planSpawns(config, Random(42))
        assertEquals(config.emojiCount, spawns.size)
        // 一斉に出ず、出現 tick が複数に分かれていること
        assertTrue(spawns.map { it.startTick }.distinct().size > config.emojiCount / 2)
        // 出現順に並び、最後の絵文字も演出の長さ以内に消えること
        assertEquals(spawns.sortedBy { it.startTick }, spawns)
        assertTrue(BoopGeometry.totalTicks(spawns) <= BoopGeometry.secondsToTicks(config.durationSeconds))
    }

    @Test
    @DisplayName("Mini emoji rises within the radius, shrinks after popping in and vanishes after its lifetime")
    fun emojiRisesWithinRadius() {
        BoopGeometry.planSpawns(config, Random(7)).forEach { spawn ->
            assertNull(BoopGeometry.centerAt(spawn, spawn.startTick - 1, config.riseHeight))
            val first = BoopGeometry.centerAt(spawn, spawn.startTick, config.riseHeight)!!
            val last = BoopGeometry.centerAt(spawn, spawn.endTick - 1, config.riseHeight)!!
            // 時間とともに上昇し、上昇量は設定の高さを超えないこと
            assertTrue(last.y > first.y)
            assertTrue(last.y - first.y <= config.riseHeight)
            // 半径（ばらつき込み）の範囲内に収まること
            assertTrue(hypot(first.x, first.z) <= config.radius * 1.2)
            // 大きくなり終わってから縮み始め、寿命の終わりまでに縮みきること
            val shrink = BoopGeometry.shrinkStartTick(spawn)
            assertTrue(shrink >= spawn.startTick + BoopGeometry.POP_IN_DELAY_TICKS + BoopGeometry.POP_IN_TICKS)
            assertTrue(shrink < spawn.endTick)
            // 寿命が尽きたら表示しないこと
            assertNull(BoopGeometry.centerAt(spawn, spawn.endTick, config.riseHeight))
        }
    }

    @Test
    @DisplayName("Image is downsampled to the requested columns with transparent cells as null")
    fun downsamplesImage() {
        // 左半分だけ赤で塗り、右上の 1 マスだけ青にした 40x40 の画像。それ以外は透明
        val image = BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB)
        for (x in 0 until 20) for (y in 0 until 40) image.setRGB(x, y, 0xFFFF0000.toInt())
        for (x in 36 until 40) for (y in 0 until 4) image.setRGB(x, y, 0xFF0000FF.toInt())
        val grid = BoopImageSampler.sample(image, 10)
        // 余白が無いので 40x40 を横 10 列 × 縦 10 行で表す
        assertEquals(10, grid.columns)
        assertEquals(10, grid.rows)
        assertEquals(0xFF0000, grid[0, 5])
        assertEquals(0x0000FF, grid[9, 0])
        // 右半分の透明な部分は null になること
        assertNull(grid[7, 5])
    }

    @Test
    @DisplayName("Tall image keeps both dimensions within the requested dots")
    fun tallImageIsBounded() {
        // 余白を切り落とすと 2x512 になる縦長の棒。行数が膨れ上がらず、長いほうの辺が指定のドット数になること
        val image = BufferedImage(10, 512, BufferedImage.TYPE_INT_ARGB)
        for (x in 4 until 6) for (y in 0 until 512) image.setRGB(x, y, 0xFF00FF00.toInt())
        val grid = BoopImageSampler.sample(image, 32)
        assertEquals(32, grid.rows)
        assertEquals(1, grid.columns)
        assertEquals(0x00FF00, grid[0, 0])
    }
}