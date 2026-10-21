package com.example.store.sales;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ArticleRepository extends JpaRepository<Article, UUID> {

	// Keyset pagination on the unique (hence indexed) code: every chunk costs the same, however deep.
	List<Article> findAllByOrderByCodeAsc(Limit limit);

	List<Article> findByCodeGreaterThanOrderByCodeAsc(String code, Limit limit);

	// Search: pattern is an ILIKE pattern ('%term%', wildcards in the term escaped with '!'), served by the
	// trigram indexes on description and code (V5).
	@Query("""
			select a from Article a
			where a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!'
			order by a.code""")
	List<Article> search(String pattern, Limit limit);

	@Query("""
			select a from Article a
			where (a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!') and a.code > :after
			order by a.code""")
	List<Article> searchAfter(String pattern, String after, Limit limit);

	@Query("""
			select count(a) from Article a
			where a.description ilike :pattern escape '!' or a.code ilike :pattern escape '!'""")
	long countMatching(String pattern);

}
