/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.boop

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.util.UUID

/**
 * boop のクールダウンが、消費した時刻からの経過時間で判定されることを確認するテスト
 */
class BoopCooldownTest {
    private val alice: UUID = UUID.fromString("00000000-0000-4000-8000-00000000000a")
    private val bob: UUID = UUID.fromString("00000000-0000-4000-8000-00000000000b")

    // テストから進められる時計
    private var now = 1_000_000L
    private val cooldown = BoopCooldown { now }

    @Test
    @DisplayName("First boop consumes and reports remaining time until expiry")
    fun consumeAndRemaining() {
        // 初回は消費できる
        assertEquals(0L, cooldown.tryConsume(alice, 10_000))
        now += 3_000
        // 3 秒後は残り 7 秒で、再度の消費は失敗して残り時間を返す
        assertEquals(7_000L, cooldown.remainingMillis(alice, 10_000))
        assertEquals(7_000L, cooldown.tryConsume(alice, 10_000))
        // 他の送り主には影響しない
        assertEquals(0L, cooldown.remainingMillis(bob, 10_000))
    }

    @Test
    @DisplayName("Failed attempt does not extend cooldown and it expires on time")
    fun failedAttemptDoesNotExtend() {
        cooldown.tryConsume(alice, 10_000)
        now += 9_000
        // クールダウン中の失敗した試行で時刻が更新されないこと
        cooldown.tryConsume(alice, 10_000)
        now += 1_000
        assertEquals(0L, cooldown.remainingMillis(alice, 10_000))
        assertEquals(0L, cooldown.tryConsume(alice, 10_000))
    }

    @Test
    @DisplayName("Remaining time follows a changed cooldown length")
    fun followsReloadedLength() {
        // 確認だけでは消費しない
        assertEquals(0L, cooldown.remainingMillis(alice, 10_000))
        assertEquals(0L, cooldown.tryConsume(alice, 10_000))
        now += 2_000
        // reload で 5 秒に短縮されたら、その長さで判定する
        assertEquals(3_000L, cooldown.remainingMillis(alice, 5_000))
    }
}