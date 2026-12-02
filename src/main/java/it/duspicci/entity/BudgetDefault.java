package it.duspicci.entity;

import jakarta.persistence.*;

import java.util.*;

@Entity
@Table(name = "budget_defaults")
public class BudgetDefault {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 7)
    private String startMonth;

    @Column(nullable = false)
    private long amountCents;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_default_limits", joinColumns = @JoinColumn(name = "default_id"))
    @MapKeyColumn(name = "category_id", length = 30)
    @Column(name = "limit_cents", nullable = false)
    private Map<String, Long> limits = new HashMap<>();

    @Version
    @Column(nullable = false)
    private Long version;

    public BudgetDefault() {}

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

    public String getStartMonth() {
        return startMonth;
    }

    public void setStartMonth(String value) {
        this.startMonth = value;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public void setAmountCents(long value) {
        this.amountCents = value;
    }

    public Map<String, Long> getLimits() {
        return limits;
    }

    public void setLimits(Map<String, Long> value) {
        this.limits = value;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long value) {
        this.version = value;
    }
}
