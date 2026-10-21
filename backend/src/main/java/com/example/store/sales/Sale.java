package com.example.store.sales;

import jakarta.persistence.*;

import java.math.BigDecimal;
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

    // "name surname" of the seller at sale time: a text snapshot, not a reference to the user.
    @Column(nullable = false, updatable = false, name = "created_by")
    private String createdBy;

    @Column(nullable = false, name = "created_at")
    private LocalDateTime createdAt;

    // Sum of the line totals and number of lines, kept up to date by addLine.
    @Column(nullable = false, name = "total")
    private BigDecimal total = BigDecimal.ZERO;

    @Column(nullable = false, name = "line_count")
    private Integer lineCount = 0;

    // Lines are saved with their sale and never deleted by the application: no REMOVE cascade, no orphanRemoval.
    @OneToMany(mappedBy = "sale", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @OrderBy("position")
    private List<Line> lines = new ArrayList<>();

    public Sale() {
        // required by JPA
    }

    public Sale(UUID organizationId, String createdBy, LocalDateTime createdAt) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public Integer getLineCount() {
        return lineCount;
    }

    public List<Line> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public void addLine(Line line) {
        lines.add(line);
        line.setSale(this);
        total = total.add(line.getTotal());
        lineCount = lines.size();
    }
}
