package com.example.store.sales;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(schema = "sales", name = "sale")
public class Sale {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "sale_id")
    private UUID id;

    // Plain id instead of a @ManyToOne Organization: the sales module doesn't map identity's entities
    // (the database still enforces the foreign key).
    @Column(nullable = false, updatable = false, name = "organization_id")
    private UUID organizationId;

    @Column(nullable = false, name = "created_at")
    private LocalDateTime createdAt;

    // Lines are saved with their sale and never deleted by the application: no REMOVE cascade, no orphanRemoval.
    @OneToMany(mappedBy = "sale", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @OrderBy("position")
    private List<Line> lines = new ArrayList<>();

    public Sale() {
        // required by JPA
    }

    public Sale(UUID organizationId, LocalDateTime createdAt) {
        this.organizationId = organizationId;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public List<Line> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public void addLine(Line line) {
        lines.add(line);
        line.setSale(this);
    }
}