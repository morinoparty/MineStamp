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
 * boop を送ろうとした結果。
 *
 * コマンドはチャットのメッセージへ、HTTP API はステータスコードへそれぞれ変換する。
 * スタンプの所持確認と対象プレイヤーの解決は呼び出し側で済ませてから boop を呼ぶ。
 */
sealed interface BoopResult {
    /**
     * 演出を開始した。クールダウンはこのときだけ消費する。
     *
     * @property durationSeconds 演出全体の長さ（秒）
     */
    data class Success(
        val durationSeconds: Double
    ) : BoopResult

    /** config で boop が無効になっている */
    data object Disabled : BoopResult

    /** 自分自身への boop は config で禁止されている */
    data object SelfNotAllowed : BoopResult

    /** スタンプの画像を縮小すると描くドットが 1 つも残らない（透明な画像や細すぎる線など）。クールダウンは消費しない */
    data object EmptyImage : BoopResult

    /** 画像の縮小を待つ間に相手がログアウトした。クールダウンは消費しない */
    data object TargetOffline : BoopResult

    /**
     * クールダウン中のため送れない。
     *
     * @property remainingMillis クールダウンが明けるまでの残りミリ秒
     */
    data class OnCooldown(
        val remainingMillis: Long
    ) : BoopResult {
        /** チャットや HTTP のエラーに出す残り秒数（切り上げ。0 秒と表示しないため最低 1） */
        val remainingSeconds: Long get() = ((remainingMillis + 999) / 1000).coerceAtLeast(1)
    }
}