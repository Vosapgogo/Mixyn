package com.mixyn.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/** One user can't use up the AI quota everyone shares. */
class AiBudgetTest {

    private final AtomicReference<LocalDate> today = new AtomicReference<>(LocalDate.of(2026, 12, 8));
    private final AiBudget budget = new AiBudget(2, today::get);

    @Test
    void eachUserHasTheirOwnDay() {
        budget.forUser(1L);
        assertTrue(budget.spend());
        assertTrue(budget.spend());
        assertFalse(budget.spend());

        budget.forUser(2L);
        assertTrue(budget.spend());

        today.set(today.get().plusDays(1));
        budget.forUser(1L);
        assertTrue(budget.spend());
    }
}
