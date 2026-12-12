package app.irouse.android

import org.junit.Assert.*
import org.junit.Test

class StageRulesTest {
    @Test fun everyMathLevelAndRandomChoiceCanBeRestoredAndCompleted() {
        val variants = mutableSetOf<ChallengeKind>()
        for (seed in 0L..99L) {
            val settings = AlarmOptions(challenge = ChallengeKind.RANDOM)
            variants += Challenge(settings, seed).kind
            for (difficulty in Difficulty.entries) {
                val options = AlarmOptions(difficulty = difficulty)
                val challenge = Challenge(options, seed)
                var state = ChallengeProgress()
                repeat(3) {
                    val problem = challenge.problem(it)
                    assertTrue(problem.answer in 0..999999)
                    val next = challenge.respond(state, problem.answer + 1)
                    assertEquals(it, next.step)
                    val restored = Challenge(options, seed)
                    assertEquals(problem, restored.problem(next.step))
                    state = restored.respond(next, problem.answer)
                    assertEquals(0, state.mistakes)
                    assertEquals(it + 1, state.step)
                }
                assertEquals(state, challenge.respond(state, 0))
            }
        }
        assertEquals(setOf(ChallengeKind.MATH, ChallengeKind.ORDER, ChallengeKind.MEMORY), variants)
    }

    @Test fun fourRoundsRestAndThenWorkAgain() {
        var session = FocusSession(token = "work", kind = FocusKind.WORK, phase = FocusPhase.RUNNING,
            targetMs = 50 * 60_000L, workMinutes = 50, restMinutes = 10)
        repeat(8) { i ->
            val pause = session.afterSession(true)
            assertEquals(i + 1, pause.rounds)
            assertEquals(if ((i + 1) % 4 == 0) 900_000L else 600_000L, pause.targetMs)
            session = pause.afterSession(true)
            assertEquals(i + 1, session.rounds)
            assertEquals(3_000_000L, session.targetMs)
            assertEquals(FocusPhase.READY, session.phase)
        }
    }
}
