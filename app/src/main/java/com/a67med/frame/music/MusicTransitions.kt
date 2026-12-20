// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.music

/** Only the latest video exit can consume a snapshot, even if URI preparation completes out of order. */
internal class MusicSuspension<T : Any> {
  data class Ticket<T>(
    val snapshot: T,
    val epoch: Long,
  )

  private var epoch = 0L
  private var snapshot: T? = null

  @Synchronized fun hasSnapshot() = snapshot != null

  @Synchronized fun supersede() {
    epoch++
  }

  @Synchronized fun capture(value: T) {
    epoch++
    snapshot = value
  }

  @Synchronized fun clear() {
    epoch++
    snapshot = null
  }

  @Synchronized fun ticket() = snapshot?.let { Ticket(it, ++epoch) }

  @Synchronized fun valid(ticket: Ticket<T>) = ticket.epoch == epoch && snapshot === ticket.snapshot

  @Synchronized fun consume(ticket: Ticket<T>): Boolean {
    if (!valid(ticket)) return false
    clear()
    return true
  }
}

internal class MusicFade {
  private var lastGeneration = -1L
  private var expectedNext: Long? = null
  private var expectedNextAtMs: Long = 0L
  private var fadingIn = false

  fun hasPendingTransition(nowMs: Long = System.currentTimeMillis()): Boolean =
    expectedNext != null && (nowMs - expectedNextAtMs) <= PENDING_TRANSITION_WINDOW_MS

  fun begin(
    generation: Long,
    entry: Long?,
  ) {
    if (generation == lastGeneration) return
    val stillFresh = expectedNextAtMs == 0L || (System.currentTimeMillis() - expectedNextAtMs) <= PENDING_TRANSITION_WINDOW_MS
    fadingIn = generation == lastGeneration + 1 && entry != null && entry == expectedNext && stillFresh
    lastGeneration = generation
    expectedNext = null
    expectedNextAtMs = 0L
  }

  fun reset() {
    expectedNext = null
    expectedNextAtMs = 0L
    fadingIn = false
  }

  fun gain(
    seconds: Int,
    position: Double,
    duration: Double,
    next: Long?,
    seeking: Boolean,
  ): Double? {
    if (seeking || seconds <= 0 || !position.isFinite()) {
      reset()
      return null
    }
    if (fadingIn && position in 0.0..seconds.toDouble()) {
      return Math.pow(position / seconds, 0.85)
    }
    fadingIn = false
    val remaining = duration - position
    if (next != null && duration > seconds * 2.5 && position > 0 && remaining in 0.0..seconds.toDouble()) {
      expectedNext = next
      expectedNextAtMs = System.currentTimeMillis()
      return Math.pow((remaining / seconds).coerceAtLeast(0.02), 1.4)
    }
    expectedNext = null
    expectedNextAtMs = 0L
    return null
  }

  companion object {
    private const val PENDING_TRANSITION_WINDOW_MS = 4_000L
  }
}
