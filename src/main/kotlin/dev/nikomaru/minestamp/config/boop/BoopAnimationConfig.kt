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
 * boop の演出の動きの設定（config.json の boop.animation）。
 *
 * 小さな絵文字は対象プレイヤーを囲む輪の上に少しずつ時間をずらして現れ、寿命の間に [riseHeight] だけ浮かび上がってから消える。
 *
 * @property durationSeconds 演出全体の長さ（秒）。最後の絵文字もこの時間内に消える
 * @property emojiCount 1 回の boop で出す小さな絵文字の数
 * @property emojiLifetimeSeconds 絵文字 1 つが現れてから消えるまでの秒数
 * @property riseHeight 絵文字 1 つが寿命の間に浮かび上がる高さ（ブロック）
 * @property radius 対象プレイヤーから絵文字までの水平距離（ブロック）
 * @property startHeightOffset 絵文字が現れる高さ（対象プレイヤーの足元からのブロック数）
 * @property viewDistance 演出が見える距離（ブロック）
 */
@Serializable
data class BoopAnimationConfig(
    val durationSeconds: Double = 5.0,
    val emojiCount: Int = 16,
    val emojiLifetimeSeconds: Double = 2.4,
    val riseHeight: Double = 0.8,
    val radius: Double = 1.4,
    val startHeightOffset: Double = 0.3,
    val viewDistance: Double = 48.0
) {
    /**
     * 設定ミスでエンティティが大量に出たり、演出が終わらなかったりしないよう、各値を安全な範囲に収めた設定を返す。
     *
     * @return 範囲内に収めた設定
     */
    fun sanitized(): BoopAnimationConfig {
        // 長すぎる演出はクールダウンより長く居座るため上限を設ける
        val duration = durationSeconds.coerceIn(MIN_SECONDS, MAX_DURATION_SECONDS)
        return copy(
            durationSeconds = duration,
            // 0 個では何も起きず、多すぎるとエンティティが増えすぎるため範囲を絞る
            emojiCount = emojiCount.coerceIn(1, MAX_EMOJI_COUNT),
            // 寿命は演出全体より長くできない（最後の絵文字が演出の終わりまでに消えるようにする）
            emojiLifetimeSeconds = emojiLifetimeSeconds.coerceIn(MIN_SECONDS, duration),
            riseHeight = riseHeight.coerceIn(0.0, MAX_DISTANCE),
            radius = radius.coerceIn(0.0, MAX_DISTANCE),
            startHeightOffset = startHeightOffset.coerceIn(-MAX_DISTANCE, MAX_DISTANCE),
            // ビューレンジはクライアントの描画距離の倍率になるため、極端な値は避ける
            viewDistance = viewDistance.coerceIn(1.0, MAX_VIEW_DISTANCE)
        )
    }

    companion object {
        // 1 tick 未満の時間は意味がないため、秒数の下限は数 tick 分にする
        private const val MIN_SECONDS = 0.2
        private const val MAX_DURATION_SECONDS = 30.0
        private const val MAX_EMOJI_COUNT = 64

        // 半径・高さ・上昇量の上限（ブロック）
        private const val MAX_DISTANCE = 5.0
        private const val MAX_VIEW_DISTANCE = 128.0
    }
}