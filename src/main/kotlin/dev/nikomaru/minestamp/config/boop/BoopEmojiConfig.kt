/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config.boop

import kotlinx.serialization.Serializable

/**
 * boop で浮かぶ小さな絵文字 1 つの描画の設定（config.json の boop.emoji）。
 *
 * 絵文字はスタンプ画像を、長いほうの辺が [accuracy] ドットのドット絵に縮小し、Text Display の文字で描く。
 *
 * @property size 絵文字の長いほうの辺の長さ（ブロック）
 * @property accuracy ドット絵の長いほうの辺のドット数。大きいほど細かく描けるが、送る文字数も増える
 */
@Serializable
data class BoopEmojiConfig(
    val size: Double = 0.5,
    val accuracy: Int = 12
) {
    /**
     * 見えないほど小さい絵文字や、文字数が膨れ上がる細かさにならないよう、各値を安全な範囲に収めた設定を返す。
     *
     * @return 範囲内に収めた設定
     */
    fun sanitized(): BoopEmojiConfig =
        copy(
            size = size.coerceIn(MIN_SIZE, MAX_SIZE),
            // 2 列未満では絵にならず、多すぎるとテキストが大きくなりすぎる
            accuracy = accuracy.coerceIn(MIN_ACCURACY, MAX_ACCURACY)
        )

    companion object {
        private const val MIN_SIZE = 0.05
        private const val MAX_SIZE = 3.0
        private const val MIN_ACCURACY = 2
        private const val MAX_ACCURACY = 32
    }
}