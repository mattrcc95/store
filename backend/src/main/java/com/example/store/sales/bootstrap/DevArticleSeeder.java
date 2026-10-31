package com.example.store.sales.bootstrap;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.sales.Article;
import com.example.store.sales.ArticleDao;

// Local development only (profile "local"): fills an empty catalog with 200 sample articles, every product
// in every color (codes ART-0001..ART-0200). They are common articles: no organization (every organization sees
// them), unlimited stock. Outside local development they come from deploy/articles.sql. Does nothing once any
// article exists.
@Component
@Profile("local")
@Order(2)
public class DevArticleSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DevArticleSeeder.class);

	// Product and base price; each color adds 0.10 to it.
	private static final List<Product> PRODUCTS = List.of(
			new Product("Ballpoint pen", "1.20"), new Product("Gel pen", "1.80"),
			new Product("Pencil", "0.60"), new Product("Highlighter", "1.50"),
			new Product("Permanent marker", "2.20"), new Product("Notebook A5", "3.50"),
			new Product("Notebook A4", "4.90"), new Product("Sticky notes", "2.40"),
			new Product("Ring binder", "5.90"), new Product("Folder", "1.10"),
			new Product("Stapler", "8.50"), new Product("Scissors", "4.30"),
			new Product("Ruler 30 cm", "1.90"), new Product("Eraser", "0.80"),
			new Product("Pencil sharpener", "1.00"), new Product("Glue stick", "1.70"),
			new Product("Desk organizer", "12.90"), new Product("Backpack", "34.90"),
			new Product("Pencil case", "7.50"), new Product("Water bottle", "9.90"));

	private static final List<String> COLORS = List.of(
			"black", "blue", "red", "green", "yellow", "white", "grey", "orange", "purple", "pink");

	private static final BigDecimal COLOR_STEP = new BigDecimal("0.10");

	private final ArticleDao articleDao;

	public DevArticleSeeder(ArticleDao articleDao) {
		this.articleDao = articleDao;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (articleDao.count() > 0) {
			log.info("Dev article seed skipped: articles already exist");
			return;
		}
		List<Article> articles = new ArrayList<>();
		for (Product product : PRODUCTS) {
			for (int i = 0; i < COLORS.size(); i++) {
				String code = "ART-%04d".formatted(articles.size() + 1);
				BigDecimal price = product.basePrice().add(COLOR_STEP.multiply(BigDecimal.valueOf(i)));
				articles.add(new Article(code, product.name() + ", " + COLORS.get(i), price));
			}
		}
		articleDao.saveAll(articles);
		log.info("Dev article seed: created {} articles", articles.size());
	}

	private record Product(String name, BigDecimal basePrice) {

		Product(String name, String basePrice) {
			this(name, new BigDecimal(basePrice));
		}

	}

}
