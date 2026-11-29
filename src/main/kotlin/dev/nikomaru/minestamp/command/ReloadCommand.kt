/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.command

import dev.nikomaru.minestamp.config.Config
import dev.nikomaru.minestamp.utils.LangUtils.sendI18nRichMessage
import kotlinx.serialization.SerializationException
import org.bukkit.command.CommandSender
import org.incendo.cloud.annotations.Command
import org.incendo.cloud.annotations.Permission

@Command("minestamp")
class ReloadCommand {
    @Command("reload")
    @Permission("minestamp.command.reload")
    suspend fun reload(sender: CommandSender) {
        // config.json の読み込み・検証で失敗した場合だけ中止する。このときはファイルにも Koin にも触れていないため、前の設定のまま動く
        val localConfig =
            try {
                Config.readLocalConfig()
            } catch (e: IllegalStateException) {
                notifyFailure(sender, e)
                return
            } catch (e: SerializationException) {
                notifyFailure(sender, e)
                return
            }
        // 以降の失敗は設定の不正ではないため、「前の設定のまま」とは報告せずそのまま伝える
        Config.loadConfig(localConfig)
        sender.sendI18nRichMessage("minestamp.reloaded-config")
    }

    /**
     * config.json を読み込めなかったことをログと実行者に伝える。
     *
     * @param sender コマンドの実行者
     * @param error 読み込みに失敗した原因
     */
    private fun notifyFailure(
        sender: CommandSender,
        error: Exception
    ) {
        Config.plugin.logger.warning("Failed to reload config.json: ${error.message}")
        sender.sendI18nRichMessage("minestamp.reload-failed", error.message ?: error.javaClass.simpleName)
    }
}