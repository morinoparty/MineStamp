/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.command

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.boop.BoopService
import dev.nikomaru.minestamp.boop.data.BoopResult
import dev.nikomaru.minestamp.player.AbstractPlayerStampManager
import dev.nikomaru.minestamp.stamp.Stamp
import dev.nikomaru.minestamp.utils.LangUtils.sendI18nRichMessage
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.incendo.cloud.annotations.Argument
import org.incendo.cloud.annotations.Command
import org.incendo.cloud.annotations.CommandDescription
import org.incendo.cloud.annotations.suggestion.Suggestions
import org.incendo.cloud.context.CommandContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject

/**
 * /boop コマンド。他のプレイヤーの周りに、所持しているスタンプを小さくたくさん浮かび上がらせる。
 *
 * /stamp と同じく権限ノードは付けず、OP でないプレイヤーも使えるようにする
 * （plugin.yml に宣言していない権限ノードは既定で OP だけに許可されるため）。
 */
class BoopCommand : KoinComponent {
    // setCommand は Config.loadConfig より前に呼ばれるため、設定に依存するものは実行時に取得する
    private val plugin: MineStamp by inject()
    private val boopService: BoopService by inject()

    /**
     * 指定したプレイヤーに boop を送る。
     *
     * @param sender 実行者（プレイヤーのみ）
     * @param target 相手のプレイヤー名（オンラインであること）
     * @param stamp 送るスタンプ（実行者が所持していること）
     */
    @Command("boop <target> <stamp>")
    @CommandDescription("Boop another player with a stamp")
    suspend fun boop(
        sender: CommandSender,
        @Argument(value = "target", suggestions = "boop-targets") target: String,
        @Argument("stamp") stamp: Stamp
    ) {
        if (sender !is Player) {
            sender.sendI18nRichMessage("minestamp.only-execute-from-player")
            return
        }
        // cloud のコルーチンがどのスレッドで再開するかに依存しないよう、Bukkit の状態はメインスレッドで扱う
        withContext(plugin.minecraftDispatcher) {
            val targetPlayer = Bukkit.getPlayerExact(target)
            if (targetPlayer == null) {
                sender.sendI18nRichMessage("minestamp.boop.target-offline", target)
                return@withContext
            }
            // /stamp と同じ所持判定（デフォルトスタンプと minestamp.stamp.all を含む）
            if (!get<AbstractPlayerStampManager>().availableStamp(sender, stamp)) {
                sender.sendI18nRichMessage("minestamp.not-have-the-emoji")
                return@withContext
            }
            when (val result = boopService.boop(sender.uniqueId, sender.name, targetPlayer, stamp)) {
                is BoopResult.Success ->
                    sender.sendI18nRichMessage("minestamp.boop.sent", targetPlayer.name, stamp.shortCode)
                BoopResult.Disabled -> sender.sendI18nRichMessage("minestamp.boop.disabled")
                BoopResult.SelfNotAllowed -> sender.sendI18nRichMessage("minestamp.boop.self")
                BoopResult.EmptyImage -> sender.sendI18nRichMessage("minestamp.boop.empty")
                BoopResult.TargetOffline -> sender.sendI18nRichMessage("minestamp.boop.target-offline", target)
                is BoopResult.OnCooldown ->
                    sender.sendI18nRichMessage("minestamp.boop.cooldown", result.remainingSeconds)
            }
        }
    }

    /**
     * 相手の候補としてオンラインのプレイヤー名を返す。前方一致の絞り込みは cloud が行う。
     *
     * @param context コマンドの文脈
     * @param input 入力中の文字列
     * @return オンラインのプレイヤー名
     */
    @Suggestions("boop-targets")
    fun suggestTargets(
        context: CommandContext<CommandSender>,
        input: String
    ): List<String> = Bukkit.getOnlinePlayers().map { it.name }
}