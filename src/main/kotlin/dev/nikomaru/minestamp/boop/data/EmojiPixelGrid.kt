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
 * スタンプ画像を縮小したドット絵。
 *
 * @property columns 横方向のドット数
 * @property rows 縦方向のドット数
 * @property pixels 上の行から順に左から並べたドットの色（0xRRGGBB）。透明なドットは null。要素数は columns * rows
 */
data class EmojiPixelGrid(
    val columns: Int,
    val rows: Int,
    val pixels: List<Int?>
) {
    init {
        require(pixels.size == columns * rows) { "pixels must have columns * rows elements" }
    }

    /**
     * 指定したドットの色を返す。
     *
     * @param column 列（0 が左）
     * @param row 行（0 が上）
     * @return 色（0xRRGGBB）。透明なら null
     */
    operator fun get(
        column: Int,
        row: Int
    ): Int? = pixels[row * columns + column]

    /** 不透明なドットが 1 つも無いか */
    val isEmpty: Boolean get() = pixels.all { it == null }
}