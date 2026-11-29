/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.boop.data.EmojiTextLayout
import dev.nikomaru.minestamp.boop.data.MiniEmojiSpawn
import dev.nikomaru.minestamp.config.boop.BoopConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.random.Random

/**
 * boop の演出を Text Display エンティティで描画する。
 *
 * 小さな絵文字 1 つを 1 体の Text Display で表す。テキストはスタンプのドット絵（[BoopEmojiText]）で、
 * ビルボード（CENTER）なのでどの方向から見ても正面を向く。上昇はテレポートの補間、出現と消滅の拡大縮小は
 * Transformation の補間でクライアントに滑らかに描かせ、サーバーは数 tick ごとに目標の値を送るだけにする。
 *
 * エンティティは保存しない（isPersistent = false）うえ、生きているものを [liveDisplays] で追跡し、
 * 演出の終了時とプラグインの停止時（[removeAll]）に必ず消す。
 */
class BoopRenderer : KoinComponent {
    private val plugin: MineStamp by inject()

    // 再生中の演出が出している Text Display。プラグインの停止時にまとめて消すために追跡する
    private val liveDisplays: MutableSet<TextDisplay> = ConcurrentHashMap.newKeySet()

    /**
     * 対象プレイヤーの周りで演出を再生する。演出が終わるまで戻らない。
     *
     * メインスレッド（mccoroutine の minecraftDispatcher）から呼ぶこと。エンティティの操作はすべてメインスレッドで行う。
     * 画像の縮小とテキストの組み立ては、クールダウンを消費する前に [BoopService] が別スレッドで済ませておく。
     * 対象プレイヤーが動いても絵文字が付いていくよう、位置は毎 tick 読み直して各絵文字をテレポートさせる。
     *
     * @param target boop された（周りに絵文字を出す）プレイヤー
     * @param text ドット絵のテキスト（不変なので、すべての絵文字で使い回す）
     * @param layout テキストの大きさと位置
     * @param config 範囲内に収めた boop の設定（[BoopConfig.sanitized] 済み）
     */
    suspend fun play(
        target: Player,
        text: Component,
        layout: EmojiTextLayout,
        config: BoopConfig
    ) {
        val animation = config.animation
        val spawns = BoopGeometry.planSpawns(animation, Random.Default)
        val totalTicks = BoopGeometry.totalTicks(spawns)
        val world = target.world
        // ビューレンジは 64 ブロックを 1 とした倍率で指定する
        val viewRange = (animation.viewDistance / BLOCKS_PER_VIEW_RANGE).toFloat()
        // 出現中の絵文字（スケジュールの番号 → エンティティ）
        val active = HashMap<Int, TextDisplay>()

        try {
            for (tick in 0..totalTicks) {
                // 途中でログアウトしたり別のワールドへ移ったりしたら演出をやめる
                if (!target.isOnline || target.world != world) break
                val base = target.location
                spawns.forEachIndexed { index, spawn ->
                    if (tick == spawn.startTick) {
                        val center = BoopGeometry.centerAt(spawn, tick, animation.riseHeight) ?: return@forEachIndexed
                        active[index] =
                            spawnDisplay(base.clone().add(center.x, center.y, center.z), text, layout, viewRange)
                        return@forEachIndexed
                    }
                    val display = active[index] ?: return@forEachIndexed
                    updateDisplay(display, spawn, tick, base, layout, animation.riseHeight)
                    if (tick >= spawn.endTick) active.remove(index)
                }
                // ループ 1 回をちょうど 1 tick にする（tick を出現・補間の基準に使うため、壁時計の待ちは使わない）
                awaitNextTick()
            }
        } finally {
            // 途中で止まった場合も含めて、この演出のエンティティを残さない
            active.values.forEach(::removeDisplay)
        }
    }

    /**
     * 次のサーバー tick まで待つ。
     *
     * mccoroutine のディスパッチャーは kotlinx の Delay を実装しておらず、delay(50) はタイマーが切れた後の
     * tick で再開するため 1 回の待ちが 2 tick になりやすい。Bukkit のスケジューラーで 1 tick 後に再開させ、
     * メインスレッドで再開するのでそのまま同じ tick の中でループを続けられる。
     */
    private suspend fun awaitNextTick() =
        suspendCancellableCoroutine<Unit> { cont ->
            // メインスレッドの tick T に予約するので、tick T+1 で実行される
            val task = plugin.server.scheduler.runTaskLater(plugin, Runnable { cont.resume(Unit) }, 1L)
            // 演出が途中で止められたら、予約したタスクも取り消す
            cont.invokeOnCancellation { task.cancel() }
        }

    /**
     * プラグインの停止時に、再生中のすべての演出のエンティティを消す。メインスレッドから呼ぶこと。
     */
    fun removeAll() {
        liveDisplays.toList().forEach(::removeDisplay)
    }

