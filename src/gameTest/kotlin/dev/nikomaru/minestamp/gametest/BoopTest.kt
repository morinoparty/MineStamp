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
import party.morino.fukurou.player.Perspective
import party.morino.fukurou.screenshot
import party.morino.fukurou.world.Location
import kotlin.time.Duration.Companion.seconds

/**
 * /boop で相手の周りに小さなスタンプが浮かび上がることを、実際のクライアントで確かめる。
 *
 * boop のクールダウン（既定 10 秒）は送り主ごとなので、Alice と Bob の送信は互いに干渉しない。
 * Bob は 2 回送るため、2 回目はクールダウンが明けるまで待ってから送る。
 * boop を使うテストはこの 1 件だけで、/st のクールダウンとは別なので、次のテストにも影響しない。
 */
@Tag("boop")
@ExtendWith(StampArena::class)
class BoopTest {
    /**
     * Alice（OP）から Bob へ、続けて Bob（OP ではない）から Alice へ boop を送る。
     *
     * Alice は正面視点（カメラが Alice の前から Alice を向く）なので、Alice の周りの演出は Alice と Bob の両方のカメラに写る。
     * そのため撮影は Bob → Alice の boop で行い、OP ではないプレイヤーが /boop を使えることの確認も兼ねる。
     * 最後に Alice を一人称視点に切り替えてもう一度 boop を受け、boop された本人からの見え方も撮る。
     */
    @Test
    @DisplayName("Boop floats small rising stamps around the target")
    suspend fun `boop-rising-stamps`(arena: StampArena) {
        val alice = arena.alice
        val bob = arena.bob

        // Alice → Bob: 相手に通知が届き、送った側にエラーが出ないこと
        val bobMark = bob.mark()
        alice.sendCommand("boop Bob :thinking-face:")
        bob.awaitChat(Regex("Alice booped you"), 10.seconds, bobMark)
        alice.assertNoChat(StampArena.STAMP_ERRORS)
        // 撮影に Alice → Bob の演出（既定 5 秒）が混ざらないよう、終わるまで待つ。
        // 演出は tick 単位で進むため、サーバーが重くて TPS が落ちると実時間では長くなる。余裕を持たせて待つ
        pause(8.seconds)

        // Bob → Alice: OP ではない Bob がデフォルトスタンプで boop できること
        bob.sendCommand("boop Alice :sleeping-face:")
        // 出現し始めた直後と、絵文字が浮かび上がって入れ替わっている途中の 2 回を撮り、上昇していく様子を比べる
        pause(1.5.seconds)
        screenshot(alice, bob, name = "boop-early")
        // 出現は演出開始から 2.6 秒まで、1 つの寿命は 2.4 秒なので、絵文字が最も多く浮かんでいるうちに撮る
        pause(1.5.seconds)
        screenshot(alice, bob, name = "boop-late")
        bob.assertNoChat(StampArena.STAMP_ERRORS)

        // boop された本人の一人称視点: Alice を一人称に戻し、正面（Bob の方）をやや見上げて、
        // 自分の周りを浮かび上がる絵文字が視界に入り、かつ視界を塞ぎすぎないことを確かめる
        alice.perspective(Perspective.FIRST_PERSON)
        alice.teleport(Location(0.5, -49.0, 0.5, yaw = 0f, pitch = -5f))
        // Bob のクールダウン（既定 10 秒）が明け、前の演出も消えるまで待つ（送信から 3 + 7.5 = 10.5 秒）
        pause(7.5.seconds)
        bob.sendCommand("boop Alice :sleeping-face:")
        pause(1.5.seconds)
        screenshot(alice, name = "boop-early-first-person")
        pause(1.5.seconds)
        screenshot(alice, name = "boop-late-first-person")
        bob.assertNoChat(StampArena.STAMP_ERRORS)
    }
}