/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import com.github.shynixn.mccoroutine.bukkit.launch
import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.boop.data.BoopResult
import dev.nikomaru.minestamp.config.LocalConfig
import dev.nikomaru.minestamp.stamp.Stamp
import dev.nikomaru.minestamp.utils.LangUtils.sendI18nRichMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bukkit.entity.Player
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import java.util.UUID

/**
 * boop（他のプレイヤーの周りに小さなスタンプを浮かび上がらせる）を送る処理の入り口。
 *
 * /boop コマンドと MineAuth の HTTP API の両方がここを呼び、有効・自分宛て・クールダウンの判定と演出の開始を共通化する。
 * スタンプの所持確認と対象プレイヤーの解決は、送り主がオンラインかどうかで方法が違うため呼び出し側で行う。
 */
class BoopService : KoinComponent {
    private val plugin: MineStamp by inject()
    private val cooldown: BoopCooldown by inject()
    private val renderer: BoopRenderer by inject()

    /**
     * boop を送る。条件をすべて満たしたときだけクールダウンを消費し、演出を開始してすぐに戻る（演出の終了は待たない）。
     *
     * Bukkit の状態を読むため、メインスレッドから呼ぶこと。画像の縮小だけは別スレッドで行い、メインスレッドに戻ってから続ける。
     * 縮小した結果が空（描くドットが 1 つも無い）なら、クールダウンを消費せずに [BoopResult.EmptyImage] を返す。
     *
     * @param senderId 送り主の UUID（クールダウンのキー）
     * @param senderName 送り主の名前（相手への通知に使う）
     * @param target boop する相手（オンラインであること）
     * @param stamp 送るスタンプ（送り主が所持していること）
     * @return 結果
     */
    suspend fun boop(
        senderId: UUID,
        senderName: String,
        target: Player,
        stamp: Stamp
    ): BoopResult {
        // reload に追従するよう、設定は呼ばれるたびに Koin から読み直す
        val config = get<LocalConfig>().boop.sanitized()
        if (!config.enabled) return BoopResult.Disabled
        if (!config.allowSelf && senderId == target.uniqueId) return BoopResult.SelfNotAllowed
        // 画像スタンプは大きいことがあり、全ピクセルを走査する縮小でティックを止めないようメインスレッドの外で行う。
        // 何も描けないスタンプでクールダウンを消費したり「送った」と伝えたりしないよう、消費より前に済ませる
        val (text, layout) =
            withContext(Dispatchers.Default) {
                val grid = BoopImageSampler.sample(stamp.getStamp(), config.emoji.accuracy)
                if (grid.isEmpty) null else BoopEmojiText.build(grid) to BoopEmojiText.layout(grid, config.emoji.size)
            } ?: return BoopResult.EmptyImage
        // 縮小を待つ間に相手がログアウトしていたら送らない
        if (!target.isOnline) return BoopResult.TargetOffline
        // 他の条件をすべて確認してから消費するので、失敗した boop ではクールダウンがかからない
        val remaining = cooldown.tryConsume(senderId, (config.cooldownSeconds * MILLIS_PER_SECOND).toLong())
        if (remaining > 0) return BoopResult.OnCooldown(remaining)

        if (config.notifyTarget && senderId != target.uniqueId) {
            target.sendI18nRichMessage("minestamp.boop.received", senderName, stamp.shortCode)
        }
        // 演出はメインスレッドのコルーチンで再生し、呼び出し元（コマンドや HTTP リクエスト）は待たせない
        plugin.launch { renderer.play(target, text, layout, config) }
        return BoopResult.Success(config.animation.durationSeconds)
    }

    companion object {
        private const val MILLIS_PER_SECOND = 1000.0
    }
}