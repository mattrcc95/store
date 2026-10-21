package com.example.store.sales;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.common.ApiException;
import com.example.store.identity.auth.AuthenticatedUser;
import com.example.store.identity.organization.OrganizationDao;
import com.example.store.identity.user.Role;

// ADMINs and REGULARs see the sales of their own organization, the SUPER_ADMIN those of any organization.
@Service
@Transactional(readOnly = true)
public class SaleService {

	static final int CHUNK_SIZE = 20;

	private final SaleDao saleDao;

	private final OrganizationDao organizationDao;

	public SaleService(SaleDao saleDao, OrganizationDao organizationDao) {
		this.saleDao = saleDao;
		this.organizationDao = organizationDao;
	}

	public SaleResponse findById(AuthenticatedUser actor, UUID id) {
		Sale sale = actor.role() == Role.SUPER_ADMIN
				? saleDao.getWithLinesById(id)
				: saleDao.getWithLinesByIdAndOrganizationId(id, actor.organizationId());
		return SaleResponse.from(sale);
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
		Map<UUID, SaleLineTotals> totals = saleDao.findLineTotals(chunk);
		List<SaleSummaryResponse> items = chunk.stream()
				.map(sale -> SaleSummaryResponse.from(sale, totals.get(sale.getId())))
				.toList();
		String nextCursor = hasNext ? SaleCursor.after(chunk.get(chunk.size() - 1)).encode() : null;
		return new SaleChunkResponse(items, nextCursor);
	}

}
