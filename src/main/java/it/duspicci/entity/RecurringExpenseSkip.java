package it.duspicci.entity;

import jakarta.persistence.*;

import java.util.*;

@Entity
@Table(name = "recurring_expense_skips")
public class RecurringExpenseSkip {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID recurringExpenseId;

    @Column(name = "expense_month", nullable = false, length = 7)
    private String month;

    public RecurringExpenseSkip() {}

    public UUID getId() {
        return id;
    }

    public void setId(UUID value) {
        this.id = value;
    }

    public UUID getRecurringExpenseId() {
        return recurringExpenseId;
    }

    public void setRecurringExpenseId(UUID value) {
        this.recurringExpenseId = value;
    }

    public String getMonth() {
        return month;
    }

    public void setMonth(String value) {
        this.month = value;
    }
}
