package com.example.store.sales;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.sale.SaleChunkResponse;
import com.example.store.api.sale.SaleCreateRequest;
import com.example.store.api.sale.SaleLineRequest;
import com.example.store.api.sale.SaleResponse;
import com.example.store.api.sale.SaleSummaryResponse;
import com.example.store.api.user.Role;
import com.example.store.common.AfterCommit;
import com.example.store.common.ApiException;
import com.example.store.identity.auth.AuthenticatedUser;
import com.example.store.identity.organization.OrganizationDao;

// ADMINs and REGULARs sell for and see the sales of their own organization; the SUPER_ADMIN sees those of any
// organization but can't sell (SecurityConfig).
// Logs: INFO when closing a sale starts and once it is committed, WARN when it is rejected (ids only).
@Service
@Transactional(readOnly = true)
public class SaleService {

	private static final Logger log = LoggerFactory.getLogger(SaleService.class);

	static final int CHUNK_SIZE = 20;

	private final SaleDao saleDao;

	private final ArticleDao articleDao;

	private final OrganizationDao organizationDao;

	public SaleService(SaleDao saleDao, ArticleDao articleDao, OrganizationDao organizationDao) {
		this.saleDao = saleDao;
		this.articleDao = articleDao;
		this.organizationDao = organizationDao;
	}

	// Closes a sale: the caller's organization, the caller as seller, now as time; each line gets the article's
	// current price, the header the summed total and the line count. The sold pieces leave the articles' stock;
	// a sale that needs more than the stock is refused as a whole.
	@Transactional
	public SaleResponse create(AuthenticatedUser actor, SaleCreateRequest request) {
		List<SaleLineRequest> lineRequests = request.lines();
		log.info("Sale closing started: by {}, organization {}, {} lines", actor.id(), actor.organizationId(),
				lineRequests.size());
		try {
			// All the articles in one query, locked until the sale is saved: concurrent sales of the same article
			// take turns on its stock. Another organization's articles are unknown here.
			Map<UUID, Article> articles = articleDao
					.findVisibleForUpdate(lineRequests.stream().map(SaleLineRequest::articleId).distinct().toList(),
							actor.organizationId())
					.stream()
					.collect(Collectors.toMap(Article::getId, Function.identity()));
			// Truncated to the column precision (timestamp(6)), so the response shows what is stored.
			LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
			Sale sale = new Sale(actor.organizationId(), actor.fullName(), now);
			for (int i = 0; i < lineRequests.size(); i++) {
				SaleLineRequest lineRequest = lineRequests.get(i);
				Article article = articles.get(lineRequest.articleId());
				if (article == null) {
					throw ApiException.invalidField("lines[" + i + "].articleId", "no article has this id");
				}
				// Lines are taken out of the stock one by one, so the line that goes over it (an article may be
				// on several lines) gets the error, which names what was left for it.
				if (!article.hasInStock(lineRequest.quantity())) {
					throw ApiException.invalidField("lines[" + i + "].quantity",
							"only " + article.getStock() + " left in stock for this line");
				}
				article.removeFromStock(lineRequest.quantity());
				sale.addLine(new Line(i + 1, article, lineRequest.quantity()));
			}
			Sale saved = saleDao.save(sale);
			UUID id = saved.getId();
			int lineCount = saved.getLineCount();
			BigDecimal total = saved.getTotal();
			AfterCommit.run(() -> log.info("Sale closed: id {}, organization {}, {} lines, total {}", id,
					actor.organizationId(), lineCount, total));
			return SalesMapper.toResponse(saved);
		}
		catch (ApiException ex) {
			log.warn("Sale closing rejected: by {}, {}", actor.id(), ex.logSummary());
			throw ex;
		}
	}

	public SaleResponse findById(AuthenticatedUser actor, UUID id) {
		Sale sale = actor.role() == Role.SUPER_ADMIN
				? saleDao.getWithLinesById(id)
				: saleDao.getWithLinesByIdAndOrganizationId(id, actor.organizationId());
		return SalesMapper.toResponse(sale);
	}

	// One chunk of the organization's sales, newest first, as summaries: the first one without a cursor, then
	// the ones after it. The SUPER_ADMIN must name the organization; everybody else gets their own and must not
	// name one.
	public SaleChunkResponse findChunk(AuthenticatedUser actor, UUID organizationId, String after) {
		UUID scope;
		if (actor.role() == Role.SUPER_ADMIN) {
			if (organizationId == null) {
				throw ApiException.invalidField("organizationId", "it is required");
			}
			scope = organizationDao.getById(organizationId).getId();
		}
		else {
			if (organizationId != null) {
				throw ApiException.invalidField("organizationId",
						"it must not be set: you see the sales of your organization");
			}
			scope = actor.organizationId();
		}
		SaleCursor cursor = after == null ? null : SaleCursor.decode(after);
		// One extra row tells whether another chunk follows, without counting.
		List<Sale> sales = saleDao.findChunk(scope, cursor, CHUNK_SIZE + 1);
		boolean hasNext = sales.size() > CHUNK_SIZE;
		List<Sale> chunk = sales.subList(0, Math.min(sales.size(), CHUNK_SIZE));
		List<SaleSummaryResponse> items = chunk.stream().map(SalesMapper::toSummary).toList();
		String nextCursor = hasNext ? SaleCursor.after(chunk.get(chunk.size() - 1)).encode() : null;
		return new SaleChunkResponse(items, nextCursor);
	}

}
