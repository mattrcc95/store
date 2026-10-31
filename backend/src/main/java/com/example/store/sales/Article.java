package com.example.store.sales;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(schema = "sales", name = "article")
public class Article {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "article_id")
	private UUID id;

	// null = a common article, seen by every organization. Plain id, like Sale.organizationId.
	@Column(updatable = false, name = "organization_id")
	private UUID organizationId;

	// Unique within the organization (or among the common articles); never changed after creation.
	@Column(nullable = false, updatable = false, name = "code")
	private String code;

	@Column(nullable = false, name = "description")
	private String description;

	@Column(nullable = false, name = "price")
	private BigDecimal price;

	// null = unlimited (common articles only).
	@Column(name = "stock")
	private Integer stock;

	public Article() {
		// required by JPA
	}

	// A common article: unlimited stock.
	public Article(String code, String description, BigDecimal price) {
		this(null, code, description, price, null);
	}

	public Article(UUID organizationId, String code, String description, BigDecimal price, Integer stock) {
		this.organizationId = organizationId;
		this.code = code;
		this.description = description;
		this.price = price;
		this.stock = stock;
	}

	public UUID getId() {
		return id;
	}

	public UUID getOrganizationId() {
		return organizationId;
	}

	public boolean isCommon() {
		return organizationId == null;
	}

	public String getCode() {
		return code;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public BigDecimal getPrice() {
		return price;
	}

	public void setPrice(BigDecimal price) {
		this.price = price;
	}

	public Integer getStock() {
		return stock;
	}

	public void setStock(Integer stock) {
		this.stock = stock;
	}

	// Whether `quantity` pieces can be sold: always with unlimited stock.
	public boolean hasInStock(int quantity) {
		return stock == null || stock >= quantity;
	}

	// Takes sold pieces out of the stock (unlimited stock stays unlimited). Check hasInStock first.
	public void removeFromStock(int quantity) {
		if (stock != null) {
			stock -= quantity;
		}
	}
}
