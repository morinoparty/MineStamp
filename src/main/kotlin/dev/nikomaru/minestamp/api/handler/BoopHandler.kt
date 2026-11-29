/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.api.handler

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.api.model.BoopRequest
import dev.nikomaru.minestamp.api.model.BoopResponse
import dev.nikomaru.minestamp.boop.BoopService
import dev.nikomaru.minestamp.boop.data.BoopResult
import dev.nikomaru.minestamp.config.LocalConfig
import dev.nikomaru.minestamp.config.PlayerDefaultEmojiConfigData
import dev.nikomaru.minestamp.player.AbstractPlayerStampManager
import dev.nikomaru.minestamp.stamp.Stamp
import dev.nikomaru.minestamp.stamp.StampManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import party.morino.mineauth.api.annotations.Authenticated
import party.morino.mineauth.api.annotations.Body
import party.morino.mineauth.api.annotations.Caller
import party.morino.mineauth.api.annotations.Post
import party.morino.mineauth.api.auth.Principal
import party.morino.mineauth.api.http.HttpError
import party.morino.mineauth.api.http.HttpStatus
import java.util.UUID
import java.util.logging.Level

/**
 * MineAuth 経由で boop を送るハンドラー
 * /api/v1/plugins/minestamp/ 配下にエンドポイントを提供する（StampHandler と同じ register 呼び出しで登録する）
 *
 * HttpError やレスポンスの生成では引数を省略しない。省略するとデフォルト引数用の合成コンストラクタ
 * (kotlin.jvm.internal.DefaultConstructorMarker を含む) が呼ばれ、MineStamp と MineAuth で
 * Kotlin 標準ライブラリのクラスローダーが異なるため LinkageError になる（StampHandlerLinkageTest で確認している）
 */
class BoopHandler : KoinComponent {
    /**
     * 認証済みプレイヤーとして、オンラインの相手に boop を送る
     * POST /boop
     *
     * 呼び出し元がオフラインでも送れる（Web アプリなどからの利用を想定）。所持判定は GET /stamps と同じく、
     * メモリ上のデータ（無ければストレージの保存データ）とデフォルトスタンプで行う。
     * クールダウンは /boop コマンドと共有する。演出の開始だけを行い、終了は待たずに応答する。
     *
     * @param caller 認証済み呼び出し元プレイヤー
     * @param request 相手とスタンプ
     * @return 受け付けた boop の内容
     */
    @Post("/boop")
    @Authenticated
    suspend fun boop(
        @Caller caller: Principal.User,
        @Body request: BoopRequest
    ): BoopResponse {
        // 無効なら所持判定などの処理をせずにすぐ返す（BoopService でも再確認する）
        if (!get<LocalConfig>().boop.enabled) throw disabledError()

        // 画像スタンプの存在確認はファイル I/O や S3 通信を伴うため、メインスレッドを避ける
        val stamp =
            withContext(Dispatchers.IO) { resolveStamp(request.stamp) } ?: throw HttpError(
                HttpStatus.NOT_FOUND,
                "Stamp ${request.stamp} was not found.",
                "stamp_not_found",
                emptyMap()
            )

        val plugin = get<MineStamp>()
        val stampManager = get<AbstractPlayerStampManager>()
        // 呼び出し元がオンラインなら /boop コマンドと同じ所持判定（minestamp.stamp.all を含む）を使う
        val onlineOwned: Boolean? =
            withContext(plugin.minecraftDispatcher) {
                Bukkit.getPlayer(caller.uuid)?.let { stampManager.availableStamp(it, stamp) }
            }
        val owned = onlineOwned ?: ownsOffline(stampManager, caller, stamp)
        if (!owned) {
            throw HttpError(
                HttpStatus.FORBIDDEN,
                "You do not have the stamp ${stamp.shortCode}.",
                "stamp_not_owned",
                emptyMap()
            )
        }

        // 相手の解決から演出の開始まではメインスレッドで行う（画像の縮小で一度別スレッドへ移るため、BoopService が相手のログアウトを再確認する）
        val (target, result) =
            withContext(plugin.minecraftDispatcher) {
                val target = findOnlinePlayer(request.target) ?: return@withContext null
                val senderName = Bukkit.getOfflinePlayer(caller.uuid).name ?: caller.uuid.toString()
                target to get<BoopService>().boop(caller.uuid, senderName, target, stamp)
            } ?: throw targetNotFoundError(request.target)

        return when (result) {
            BoopResult.TargetOffline -> throw targetNotFoundError(request.target)
            BoopResult.EmptyImage ->
                throw HttpError(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Stamp ${stamp.shortCode} has nothing to show as a boop.",
                    "stamp_empty",
                    emptyMap()
                )
            is BoopResult.Success ->
                BoopResponse(
                    target.uniqueId.toString(),
                    target.name,
                    stamp.shortCode,
                    result.durationSeconds
                )
            BoopResult.Disabled -> throw disabledError()
            BoopResult.SelfNotAllowed ->
                throw HttpError(
                    HttpStatus.BAD_REQUEST,
                    "You cannot boop yourself.",
                    "cannot_boop_self",
                    emptyMap()
                )
            is BoopResult.OnCooldown ->
                throw HttpError(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Boop is on cooldown. Try again in ${result.remainingSeconds} seconds.",
                    "boop_cooldown",
                    mapOf("remainingSeconds" to result.remainingSeconds.toString())
                )
        }
    }

