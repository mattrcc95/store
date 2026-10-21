package com.example.store.sales;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleRepository extends JpaRepository<Article, UUID> {

	// Keyset pagination on the unique (hence indexed) code: every chunk costs the same, however deep.
	List<Article> findAllByOrderByCodeAsc(Limit limit);

	List<Article> findByCodeGreaterThanOrderByCodeAsc(String code, Limit limit);

}
