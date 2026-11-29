/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.gametest

import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.fukurou.pause
import party.morino.fukurou.player.KeySym
import party.morino.fukurou.screenshot
import kotlin.time.Duration.Companion.seconds

/**
 * /minestamp list が出すスタンプ一覧のチャット表示を、実際のクライアントで撮影して確かめる。
 *
 * 絵文字の文字や名前がクライアントのフォントでどう見えるかは、ログだけでは分からないため画像で残す。
 */
@Tag("list")
@ExtendWith(StampArena::class)
class StampListTest {
    /** OP の Alice と OP ではない Bob の両方で一覧を出し、チャットを閉じた状態と開いた状態を撮る。 */
    @Test
    @DisplayName("Stamp list is shown in chat for both players")
    suspend fun `stamp-list`(arena: StampArena) {
        with(arena) {
            // 権限の違いで一覧が出ないことがないよう、両方のプレイヤーで実行する
            alice.sendCommand("minestamp list")
            bob.sendCommand("minestamp list")
            // サーバーからのチャットが届くまで待つ
            pause(1.seconds)
            // チャットを閉じた状態（通常のプレイ中に見える表示）
            screenshot(alice, bob, name = "list")
            // チャット欄を開くと、フェードせずに履歴全体が表示される
            alice.pressKey(KeySym.T)
            bob.pressKey(KeySym.T)
            pause(1.seconds)
            screenshot(alice, bob, name = "list-chat-open")
            // 次のテストに入力状態を持ち越さないようチャット欄を閉じる
            alice.pressKey(KeySym.ESCAPE)
            bob.pressKey(KeySym.ESCAPE)
            alice.assertNoChat(StampArena.STAMP_ERRORS)
            bob.assertNoChat(StampArena.STAMP_ERRORS)
        }
    }
}