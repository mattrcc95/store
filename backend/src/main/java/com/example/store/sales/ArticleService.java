package com.example.store.sales;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The catalog is global: every ADMIN and REGULAR sees all articles, whatever their organization.
@Service
@Transactional(readOnly = true)
public class ArticleService {

	static final int CHUNK_SIZE = 20;

	private final ArticleDao articleDao;

	public ArticleService(ArticleDao articleDao) {
		this.articleDao = articleDao;
	}

	// Without a cursor: the first chunk plus the total. With one: the articles after that code.
	public ArticleChunkResponse findChunk(String after) {
		// One extra row tells whether another chunk follows, without counting.
		List<Article> articles = articleDao.findChunk(after, CHUNK_SIZE + 1);
		boolean hasNext = articles.size() > CHUNK_SIZE;
		List<ArticleResponse> items = articles.stream().limit(CHUNK_SIZE).map(ArticleResponse::from).toList();
		String nextCursor = hasNext ? items.get(items.size() - 1).code() : null;
		Long total = after == null ? articleDao.count() : null;
		return new ArticleChunkResponse(items, nextCursor, total);
	}

}
