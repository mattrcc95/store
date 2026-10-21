package com.example.store.sales;

import java.util.List;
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

	// The SUPER_ADMIN must name the organization; everybody else gets their own and must not name one.
	public List<SaleResponse> findAll(AuthenticatedUser actor, UUID organizationId) {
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
		return saleDao.findAllWithLinesByOrganizationId(scope).stream().map(SaleResponse::from).toList();
	}

}
