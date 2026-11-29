/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import dev.nikomaru.minestamp.boop.data.EmojiPixelGrid
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextDecoration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * ドット絵を Text Display 用のテキストへ変換する処理を確認するテスト
 */
class BoopEmojiTextTest {
    // 透明なドット（null）を行頭・行中・行末に含む 4x3 のドット絵
    private val red = 0xFF0000
    private val blue = 0x0000FF
    private val grid =
        EmojiPixelGrid(
            4,
            3,
            listOf(
                null,
                red,
                red,
                null,
                red,
                null,
                blue,
                blue,
                null,
                null,
                null,
                null
            )
        )

    @Test
    @DisplayName("Every row keeps its columns aligned to the block glyph advance")
    fun rowsStayAligned() {
        val lines = lineAdvances(BoopEmojiText.build(grid))
        // 3 行に分かれ、各行の幅は右端の透明なドットを除いた列数 × 「█」の送り幅になること
        assertEquals(listOf(3, 4, 0).map { it * BoopEmojiText.PIXEL_ADVANCE }, lines)
        // ドットは行間を埋めるため下線付きで、影の色はドットと同じ不透明な色になること
        val pixel =
            BoopEmojiText.build(grid).children().first {
                (it as TextComponent).content().contains(BoopEmojiText.PIXEL_GLYPH)
            }
        assertEquals(TextDecoration.State.TRUE, pixel.decoration(TextDecoration.UNDERLINED))
        assertEquals(0xFFFF0000.toInt(), pixel.shadowColor()?.value())
    }

    @Test
    @DisplayName("Layout makes pixels square at the requested width")
    fun layoutIsSquare() {
        val layout = BoopEmojiText.layout(grid, 0.5)
        // 横幅がちょうど 0.5 ブロックになり、ドットの縦横の大きさが等しいこと
        val pixelWidth = BoopEmojiText.PIXEL_ADVANCE * BoopEmojiText.BLOCKS_PER_TEXT_PIXEL * layout.scaleX
        val pixelHeight = BoopEmojiText.LINE_HEIGHT * BoopEmojiText.BLOCKS_PER_TEXT_PIXEL * layout.scaleY
        assertEquals(0.5, pixelWidth * grid.columns, 1e-9)
        assertEquals(pixelWidth, pixelHeight, 1e-9)
        // テキストの縦の中心がエンティティの位置に来るよう下へずらすこと
        assertEquals(
            -(grid.rows * BoopEmojiText.LINE_HEIGHT - 1) * BoopEmojiText.BLOCKS_PER_TEXT_PIXEL * layout.scaleY / 2,
            layout.translationY,
            1e-9
        )
    }

    @Test
    @DisplayName("Layout fits a tall grid to the requested size by its height")
    fun layoutFitsLongerSide() {
        // 横 2 列 × 縦 8 行の縦長のドット絵は、高さ（行数）が 0.5 ブロックになること
        val tall = EmojiPixelGrid(2, 8, List(16) { red })
        val layout = BoopEmojiText.layout(tall, 0.5)
        val pixelHeight = BoopEmojiText.LINE_HEIGHT * BoopEmojiText.BLOCKS_PER_TEXT_PIXEL * layout.scaleY
        assertEquals(0.5, pixelHeight * tall.rows, 1e-9)
    }

    /**
     * バニラのフォントの送り幅（「█」= 9、スペース = 4、太字のスペース = 5）で各行の幅を求める。
     */
    private fun lineAdvances(component: Component): List<Int> {
        val lines = mutableListOf(0)
        component.children().forEach { child ->
            val text = (child as TextComponent).content()
            val bold = child.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE
            text.forEach { char ->
                when (char) {
                    '\n' -> lines.add(0)
                    ' ' -> lines[lines.lastIndex] += if (bold) 5 else 4
                    BoopEmojiText.PIXEL_GLYPH -> lines[lines.lastIndex] += BoopEmojiText.PIXEL_ADVANCE
                    else -> error("unexpected character: $char")
                }
            }
        }
        return lines
    }
}