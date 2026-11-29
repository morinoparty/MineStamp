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
import java.awt.Rectangle
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * スタンプの画像を、boop の小さな絵文字用に十数ドット四方のドット絵へ縮小する。
 *
 * 8〜12 ピクセル程度まで縮めるため、1 ピクセルだけを拾う間引きではなく、セル内の平均色を使う（エイリアシングを防ぐ）。
 * 透明度もセル内で平均し、半分以上が不透明なセルだけを描画する。
 */
object BoopImageSampler {
    // セルを描画する不透明度の割合のしきい値
    private const val COVERAGE_THRESHOLD = 0.5

    // 余白の判定に使うアルファ値のしきい値（ほぼ透明なピクセルは余白とみなす）
    private const val ALPHA_THRESHOLD = 16

    /**
     * 画像を縮小してドット絵にする。
     *
     * 透明な余白を切り落としてから、長いほうの辺が [maxDots] ドットになる正方形のセルに区切って平均する。
     * 短いほうの辺のドット数は縦横比から決まる。縦長・細長い画像でも行数が [maxDots] を超えないため、テキストが膨れ上がらない。
     *
     * @param image スタンプの画像
     * @param maxDots 長いほうの辺のドット数（1 以上）
     * @return 縮小したドット絵。不透明な部分が無ければ [EmojiPixelGrid.isEmpty] が true になる
     */
    fun sample(
        image: BufferedImage,
        maxDots: Int
    ): EmojiPixelGrid {
        val bounds = opaqueBounds(image) ?: return EmojiPixelGrid(0, 0, emptyList())
        val left = bounds.x
        val top = bounds.y
        val width = bounds.width
        val height = bounds.height
        // 長いほうの辺を基準に 1 セルの大きさを決め、列数と行数はどちらも maxDots 以下に収める
        val longest = maxDots.coerceAtLeast(1)
        val cellSize = max(width, height).toDouble() / longest
        val cols = ceil(width / cellSize).toInt().coerceIn(1, longest)
        val rows = ceil(height / cellSize).toInt().coerceIn(1, longest)
        // 上の行から順に、各セルの平均色（透明なら null）を並べる
        val pixels =
            (0 until rows).flatMap { row ->
                (0 until cols).map { col -> averageCell(image, left, top, width, height, col, row, cellSize) }
            }
        return EmojiPixelGrid(cols, rows, pixels)
    }

    /**
     * 1 セル分のピクセルの平均色を求める。
     *
     * 半透明の縁が黒ずまないよう、色はアルファ値で重み付けして平均する。
     *
     * @return 平均色（0xRRGGBB）。不透明な割合がしきい値未満ならnull
     */
    private fun averageCell(
        image: BufferedImage,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        col: Int,
        row: Int,
        cellSize: Double
    ): Int? {
        // セルが画像の範囲外にはみ出す場合（最下段など）は範囲内だけを平均する
        val x0 = left + (col * cellSize).toInt()
        val x1 = min(left + width, left + max(((col + 1) * cellSize).toInt(), (col * cellSize).toInt() + 1))
        val y0 = top + (row * cellSize).toInt()
        val y1 = min(top + height, top + max(((row + 1) * cellSize).toInt(), (row * cellSize).toInt() + 1))
        if (x0 >= x1 || y0 >= y1) return null

        var alphaSum = 0L
        var redSum = 0L
        var greenSum = 0L
        var blueSum = 0L
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val argb = image.getRGB(x, y)
                val alpha = (argb ushr 24) and 0xFF
                alphaSum += alpha
                redSum += ((argb shr 16) and 0xFF) * alpha.toLong()
                greenSum += ((argb shr 8) and 0xFF) * alpha.toLong()
                blueSum += (argb and 0xFF) * alpha.toLong()
            }
        }
        val pixelCount = (x1 - x0).toLong() * (y1 - y0)
        val coverage = alphaSum.toDouble() / (pixelCount * 0xFF)
        if (coverage < COVERAGE_THRESHOLD || alphaSum == 0L) return null
        val red = (redSum / alphaSum).toInt()
        val green = (greenSum / alphaSum).toInt()
        val blue = (blueSum / alphaSum).toInt()
        return (red shl 16) or (green shl 8) or blue
    }

    /**
     * 透明な余白を除いた、不透明な部分を囲む矩形を求める。
     *
     * @return 不透明な部分を囲む矩形。不透明なピクセルが無ければnull
     */
    private fun opaqueBounds(image: BufferedImage): Rectangle? {
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if ((image.getRGB(x, y) ushr 24) and 0xFF < ALPHA_THRESHOLD) continue
                minX = min(minX, x)
                minY = min(minY, y)
                maxX = max(maxX, x)
                maxY = max(maxY, y)
            }
        }
        if (maxX < 0) return null
        return Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}