package com.example.store.sales;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(schema = "sales", name = "line")
public class Line {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "line_id")
    private UUID id;

    @Column(nullable = false, name = "position")
    private Integer position;

    @Column(nullable = false, name = "quantity")
    private Integer quantity;

    @Column(nullable = false, name = "price_at_sale_time")
    private BigDecimal priceAtSaleTime;

    @Column(nullable = false, name = "total")
    private BigDecimal total;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", nullable = false)
    private Article article;

    public Line() {
        // required by JPA
    }

    public Line(Integer position, Article article, Integer quantity) {
        this.position = position;
        this.article = article;
        this.priceAtSaleTime = article.getPrice(); // price at sale time, unaffected by later article price changes
        setQuantity(quantity);
    }

    public UUID getId() {
        return id;
    }

    public Integer getPosition() {
        return position;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public BigDecimal getPriceAtSaleTime() {
        return priceAtSaleTime;
    }

    public BigDecimal getTotal() {
        return total;
    }

    // Private: the sale header total (Sale.addLine) is computed from the line totals, so a line is fixed once created.
    private void setQuantity(Integer quantity) {
        this.quantity = quantity;
        this.total = priceAtSaleTime.multiply(BigDecimal.valueOf(quantity));
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public Sale getSale() {
        return sale;
    }

    void setSale(Sale sale) {
        this.sale = sale;
    }

    public Article getArticle() {
        return article;
    }
}
