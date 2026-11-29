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
import dev.nikomaru.minestamp.boop.data.EmojiTextLayout
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import kotlin.math.max

/**
 * ドット絵を、リソースパック無しで Text Display に表示できるテキストへ変換する（純粋関数）。
 *
 * バニラのフォントの寸法（クライアント 26.2 の ascii.png とフォント定義で確認）に合わせている。
 * - 「█」は幅 8 ピクセルのグリフで、送り幅は 9（グリフの右に 1 ピクセルの隙間ができる）
 * - 半角スペースの送り幅は 4、太字にすると太字の分の 1 が足されて 5 になる
 * - Text Display の行の高さは 10（グリフの高さ 8 + 行間 2）
 *
 * 透明なドットは「太字のスペース + 通常のスペース」（5 + 4 = 9）で「█」1 つと同じ幅を空け、列がずれないようにする。
 * 1 ドットの枠（横 9・縦 10）に対してグリフは 8 x 8 しかないため、残りの隙間は次の 2 つで埋める。
 * - ドットと同じ色の影（右下に 1 ピクセルずれて描かれる）で、右の 1 列と下の 1 行（8 行目）を埋める
 * - 下線（8 行目に引かれ、その影が 9 行目に描かれる）で、行間の最後の 1 行を埋める
 */
object BoopEmojiText {
    /** ドット 1 つを描く文字（全面が塗られたブロック） */
    const val PIXEL_GLYPH = '█'

    /** 「█」の送り幅（テキストのピクセル） */
    const val PIXEL_ADVANCE = 9

    /** Text Display の 1 行の高さ（テキストのピクセル） */
    const val LINE_HEIGHT = 10

    /** Text Display のテキスト 1 ピクセルの大きさ（ブロック） */
    const val BLOCKS_PER_TEXT_PIXEL = 0.025

    // 行幅に足す余裕。影の分などで行幅ちょうどだと折り返されることがあるため
    private const val LINE_WIDTH_MARGIN = 16

    // 透明なドットを空けるための半角スペース（太字と通常の 2 つで 1 ドット分）
    private const val SPACE = " "

    // 影の色を不透明にするためのアルファ値
    private const val OPAQUE_ALPHA = 0xFF shl 24

    /**
     * ドット絵をテキストに変換する。
     *
     * 同じ色が続くドットは 1 つのコンポーネントにまとめ、送るデータを小さくする。
     * 各行の右端にある透明なドットは描かない（左揃えで表示するため、右側を空けなくても列はずれない）。
     *
     * @param grid ドット絵
     * @return 行ごとに改行で区切ったテキスト。Text Display は左揃え・影ありで表示すること
     */
    fun build(grid: EmojiPixelGrid): Component {
        // TextComponent.Builder#build は Adventure のバージョンで戻り値の型が変わり、古い Paper で NoSuchMethodError になる。
        // そのためビルダーを使わず、子のリストを textOfChildren でまとめる
        val children = mutableListOf<Component>()
        for (row in 0 until grid.rows) {
            if (row > 0) children.add(Component.newline())
            // 右端の透明なドットを除いた、この行で描く列数
            val visibleColumns = (grid.columns - 1 downTo 0).firstOrNull { grid[it, row] != null }?.plus(1) ?: 0
            var column = 0
            while (column < visibleColumns) {
                // 同じ色（または透明）が続く範囲をまとめる
                val color = grid[column, row]
                var end = column + 1
                while (end < visibleColumns && grid[end, row] == color) end++
                appendRun(children, color, end - column)
                column = end
            }
        }
        return Component.textOfChildren(*children.toTypedArray())
    }

    /**
     * 同じ色が続くドットを 1 つのコンポーネントとして追加する。
     *
     * @param children 追加先
     * @param color 色（0xRRGGBB）。透明なら null
     * @param count 続くドットの数
     */
    private fun appendRun(
        children: MutableList<Component>,
        color: Int?,
        count: Int
    ) {
        if (color == null) {
            // 太字のスペース（5）と通常のスペース（4）で「█」と同じ 9 ピクセルを空ける
            children.add(Component.text(SPACE.repeat(count)).decoration(TextDecoration.BOLD, true))
            children.add(Component.text(SPACE.repeat(count)).decoration(TextDecoration.BOLD, false))
            return
        }
        // 影をドットと同じ色にして右と下の 1 ピクセルの隙間を埋め、下線（とその影）で行間を埋める
        children.add(
            Component
                .text(PIXEL_GLYPH.toString().repeat(count), TextColor.color(color))
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.UNDERLINED, true)
                .shadowColor(ShadowColor.shadowColor(OPAQUE_ALPHA or color))
        )
    }

    /**
     * ドット絵を、長いほうの辺が指定した大きさになるように表示するための大きさと位置を求める。
     *
     * ドット 1 つは横 [PIXEL_ADVANCE]・縦 [LINE_HEIGHT] ピクセルなので、縦の倍率を 9/10 にして正方形に見せる。
     * Text Display のテキストはエンティティの位置から上へ描かれるため、縦の中心が位置に来るよう下へずらす。
     *
     * @param grid ドット絵
     * @param size 表示する長いほうの辺の長さ（ブロック）
     * @return 大きさと位置
     */
    fun layout(
        grid: EmojiPixelGrid,
        size: Double
    ): EmojiTextLayout {
        val columns = grid.columns.coerceAtLeast(1)
        // 縦長のドット絵でも size を超えないよう、列数と行数の多いほうに合わせる
        val longest = max(columns, grid.rows)
        val scaleX = size / (longest * PIXEL_ADVANCE * BLOCKS_PER_TEXT_PIXEL)
        val scaleY = scaleX * PIXEL_ADVANCE / LINE_HEIGHT
        // テキスト全体の高さ（最後の行の下の行間 1 ピクセルは描かれない）
        val heightPixels = grid.rows * LINE_HEIGHT - 1
        val translationY = -heightPixels * BLOCKS_PER_TEXT_PIXEL * scaleY / 2
        return EmojiTextLayout(scaleX, scaleY, translationY, columns * PIXEL_ADVANCE + LINE_WIDTH_MARGIN)
    }
}