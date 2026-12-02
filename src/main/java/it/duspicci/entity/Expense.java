package it.duspicci.entity;

import jakarta.persistence.*;

import java.time.*;
import java.util.*;

@Entity
@Table(name = "expenses")
public class Expense {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String categoryId;

    @Column(nullable = false)
    private long amountCents;

    @Column(name = "expense_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false, length = 100)
    private String note;

    @Version
    @Column(nullable = false)
    private Long version;

    private UUID recurringExpenseId;

    @Column(length = 7)
    private String recurringMonth;

    @Column(nullable = false)
    private boolean recurringEdited;

    public UUID getRecurringExpenseId() {
        return recurringExpenseId;
    }

    public void setRecurringExpenseId(UUID value) {
        recurringExpenseId = value;
    }

    public String getRecurringMonth() {
        return recurringMonth;
    }

    public void setRecurringMonth(String value) {
        recurringMonth = value;
    }

    public boolean isRecurringEdited() {
        return recurringEdited;
    }

    public void setRecurringEdited(boolean value) {
        recurringEdited = value;
    }

    public Expense() {}

    public UUID getId() {
        return id;
    }

    public void setId(UUID value) {
        this.id = value;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID value) {
        this.userId = value;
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

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate value) {
        this.date = value;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String value) {
        this.note = value;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long value) {
        this.version = value;
    }
}
