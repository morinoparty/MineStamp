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
 * /boop（他のプレイヤーの周りに小さな絵文字を浮かび上がらせる演出）の設定。
 *
 * config.json の boop セクションに対応する。値はコマンド・HTTP API の実行時に毎回読み直すため、
 * /minestamp reload で即座に反映される。演出の動きは [animation]、絵文字 1 つの描画は [emoji] にまとめる。
 *
 * @property enabled false の場合、/boop と HTTP API の両方を無効にする
 * @property cooldownSeconds 同じ送り主が次の boop を送れるまでの秒数（コマンドと HTTP API で共有）
 * @property allowSelf true の場合、自分自身に boop できる
 * @property notifyTarget true の場合、boop された相手にチャットで通知する
 * @property animation 演出の長さ・出現数・動き・表示範囲の設定
 * @property emoji 小さな絵文字 1 つの大きさと描画の細かさの設定
 */
@Serializable
data class BoopConfig(
    val enabled: Boolean = true,
    val cooldownSeconds: Double = 10.0,
    val allowSelf: Boolean = false,
    val notifyTarget: Boolean = true,
    val animation: BoopAnimationConfig = BoopAnimationConfig(),
    val emoji: BoopEmojiConfig = BoopEmojiConfig()
) {
    /**
     * 設定ミスで大量のエンティティが出たり、演出が終わらなかったりしないよう、各値を安全な範囲に収めた設定を返す。
     *
     * 入れ子のセクションはそれぞれの sanitized() に任せる。
     *
     * @return 範囲内に収めた設定
     */
    fun sanitized(): BoopConfig =
        copy(
            // 負のクールダウンは意味がないため 0 に丸める
            cooldownSeconds = cooldownSeconds.coerceAtLeast(0.0),
            animation = animation.sanitized(),
            emoji = emoji.sanitized()
        )
}