    /**
     * 絵文字 1 つ分の Text Display を、ほぼ大きさ 0 の状態で出す。
     *
     * 出現と同じ tick に変えた Transformation は補間されないため、大きくするのは次の tick 以降に行う。
     *
     * @param location 出す位置（絵文字の中心）
     * @param text ドット絵のテキスト
     * @param layout テキストの大きさと位置
     * @param viewRange ビューレンジ（64 ブロックを 1 とした倍率）
     * @return 出した Text Display
     */
    private fun spawnDisplay(
        location: Location,
        text: Component,
        layout: EmojiTextLayout,
        viewRange: Float
    ): TextDisplay =
        location.world.spawn(location, TextDisplay::class.java) { display ->
            // 演出用の一時的なエンティティなので、チャンクと一緒に保存しない
            display.isPersistent = false
            display.text(text)
            // どの方向から見ても正面を向ける
            display.billboard = Display.Billboard.CENTER
            // 行ごとに右端の透明なドットを省いているため、左揃えにして列を揃える
            display.alignment = TextDisplay.TextAlignment.LEFT
            display.lineWidth = layout.lineWidth
            // 既定の半透明の灰色の背景を消す
            display.isDefaultBackground = false
            display.backgroundColor = Color.fromARGB(0, 0, 0, 0)
            // ドットと同じ色の影でグリフ同士の隙間を埋める（BoopEmojiText 参照）
            display.isShadowed = true
            display.isSeeThrough = false
            // 夜や屋内でも暗くならないよう明るさを固定する
            display.brightness = Display.Brightness(FULL_BRIGHTNESS, FULL_BRIGHTNESS)
            display.viewRange = viewRange
            // 毎 tick のテレポートをクライアントで補間させ、上昇を滑らかに見せる
            display.teleportDuration = TELEPORT_DURATION_TICKS
            display.transformation = transformation(layout, HIDDEN_SCALE)
            liveDisplays.add(display)
        }

    /**
     * 出現中の絵文字を 1 tick 分進める。位置を対象プレイヤーに合わせて動かし、必要なら拡大・縮小を始め、寿命が尽きたら消す。
     *
     * @param display 絵文字の Text Display
     * @param spawn 絵文字の出現情報
     * @param tick 演出開始からの tick
     * @param base 対象プレイヤーの現在位置（足元）
     * @param layout テキストの大きさと位置
     * @param riseHeight 寿命の間に浮かび上がる高さ
     */
    private fun updateDisplay(
        display: TextDisplay,
        spawn: MiniEmojiSpawn,
        tick: Int,
        base: Location,
        layout: EmojiTextLayout,
        riseHeight: Double
    ) {
        val center = BoopGeometry.centerAt(spawn, tick, riseHeight)
        if (center == null) {
            // 寿命が尽きた（縮みきった）ので消す
            removeDisplay(display)
            return
        }
        display.teleport(base.clone().add(center.x, center.y, center.z))
        when (tick) {
            // 出現の直後にふっと大きくする
            spawn.startTick + BoopGeometry.POP_IN_DELAY_TICKS ->
                interpolateTo(display, transformation(layout, 1.0), BoopGeometry.POP_IN_TICKS)
            // 寿命の最後にふっと縮めて消す
            BoopGeometry.shrinkStartTick(spawn) ->
                interpolateTo(display, transformation(layout, HIDDEN_SCALE), spawn.endTick - tick)
        }
    }

    /**
     * Transformation を指定した tick 数かけて補間しながら変える。
     *
     * 補間の開始を今の tick にするため、毎回 interpolationDelay を 0 に設定し直す。
     */
    private fun interpolateTo(
        display: TextDisplay,
        transformation: Transformation,
        ticks: Int
    ) {
        display.interpolationDelay = 0
        display.interpolationDuration = ticks.coerceAtLeast(1)
        display.transformation = transformation
    }

    /**
     * 大きさの倍率をかけた Transformation を作る。縦の中心がエンティティの位置から動かないよう、移動量にも倍率をかける。
     *
     * @param layout テキストの大きさと位置
     * @param factor 大きさの倍率（1 が通常の大きさ）
     */
    private fun transformation(
        layout: EmojiTextLayout,
        factor: Double
    ): Transformation =
        Transformation(
            Vector3f(0f, (layout.translationY * factor).toFloat(), 0f),
            AxisAngle4f(),
            Vector3f((layout.scaleX * factor).toFloat(), (layout.scaleY * factor).toFloat(), 1f),
            AxisAngle4f()
        )

    /** Text Display を消して、追跡から外す */
    private fun removeDisplay(display: TextDisplay) {
        liveDisplays.remove(display)
        if (display.isValid) display.remove()
    }

    companion object {
        // ビューレンジ 1.0 に相当するブロック数
        private const val BLOCKS_PER_VIEW_RANGE = 64.0

        // 明るさの最大値（ブロックの光・空の光）
        private const val FULL_BRIGHTNESS = 15

        // テレポートを補間する tick 数。毎 tick テレポートするので、少しだけ長くして揺れを抑える
        private const val TELEPORT_DURATION_TICKS = 2

        // 出現直後と消える直前の大きさの倍率（0 だと行列が潰れるためごく小さい値にする）
        private const val HIDDEN_SCALE = 0.01
    }
}