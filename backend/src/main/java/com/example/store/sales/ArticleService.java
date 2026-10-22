package com.example.store.sales;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.article.ArticleChunkResponse;
import com.example.store.api.article.ArticleResponse;

// The catalog is global: every ADMIN and REGULAR sees all articles, whatever their organization.
@Service
@Transactional(readOnly = true)
public class ArticleService {

	static final int CHUNK_SIZE = 20;

	private final ArticleDao articleDao;

	public ArticleService(ArticleDao articleDao) {
		this.articleDao = articleDao;
	}

	// Without a cursor: the first chunk plus the total. With one: the articles after that code. A non-blank
	// query keeps only the articles whose description or code contains it (any case); total then counts those.
	public ArticleChunkResponse findChunk(String query, String after) {
		String term = query == null || query.isBlank() ? null : query.strip();
		// One extra row tells whether another chunk follows, without counting.
		List<Article> articles = term == null
				? articleDao.findChunk(after, CHUNK_SIZE + 1)
				: articleDao.searchChunk(term, after, CHUNK_SIZE + 1);
		boolean hasNext = articles.size() > CHUNK_SIZE;
		List<ArticleResponse> items = articles.stream().limit(CHUNK_SIZE).map(SalesMapper::toResponse).toList();
		String nextCursor = hasNext ? items.get(items.size() - 1).code() : null;
		Long total = after != null ? null : term == null ? articleDao.count() : articleDao.countMatching(term);
		return new ArticleChunkResponse(items, nextCursor, total);
	}

}
