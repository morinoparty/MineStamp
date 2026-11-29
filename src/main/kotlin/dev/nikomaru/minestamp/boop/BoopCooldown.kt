/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * boop の送り主ごとのクールダウンを管理する。
 *
 * コマンドと HTTP API で同じインスタンス（Koin の single）を共有し、どちらから送っても同じクールダウンがかかるようにする。
 * 最後に送った時刻だけを保持し、クールダウンの長さは判定のたびに受け取るため、reload で秒数を変えてもすぐ反映される。
 *
 * @param clock 現在時刻（ミリ秒）を返す関数。テストで時刻を差し替えるために注入できるようにする
 */
class BoopCooldown(
    private val clock: () -> Long = System::currentTimeMillis
) {
    // コマンド（メインスレッド）と HTTP（MineAuth のスレッド）の両方から触られ得るため並行マップを使う
    private val lastUsed: MutableMap<UUID, Long> = ConcurrentHashMap()

    /**
     * クールダウンの残り時間を返す。消費はしない。
     *
     * @param sender 送り主の UUID
     * @param cooldownMillis クールダウンの長さ（ミリ秒）
     * @return 残りミリ秒。クールダウン中でなければ 0
     */
    fun remainingMillis(
        sender: UUID,
        cooldownMillis: Long
    ): Long {
        val last = lastUsed[sender] ?: return 0
        return (last + cooldownMillis - clock()).coerceAtLeast(0)
    }

    /**
     * クールダウン中でなければ、今の時刻で消費する。
     *
     * 確認と消費を 1 回の compute で行い、コマンドと HTTP がほぼ同時に来ても二重に通らないようにする。
     * boop の他の条件（有効か・自分宛てか）を確認し終えてから呼ぶことで、成功したときだけ消費する。
     *
     * @param sender 送り主の UUID
     * @param cooldownMillis クールダウンの長さ（ミリ秒）
     * @return 消費できた場合は 0、クールダウン中の場合は残りミリ秒
     */
    fun tryConsume(
        sender: UUID,
        cooldownMillis: Long
    ): Long {
        val now = clock()
        var remaining = 0L
        lastUsed.compute(sender) { _, last ->
            val left = if (last == null) 0 else last + cooldownMillis - now
            if (left > 0) {
                // クールダウン中は時刻を更新せず、残り時間だけを返す
                remaining = left
                last
            } else {
                now
            }
        }
        return remaining
    }
}