    /** 相手がオンラインでないときのエラー */
    private fun targetNotFoundError(target: String): HttpError =
        HttpError(
            HttpStatus.NOT_FOUND,
            "Player $target is not online.",
            "target_not_found",
            emptyMap()
        )

    /** boop が config で無効になっているときのエラー */
    private fun disabledError(): HttpError =
        HttpError(
            HttpStatus.FORBIDDEN,
            "Boop is disabled on this server.",
            "boop_disabled",
            emptyMap()
        )

    /**
     * ショートコードからスタンプを取得する
     *
     * 参照スタンプ（&）は未実装で StampManager が NotImplementedError（Error）を投げるため、見つからない扱いにする。
     *
     * @param shortCode スタンプのショートコード
     * @return スタンプ。存在しない場合はnull
     */
    private fun resolveStamp(shortCode: String): Stamp? =
        try {
            StampManager.getStamp(shortCode)
        } catch (e: NotImplementedError) {
            null
        }

    /**
     * オフラインの呼び出し元がスタンプを所持しているかを判定する
     *
     * /boop コマンドと同じく minestamp.stamp.all を持つ呼び出し元は全スタンプを所持しているとみなす。
     * それ以外は、ログイン時にロード済みならメモリ上のデータ、未ロードならストレージの保存データ（読み取り専用）を使う。
     * どちらの場合もデフォルトスタンプは全員が所持しているとみなす。
     *
     * @param stampManager プレイヤースタンプの管理クラス
     * @param caller 認証済み呼び出し元プレイヤー
     * @param stamp 判定するスタンプ
     * @return 所持していれば true
     */
    private suspend fun ownsOffline(
        stampManager: AbstractPlayerStampManager,
        caller: Principal.User,
        stamp: Stamp
    ): Boolean {
        // オフラインの権限確認は LuckPerms への問い合わせでブロックし得るため、メインスレッドを避けて IO で行う
        if (withContext(Dispatchers.IO) { caller.hasPermission("minestamp.stamp.all") }) return true
        val uuid = caller.uuid
        val defaults = get<PlayerDefaultEmojiConfigData>().defaultStamps
        if (defaults.any { it.shortCode == stamp.shortCode }) return true
        val owned =
            stampManager.playerEmoji[uuid]
                ?: readStoredStamps(stampManager, uuid)
                ?: throw HttpError(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Stamp storage is unavailable. Try again later.",
                    "stamp_storage_unavailable",
                    emptyMap()
                )
        return owned.any { it.shortCode == stamp.shortCode }
    }

    /**
     * ストレージから所持スタンプを読み取り専用で読み込む（StampHandler と同じ方針）
     *
     * @return 所持スタンプ一覧。ストレージの読み込みに失敗した場合はnull
     */
    private suspend fun readStoredStamps(
        stampManager: AbstractPlayerStampManager,
        uuid: UUID
    ): List<Stamp>? =
        try {
            withContext(Dispatchers.IO) { stampManager.readStoredStamps(uuid) }
        } catch (e: CancellationException) {
            // コルーチンのキャンセルは握りつぶさずに伝播させる
            throw e
        } catch (e: Exception) {
            // ストレージ障害は「データなし」と区別し、原因をログに残してから503にする
            stampManager.logger.log(Level.WARNING, "failed to read stored stamps of $uuid", e)
            null
        }

    /**
     * プレイヤー名または UUID からオンラインのプレイヤーを探す。メインスレッドから呼ぶこと
     *
     * @param nameOrUuid プレイヤー名または UUID の文字列
     * @return オンラインのプレイヤー。見つからなければnull
     */
    private fun findOnlinePlayer(nameOrUuid: String): Player? {
        val uuid = runCatching { UUID.fromString(nameOrUuid) }.getOrNull()
        return if (uuid != null) Bukkit.getPlayer(uuid) else Bukkit.getPlayerExact(nameOrUuid)
    }
}