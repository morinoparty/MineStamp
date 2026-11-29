/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import dev.nikomaru.minestamp.boop.data.BoopOffset
import dev.nikomaru.minestamp.boop.data.MiniEmojiSpawn
import dev.nikomaru.minestamp.config.boop.BoopAnimationConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * boop の演出の時間と位置の計算（純粋関数）。
 *
 * 小さな絵文字を対象プレイヤーを囲む輪の上に少しずつ時間をずらして出現させ、上へ浮かび上がらせてから消す。
 * 絵文字は Text Display のビルボードで描くため、どの方向から見ても正面を向く（向きの計算は要らない）。
 */
object BoopGeometry {
    /** 1 秒あたりの tick 数 */
    const val TICKS_PER_SECOND = 20

    /** 出現してから大きくなり始めるまでの tick 数（出現と同じ tick に変えた大きさは補間されないため 1 tick 空ける） */
    const val POP_IN_DELAY_TICKS = 1

    /** 出現時に大きくなるのにかける tick 数 */
    const val POP_IN_TICKS = 4

    // 黄金角。連続して出現する絵文字が同じ方向に固まらないよう、角度をこの間隔でずらす
    private val GOLDEN_ANGLE = PI * (3 - sqrt(5.0))

    // 角度・半径・高さに加えるばらつきの大きさ
    private const val ANGLE_JITTER = 0.3
    private const val RADIUS_JITTER = 0.15
    private const val HEIGHT_JITTER = 0.4

    // 寿命のうち、最後に縮んで消える区間の割合
    private const val SHRINK_RATIO = 0.25

    /**
     * 小さな絵文字の出現スケジュールを作る。
     *
     * 演出全体の長さから絵文字 1 つの寿命を引いた時間に、出現時刻を均等に（少しばらつかせて）割り振る。
     * こうすると最後の絵文字もちょうど演出の終わりに消える。
     *
     * @param config 範囲内に収めた演出の設定（[BoopAnimationConfig.sanitized] 済み）
     * @param random 乱数。テストでは固定シードを渡す
     * @return 出現順に並んだ絵文字の一覧
     */
    fun planSpawns(
        config: BoopAnimationConfig,
        random: Random
    ): List<MiniEmojiSpawn> {
        val durationTicks = secondsToTicks(config.durationSeconds).coerceAtLeast(1)
        val lifetimeTicks = secondsToTicks(config.emojiLifetimeSeconds).coerceIn(1, durationTicks)
        // 出現させてよい時間の幅。最後に出た絵文字も寿命を全うして演出の終わりに消える
        val window = durationTicks - lifetimeTicks
        val count = config.emojiCount.coerceAtLeast(1)
        val slot = window.toDouble() / count
        return (0 until count).map { index ->
            // 各絵文字に均等な枠を割り当て、枠の中でランダムに出現させる（一斉に出ないようにする）
            val start = (slot * index + random.nextDouble() * slot).toInt().coerceIn(0, window)
            val angle = (index * GOLDEN_ANGLE + random.nextDouble(-ANGLE_JITTER, ANGLE_JITTER)).mod(2 * PI)
            val radius = config.radius * (1 + random.nextDouble(-RADIUS_JITTER, RADIUS_JITTER))
            val height = config.startHeightOffset + random.nextDouble(0.0, HEIGHT_JITTER)
            MiniEmojiSpawn(angle, radius, height, start, lifetimeTicks)
        }
    }

    /**
     * 演出が終わる tick（すべての絵文字が消える tick）を返す。
     *
     * @param spawns 出現スケジュール
     * @return 最後の絵文字が消える tick。空なら 0
     */
    fun totalTicks(spawns: List<MiniEmojiSpawn>): Int = spawns.maxOfOrNull { it.endTick } ?: 0

    /**
     * 指定した tick での絵文字の中心位置（対象プレイヤーの足元からの相対位置）を返す。
     *
     * 寿命の間に [riseHeight] だけ一定の速さで浮かび上がる。
     *
     * @param spawn 絵文字の出現情報
     * @param tick 演出開始からの tick
     * @param riseHeight 寿命の間に浮かび上がる高さ（ブロック）
     * @return 中心位置。まだ出現していないか、すでに消えている場合はnull
     */
    fun centerAt(
        spawn: MiniEmojiSpawn,
        tick: Int,
        riseHeight: Double
    ): BoopOffset? {
        if (tick < spawn.startTick || tick >= spawn.endTick) return null
        // 出現してからの経過時間の割合に比例して上昇させる
        val progress = (tick - spawn.startTick).toDouble() / spawn.lifetimeTicks
        return BoopOffset(
            x = cos(spawn.angle) * spawn.radius,
            y = spawn.heightOffset + riseHeight * progress,
            z = sin(spawn.angle) * spawn.radius
        )
    }

    /**
     * 絵文字が縮み始める tick を返す。この tick から寿命の終わりまでかけて大きさを 0 へ補間する。
     *
     * 出現時に大きくなり終わる前には縮み始めないようにする。
     *
     * @param spawn 絵文字の出現情報
     * @return 縮み始める tick（演出開始から数える）
     */
    fun shrinkStartTick(spawn: MiniEmojiSpawn): Int {
        val shrinkTicks = (spawn.lifetimeTicks * SHRINK_RATIO).roundToInt().coerceAtLeast(1)
        val popInEnd = spawn.startTick + POP_IN_DELAY_TICKS + POP_IN_TICKS
        return (spawn.endTick - shrinkTicks).coerceIn(minOf(popInEnd, spawn.endTick - 1), spawn.endTick - 1)
    }

    /** 秒数を tick 数に変換する（四捨五入） */
    fun secondsToTicks(seconds: Double): Int = (seconds * TICKS_PER_SECOND).roundToInt()
}