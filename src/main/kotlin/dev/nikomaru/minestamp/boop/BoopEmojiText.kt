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
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import kotlin.math.max

/**
 * ドット絵を、リソースパック無しで Text Display に表示できるテキストへ変換する（純粋関数）。
 *
 * フォントは minecraft:uniform（unifont）に固定する。既定のフォント（minecraft:default）のままだと、
 * クライアントで「ユニコードフォントを強制」を有効にしたプレイヤーには「█」が unifont で描かれ、
 * 送り幅が 9 から 5 に変わってドット絵が横に潰れる。uniform に固定すれば、設定によらず同じ寸法になる。
 *
 * 寸法はクライアント 26.4.1 の UnihexProvider とフォント定義で確認した。
 * - 「█」は unifont の 8 x 16 のグリフを半分の大きさで描くので、幅 4・高さ 8 で、送り幅は 8 / 2 + 1 = 5
 * - 半角スペースは default と同じ space プロバイダーで送り幅 4、太字にすると太字の分の 1 が足されて 5 になる
 * - Text Display の行の高さは 10（グリフの高さ 8 + 行間 2）
 *
 * 透明なドットは太字のスペース 1 つ（5）で「█」1 つと同じ幅を空け、列がずれないようにする。
 * 1 ドットの枠（横 5・縦 10）に対してグリフは 4 x 8 しかないため、残りの隙間は次の 2 つで埋める。
 * - ドットと同じ色の影（unifont では右下に 0.5 ピクセルずれて描かれる）で、右と下を 0.5 ピクセルずつ埋める
 * - 下線（8 行目に引かれ、その影が 0.5 ピクセル下に描かれる）で、行間を埋める
 * 影のずれが 0.5 しかないため、列の右と行の下に 0.5 ピクセルの隙間が残る。
 */
object BoopEmojiText {
    /** ドット 1 つを描く文字（全面が塗られたブロック） */
    const val PIXEL_GLYPH = '█'

    /** 「█」の送り幅（テキストのピクセル、uniform フォント） */
    const val PIXEL_ADVANCE = 5

    /** Text Display の 1 行の高さ（テキストのピクセル） */
    const val LINE_HEIGHT = 10

    /** Text Display のテキスト 1 ピクセルの大きさ（ブロック） */
    const val BLOCKS_PER_TEXT_PIXEL = 0.025

    // 行幅に足す余裕。影の分などで行幅ちょうどだと折り返されることがあるため
    private const val LINE_WIDTH_MARGIN = 16

    // 透明なドットを空けるための半角スペース（太字にすると 1 つで 1 ドット分）
    private const val SPACE = " "

    // 寸法がクライアントの設定で変わらないよう、ドット絵のテキストに使うフォント
    private val UNIFORM_FONT = Key.key("uniform")

    // 影の色を不透明にするためのアルファ値
    private const val OPAQUE_ALPHA = 0xFF shl 24

    /**
     * ドット絵をテキストに変換する。
     *
     * 同じ色が続くドットは 1 つのコンポーネントにまとめ、送るデータを小さくする。
     * 各行の右端にある透明なドットは描かない（左揃えで表示するため、右側を空けなくても列はずれない）。
     *
     * @param grid ドット絵
     * @return 行ごとに改行で区切ったテキスト（フォントは uniform）。Text Display は左揃え・影ありで表示すること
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
        // 子はすべて親のフォントを引き継ぐので、まとめた親に uniform を指定する
        return Component.textOfChildren(*children.toTypedArray()).font(UNIFORM_FONT)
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
            // 太字のスペース（5）で「█」と同じ 5 ピクセルを空ける
            children.add(Component.text(SPACE.repeat(count)).decoration(TextDecoration.BOLD, true))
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
     * ドット 1 つは横 [PIXEL_ADVANCE]・縦 [LINE_HEIGHT] ピクセルなので、縦の倍率を 5/10 にして正方形に見せる。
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