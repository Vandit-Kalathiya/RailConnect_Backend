package com.railconnect.insight_service.ai.policy;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies per-turn budgets stop a runaway tool-calling turn. */
class AiTurnBudgetTest {

    @Test
    void stepBudgetIsEnforced() {
        AiTurnBudget budget = new AiTurnBudget(Duration.ofSeconds(30), 2, 8000);

        assertTrue(budget.recordStep(), "first step is within budget");
        assertTrue(budget.recordStep(), "second step is within budget");
        assertFalse(budget.recordStep(), "third step exceeds a budget of 2");
        assertTrue(budget.isExhausted());
        assertNotNull(budget.exhaustedReason());
        assertTrue(budget.exhaustedReason().contains("step"));
    }

    @Test
    void tokenBudgetIsEnforced() {
        AiTurnBudget budget = new AiTurnBudget(Duration.ofSeconds(30), 5, 1000);

        assertTrue(budget.recordTokens(600));
        assertFalse(budget.recordTokens(600), "accumulated 1200 exceeds a budget of 1000");
        assertTrue(budget.isExhausted());
        assertTrue(budget.exhaustedReason().contains("token"));
    }

    @Test
    void negativeTokenCountsCannotExtendTheBudget() {
        AiTurnBudget budget = new AiTurnBudget(Duration.ofSeconds(30), 5, 100);
        assertTrue(budget.recordTokens(-5000));
        assertEquals(0, budget.tokensUsed());
    }

    @Test
    void expiredDeadlineIsDetected() {
        AiTurnBudget budget = new AiTurnBudget(Duration.ofMillis(-1), 5, 8000);
        assertTrue(budget.isExpired());
        assertTrue(budget.isExhausted());
    }

    @Test
    void freshBudgetIsNotExhausted() {
        AiTurnBudget budget = new AiTurnBudget(Duration.ofSeconds(30), 5, 8000);
        assertFalse(budget.isExhausted());
        assertEquals(0, budget.stepsUsed());
        assertEquals(0, budget.tokensUsed());
    }

    @Test
    void defaultsAreAppliedForInvalidConfiguration() {
        AiTurnBudget budget = new AiTurnBudget(null, 0, -1);
        assertTrue(budget.maxSteps() > 0);
        assertTrue(budget.maxTokens() > 0);
        assertNotNull(budget.deadline());
    }
}
