package com.example.store.sales;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.article.ArticleChunkResponse;
import com.example.store.api.article.ArticleCreateRequest;
import com.example.store.api.article.ArticlePatchRequest;
import com.example.store.api.article.ArticleResponse;
import com.example.store.common.AfterCommit;
import com.example.store.common.ApiException;
import com.example.store.identity.auth.AuthenticatedUser;

// Every ADMIN and REGULAR sees the common articles plus their organization's own; another organization's
// articles don't exist for them (404). Creating, editing and deleting is for ADMINs (SecurityConfig), on their
// organization's articles only: the common ones are read-only (403).
// Logs: INFO when a change starts and once it is committed, WARN when it is rejected (ids only).
@Service
@Transactional(readOnly = true)
public class ArticleService {

	private static final Logger log = LoggerFactory.getLogger(ArticleService.class);

	static final int CHUNK_SIZE = 20;

	// Generated codes: A-000001, A-000002, ... per organization. Never equal to a common code (ART-0001, ...).
	static final String CODE_FORMAT = "A-%06d";

	private final ArticleDao articleDao;

	public ArticleService(ArticleDao articleDao) {
		this.articleDao = articleDao;
	}

	// Without a cursor: the first chunk plus the total. With one: the articles after it. A non-blank query keeps
	// only the articles whose description or code contains it (any case); inStock only those that can be sold
	// (stock above 0 or unlimited). total counts what is kept.
	public ArticleChunkResponse findChunk(AuthenticatedUser actor, String query, String after, boolean inStock) {
		UUID organizationId = actor.organizationId();
		String term = query == null || query.isBlank() ? null : query.strip();
		ArticleCursor cursor = after == null ? null : ArticleCursor.decode(after);
		// One extra row tells whether another chunk follows, without counting.
		List<Article> articles = term == null
				? articleDao.findChunk(organizationId, inStock, cursor, CHUNK_SIZE + 1)
				: articleDao.searchChunk(organizationId, inStock, term, cursor, CHUNK_SIZE + 1);
		boolean hasNext = articles.size() > CHUNK_SIZE;
		List<Article> chunk = articles.subList(0, Math.min(articles.size(), CHUNK_SIZE));
		List<ArticleResponse> items = chunk.stream().map(SalesMapper::toResponse).toList();
		String nextCursor = hasNext ? ArticleCursor.after(chunk.get(chunk.size() - 1)).encode() : null;
		Long total = after != null
				? null
				: term == null
						? articleDao.countVisible(organizationId, inStock)
						: articleDao.countMatching(organizationId, inStock, term);
		return new ArticleChunkResponse(items, nextCursor, total);
	}

	public ArticleResponse findById(AuthenticatedUser actor, UUID id) {
		return SalesMapper.toResponse(articleDao.getVisibleById(id, actor.organizationId()));
	}

	// A new article of the caller's organization, with the next generated code.
	@Transactional
	public ArticleResponse create(AuthenticatedUser actor, ArticleCreateRequest request) {
		UUID organizationId = actor.organizationId();
		log.info("Article creation started: by {}, organization {}", actor.id(), organizationId);
		String code = CODE_FORMAT.formatted(articleDao.nextCodeNumber(organizationId));
		Article saved = articleDao.save(new Article(organizationId, code, request.description().strip(),
				request.price(), request.stock()));
		UUID id = saved.getId();
		AfterCommit.run(() -> log.info("Article created: id {}, organization {}", id, organizationId));
		return SalesMapper.toResponse(saved);
	}

	// Partial update: description, price and stock; absent fields stay as they are.
	@Transactional
	public ArticleResponse update(AuthenticatedUser actor, UUID id, ArticlePatchRequest request) {
		log.info("Article update started: by {}, article {}", actor.id(), id);
		return rejectionsLogged("update", actor, () -> {
			Article article = ownArticle(articleDao.getVisibleByIdForUpdate(id, actor.organizationId()));
			if (request.description() != null) {
				article.setDescription(request.description().strip());
			}
			if (request.price() != null) {
				article.setPrice(request.price());
			}
			if (request.stock() != null) {
				article.setStock(request.stock());
			}
			AfterCommit.run(() -> log.info("Article updated: id {}", id));
			return SalesMapper.toResponse(article);
		});
	}

	// Only an article never sold: sale lines keep referring to theirs (409 otherwise).
	@Transactional
	public void delete(AuthenticatedUser actor, UUID id) {
		log.info("Article deletion started: by {}, article {}", actor.id(), id);
		rejectionsLogged("deletion", actor, () -> {
			Article article = ownArticle(articleDao.getVisibleByIdForUpdate(id, actor.organizationId()));
			if (articleDao.isSold(id)) {
				throw ApiException.conflict(
						"This article has been sold: it can't be deleted, past sales keep referring to it");
			}
			articleDao.delete(article);
			AfterCommit.run(() -> log.info("Article deleted: id {}", id));
			return null;
		});
	}

	// A visible article that isn't common is the caller's organization's own.
	private static Article ownArticle(Article article) {
		if (article.isCommon()) {
			throw ApiException.forbidden("Common articles can't be changed or deleted");
		}
		return article;
	}

	private static <T> T rejectionsLogged(String operation, AuthenticatedUser actor, Supplier<T> work) {
		try {
			return work.get();
		}
		catch (ApiException ex) {
			log.warn("Article {} rejected: by {}, {}", operation, actor.id(), ex.logSummary());
			throw ex;
		}
	}

}
