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
 * ドット絵のテキストを Text Display に表示するときの大きさと位置。
 *
 * Text Display のテキストは文字の送り幅と行の高さが違うため、縦横で別の倍率をかけてドットを正方形にする。
 *
 * @property scaleX 横方向の倍率（Transformation の scale.x）
 * @property scaleY 縦方向の倍率（Transformation の scale.y）
 * @property translationY テキストの縦の中心をエンティティの位置に合わせるための移動量（ブロック、Transformation の translation.y）
 * @property lineWidth 行が折り返されないようにするための行幅（テキストのピクセル）
 */
data class EmojiTextLayout(
    val scaleX: Double,
    val scaleY: Double,
    val translationY: Double,
    val lineWidth: Int
)