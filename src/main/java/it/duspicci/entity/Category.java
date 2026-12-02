package it.duspicci.entity;

import jakarta.persistence.*;

import java.time.*;
import java.util.*;

@Entity
@Table(name = "categories")
public class Category {
    @Id
    @Column(length = 30)
    private String id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 80)
    private String normalizedName;

    @Version private Long version;

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getNormalizedName() {
        return normalizedName;
    }

    public void setNormalizedName(String normalizedName) {
        this.normalizedName = normalizedName;
    }

    public Long getVersion() {
        return version;
    }

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private long defaultLimitCents;

    @Column(nullable = false, length = 7)
    private String color;

    @Column(nullable = false)
    private int displayOrder;

    public Category() {}

    public String getId() {
        return id;
    }

    public void setId(String value) {
        this.id = value;
    }

    public String getName() {
        return name;
    }

    public void setName(String value) {
        this.name = value;
    }

    public long getDefaultLimitCents() {
        return defaultLimitCents;
    }

    public void setDefaultLimitCents(long value) {
        this.defaultLimitCents = value;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String value) {
        this.color = value;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int value) {
        this.displayOrder = value;
    }
}
