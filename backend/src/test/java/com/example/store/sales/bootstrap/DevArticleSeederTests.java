package com.example.store.sales.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.store.IntegrationTestSupport;
import com.example.store.sales.Article;
import com.example.store.sales.ArticleDao;

// The seeder only runs with the "local" profile; here it is instantiated directly.
class DevArticleSeederTests extends IntegrationTestSupport {

	@Autowired
	ArticleDao articleDao;

	@Test
	void seedsTwoHundredArticlesOnce() {
		DevArticleSeeder seeder = new DevArticleSeeder(articleDao);

		seeder.run(null);
		seeder.run(null);

		assertThat(articleRepository.findAll()).hasSize(200)
				.extracting(Article::getCode).doesNotHaveDuplicates()
				.contains("ART-0001", "ART-0200");
		Article first = articleRepository.findAll().stream()
				.filter(article -> article.getCode().equals("ART-0001")).findFirst().orElseThrow();
		assertThat(first.getDescription()).isEqualTo("Ballpoint pen, black");
		assertThat(first.getPrice()).isEqualByComparingTo(new BigDecimal("1.20"));
	}

}
