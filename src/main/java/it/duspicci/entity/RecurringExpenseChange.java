package it.duspicci.entity;

import jakarta.persistence.*;

import java.util.*;

@Entity
@Table(name = "recurring_expense_changes")
public class RecurringExpenseChange {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID recurringExpenseId;

    @Column(nullable = false, length = 7)
    private String startMonth;

    @Column(nullable = false, length = 30)
    private String categoryId;

    @Column(nullable = false)
    private long amountCents;

    @Column(nullable = false, length = 100)
    private String note;

    @Column(nullable = false)
    private int dayOfMonth;

    @Column(nullable = false)
    private boolean active = true;

    public RecurringExpenseChange() {}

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

    public String getStartMonth() {
        return startMonth;
    }

    public void setStartMonth(String value) {
        this.startMonth = value;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(String value) {
        this.categoryId = value;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public void setAmountCents(long value) {
        this.amountCents = value;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String value) {
        this.note = value;
    }

    public int getDayOfMonth() {
        return dayOfMonth;
    }

    public void setDayOfMonth(int value) {
        this.dayOfMonth = value;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean value) {
        this.active = value;
    }
}
