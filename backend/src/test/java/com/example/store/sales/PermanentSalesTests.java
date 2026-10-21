package com.example.store.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.store.IntegrationTestSupport;
import com.example.store.identity.organization.Organization;

// The V5 triggers, hit with plain SQL as a manual session would: sales and lines can't be deleted or
// truncated, and an organization with sales can't be deleted without the purge.
class PermanentSalesTests extends IntegrationTestSupport {

	@Autowired
	TransactionTemplate transactionTemplate;

	Organization organization;

	Organization other;

	Sale sale;

	@BeforeEach
	void setUp() {
		organization = organization("org_a");
		other = organization("org_b");
		Article pen = articleRepository.save(new Article("PEN", "Blue pen", new BigDecimal("2.50")));
		sale = new Sale(organization.getId(), LocalDateTime.now());
		sale.addLine(new Line(1, pen, 2));
		sale = saleRepository.save(sale);
	}

	@Test
	void saleCannotBeDeleted() {
		assertThatThrownBy(() -> jdbc.update("DELETE FROM sales.sale WHERE sale_id = ?", sale.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("DELETE on sales.sale is not allowed");
		assertThatThrownBy(() -> jdbc.update("DELETE FROM sales.sale"))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(saleRepository.existsById(sale.getId())).isTrue();
	}

	@Test
	void lineCannotBeDeleted() {
		assertThatThrownBy(() -> jdbc.update("DELETE FROM sales.line WHERE sale_id = ?", sale.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("DELETE on sales.line is not allowed");

		assertThat(lineCount()).isEqualTo(1);
	}

	@Test
	void salesAndLinesCannotBeTruncated() {
		for (String statement : new String[] { "TRUNCATE sales.line", "TRUNCATE sales.sale CASCADE",
				"TRUNCATE sales.sale, sales.line" }) {
			assertThatThrownBy(() -> jdbc.execute(statement))
					.as(statement)
					.isInstanceOf(DataIntegrityViolationException.class)
					.hasMessageContaining("TRUNCATE on sales.");
		}

		assertThat(saleRepository.existsById(sale.getId())).isTrue();
		assertThat(lineCount()).isEqualTo(1);
	}

	@Test
	void organizationWithSalesCannotBeDeletedDirectly() {
		// no users in it: only the sale's foreign key (ON DELETE RESTRICT) is in the way
		assertThatThrownBy(() -> jdbc.update("DELETE FROM identity.organizations WHERE id = ?", organization.getId()))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("fk_sale_organization");

		assertThat(organizationRepository.existsById(organization.getId())).isTrue();
	}

	@Test
	void purgePermissionEndsWithThePurge() {
		// same transaction: the purge switches its flag off before returning
		assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
			jdbc.queryForList("SELECT * FROM identity.purge_organization(?)", other.getId());
			jdbc.update("DELETE FROM sales.sale WHERE sale_id = ?", sale.getId());
		})).isInstanceOf(DataIntegrityViolationException.class);
		// later transaction: the flag was transaction-local anyway
		jdbc.queryForList("SELECT * FROM identity.purge_organization(?)", other.getId());
		assertThatThrownBy(() -> jdbc.update("DELETE FROM sales.sale WHERE sale_id = ?", sale.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(saleRepository.existsById(sale.getId())).isTrue();
	}

	private long lineCount() {
		return jdbc.queryForObject("SELECT count(*) FROM sales.line WHERE sale_id = ?", Long.class, sale.getId());
	}

}
