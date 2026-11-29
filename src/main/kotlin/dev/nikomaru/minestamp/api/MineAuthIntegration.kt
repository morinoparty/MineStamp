/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.api

import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.api.handler.BoopHandler
import dev.nikomaru.minestamp.api.handler.StampHandler
import party.morino.mineauth.api.EndpointRegistrationException
import party.morino.mineauth.api.MineAuthApi

/**
 * MineAuth連携（オプション依存）
 *
 * MineAuthはsoftdependかつcompileOnlyのため、MineAuth不在時に
 * `party.morino.mineauth.api.*` を参照すると[NoClassDefFoundError]になる。
 * そのためAPIに触れるコードをこのクラスに隔離し、呼び出し側で
 * `server.pluginManager.getPlugin("MineAuth") != null` を確認してから
 * このクラスをロードすること。
 */
class MineAuthIntegration(
    private val plugin: MineStamp
) {
    /**
     * MineAuthにスタンプ関連のHTTPエンドポイントを登録する
     * 登録されたエンドポイントは /api/v1/plugins/minestamp 配下で利用可能
     */
    fun register() {
        // MineAuthはロード済みだがサービス登録前という狭い窓のみnullになる
        val api =
            MineAuthApi.get(plugin.server) ?: run {
                plugin.logger.warning("MineAuth service is not registered yet - HTTP endpoints disabled")
                return
            }

        try {
            // 同じ名前空間を 2 回登録すると衝突するため、全ハンドラーを 1 回の register にまとめて渡す
            val registration = api.register(plugin, "minestamp", StampHandler(), BoopHandler())
            plugin.logger.info("Mounted ${registration.endpoints.size} endpoints under ${registration.basePath}")
        } catch (e: EndpointRegistrationException) {
            // 登録は全件失敗（all-or-nothing）のため、検証エラーの詳細をログに出力する
            plugin.logger.severe("Failed to register MineAuth endpoints: ${e.message}")
        }
    }
}