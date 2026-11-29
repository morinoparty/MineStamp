/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config

import dev.nikomaru.minestamp.config.boop.BoopConfig
import dev.nikomaru.minestamp.config.storage.StorageConfig
import kotlinx.serialization.Serializable

/**
 * config.json 全体の設定。
 *
 * [version] は config.json のスキーマのバージョン（プラグイン本体のバージョンとは別）で、出力の先頭に来るよう最初に宣言する。
 * version は出力のためだけに持つ。既定値があるためデコード後は旧形式のファイルも最新に見えてしまうので、
 * 移行の要否の判定は必ずデコード前の生の JSON で行う（[dev.nikomaru.minestamp.config.migration.ConfigMigrator.readVersion]）。
 *
 * @property version config.json のスキーマのバージョン（MAJOR.MINOR.PATCH）
 * @property lang 既定の言語
 * @property storage スタンプ画像とプレイヤーデータの保存先
 * @property stamp スタンプ召喚時の描画パラメータ
 * @property font 絵文字の描画に使うフォント
 * @property boop /boop の演出の設定
 */
@Serializable
data class LocalConfig(
    val version: String = CURRENT_VERSION,
    val lang: String = "en_US",
    val storage: StorageConfig = StorageConfig(),
    val stamp: StampRenderConfig = StampRenderConfig(),
    val font: EmojiFontConfig = EmojiFontConfig(),
    val boop: BoopConfig = BoopConfig()
) {
    companion object {
        /** このプラグインが読み書きする config.json のスキーマのバージョン */
        const val CURRENT_VERSION = "1.0.0"
    }
}