package it.duspicci.entity;

import jakarta.persistence.*;
import java.util.*;
import java.time.*;

@Entity
@Table(name = "saving_movements")
public class SavingMovement {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private long amountCents;

    @Column(name = "movement_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false, length = 100)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public SavingMovement() {}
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
    public Instant getCreatedAt() {
        return createdAt;
    }
    public void setCreatedAt(Instant value) {
        this.createdAt = value;
    }
}
