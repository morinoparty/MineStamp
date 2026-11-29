/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp

import com.github.shynixn.mccoroutine.bukkit.SuspendingJavaPlugin
import com.github.shynixn.mccoroutine.bukkit.registerSuspendingEvents
import dev.nikomaru.minestamp.api.MineAuthIntegration
import dev.nikomaru.minestamp.boop.BoopCooldown
import dev.nikomaru.minestamp.boop.BoopRenderer
import dev.nikomaru.minestamp.boop.BoopService
import dev.nikomaru.minestamp.command.BoopCommand
import dev.nikomaru.minestamp.command.ColorEmojiCommand
import dev.nikomaru.minestamp.command.PlayerUtilCommand
import dev.nikomaru.minestamp.command.PublishTicketCommand
import dev.nikomaru.minestamp.command.PurgeCommand
import dev.nikomaru.minestamp.command.ReloadCommand
import dev.nikomaru.minestamp.command.parser.StampArgumentParser
import dev.nikomaru.minestamp.config.Config
import dev.nikomaru.minestamp.config.LocalConfig
import dev.nikomaru.minestamp.config.storage.FileType
import dev.nikomaru.minestamp.listener.LoginEvent
import dev.nikomaru.minestamp.listener.TicketInteractEvent
import dev.nikomaru.minestamp.player.AbstractPlayerStampManager
import dev.nikomaru.minestamp.player.LocalPlayerStampManager
import dev.nikomaru.minestamp.player.S3PlayerStampManager
import dev.nikomaru.minestamp.stamp.name.EmojiNameRegistry
import kotlinx.serialization.SerializationException
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.annotations.AnnotationParser
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.kotlin.coroutines.annotations.installCoroutineSupport
import org.incendo.cloud.paper.LegacyPaperCommandManager
import org.incendo.cloud.setting.ManagerSetting
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.util.*

open class MineStamp :
    SuspendingJavaPlugin(),
    KoinComponent {
    lateinit var plugin: JavaPlugin

    override suspend fun onEnableAsync() {
        logger.info(
            "Is starting on Thread:${Thread.currentThread().name}/${Thread.currentThread().threadId()}/primaryThread=${Bukkit.isPrimaryThread()}"
        )
        plugin = this
        setKoin()

        if (!plugin.dataFolder.exists()) {
            plugin.dataFolder.mkdir()
        }
        val emojiProperties =
            Properties().apply {
                plugin.javaClass.classLoader
                    .getResourceAsStream("emoji.properties")
                    .use { load(it) }
            }
        // 絵文字スタンプの名前・並び順の対応表（scripts/emoji-names で生成し、リソースに同梱している）
        val emojiNames =
            plugin.javaClass.classLoader
                .getResourceAsStream(EmojiNameRegistry.RESOURCE_NAME)
                .let { checkNotNull(it) { "${EmojiNameRegistry.RESOURCE_NAME} is missing from the plugin jar" } }
                .use { EmojiNameRegistry.load(it) }
        loadKoinModules(
            module {
                single { emojiProperties }
                single { emojiNames }
            }
        )
        logger.info("command setting")
        setCommand()
        logger.info("config setting")
        // config.json 自体の不正だけを捕まえる。以降の読み込み処理の失敗は本物のエラーとしてそのまま伝える
        val localConfig =
            try {
                Config.readLocalConfig()
            } catch (e: IllegalStateException) {
                disableForInvalidConfig(e)
                return
            } catch (e: SerializationException) {
                disableForInvalidConfig(e)
                return
            }
        Config.loadConfig(localConfig)
        logger.info("stamp manager setting")
        val stampManager: AbstractPlayerStampManager =
            if (get<LocalConfig>().storage.type == FileType.S3) {
                S3PlayerStampManager()
            } else {
                LocalPlayerStampManager()
            }

        loadKoinModules(
            module {
                single<AbstractPlayerStampManager> { stampManager }
            }
        )
        logger.info("listener setting")
        setListener()
        logger.info("mineauth setting")
        setMineAuth()
    }

    /**
     * config.json を読み込めなかった場合に理由を出してプラグインを無効にする。
     *
     * 既定値（LOCAL）のまま動くと、S3 のデータと分かれてしまうため、起動を止める。
     *
     * @param e 読み込みに失敗した原因
     */
    private fun disableForInvalidConfig(e: Exception) {
        logger.severe("Failed to load ${dataFolder.resolve("config.json").path}: ${e.message}")
        logger.severe("MineStamp is disabled. Fix config.json (or restore a backup) and restart the server.")
        server.pluginManager.disablePlugin(this)
    }

    /**
     * プラグインの停止時に、再生中の boop の演出のエンティティを消す。
     *
     * 演出のエンティティは保存されないが、/reload などでサーバーを止めずに無効化した場合にワールドへ残らないようにする。
     */
    override suspend fun onDisableAsync() {
        // 有効化の途中で失敗して Koin が無い場合もあるため、取得できたときだけ消す
        GlobalContext.getOrNull()?.getOrNull<BoopRenderer>()?.removeAll()
    }

    private fun setKoin() {
        val appModule =
            module {
                single<MineStamp> { this@MineStamp }
                // boop のクールダウンはコマンドと HTTP API で共有するため 1 つだけ生成する
                single { BoopCooldown() }
                single { BoopRenderer() }
                single { BoopService() }
            }

        GlobalContext.getOrNull() ?: GlobalContext.startKoin {
            printLogger()
            modules(appModule)
        }
    }

    private fun setCommand() {
        val commandManager =
            LegacyPaperCommandManager.createNative(
                this,
                ExecutionCoordinator.simpleCoordinator()
            )

        commandManager.settings().set(ManagerSetting.ALLOW_UNSAFE_REGISTRATION, true)

        commandManager.parserRegistry().registerParser(StampArgumentParser.stampParser())

        val annotationParser = AnnotationParser(commandManager, CommandSender::class.java)
        annotationParser.installCoroutineSupport()

        with(annotationParser) {
            parse(
                ColorEmojiCommand(),
                PublishTicketCommand(),
                ReloadCommand(),
                PlayerUtilCommand(),
                PurgeCommand(),
                BoopCommand()
            )
        }
    }

    private fun setListener() {
        server.pluginManager.registerSuspendingEvents(LoginEvent(), this)
        server.pluginManager.registerSuspendingEvents(TicketInteractEvent(), this)
    }

    private fun setMineAuth() {
        // Bukkitレベルの存在確認のみ行う（MineAuthのAPIクラスには触れない）
        // MineAuth不在時にAPIクラスを解決するとNoClassDefFoundErrorになるため、
        // API利用コードはMineAuthIntegrationに隔離している
        if (server.pluginManager.getPlugin("MineAuth") != null) {
            MineAuthIntegration(this).register()
        } else {
            logger.info("MineAuth not found - HTTP endpoints disabled")
        }
    }
}