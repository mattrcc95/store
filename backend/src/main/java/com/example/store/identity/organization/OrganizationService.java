package com.example.store.identity.organization;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.organization.OrganizationRequest;
import com.example.store.api.organization.OrganizationResponse;
import com.example.store.common.AfterCommit;
import com.example.store.common.ApiException;

// Only reachable by the SUPER_ADMIN (enforced in SecurityConfig).
// Logs: INFO when a create/rename starts and once it is committed, WARN when it is rejected.
@Service
@Transactional(readOnly = true)
public class OrganizationService {

	private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);

	private final OrganizationDao organizationDao;

	public OrganizationService(OrganizationDao organizationDao) {
		this.organizationDao = organizationDao;
	}

	@Transactional
	public OrganizationResponse create(OrganizationRequest request) {
		log.info("Organization creation started: name '{}'", request.name());
		try {
			requireNameAvailable(request.name());
			Organization organization = organizationDao.save(new Organization(request.name()));
			UUID id = organization.getId();
			AfterCommit.run(() -> log.info("Organization created: id {}", id));
			return OrganizationMapper.toResponse(organization);
		}
		catch (ApiException ex) {
			log.warn("Organization creation rejected: {}", ex.logSummary());
			throw ex;
		}
	}

	public OrganizationResponse findById(UUID id) {
		return OrganizationMapper.toResponse(organizationDao.getById(id));
	}

	public List<OrganizationResponse> findAll() {
		return organizationDao.findAll().stream().map(OrganizationMapper::toResponse).toList();
	}

	@Transactional
	public OrganizationResponse rename(UUID id, OrganizationRequest request) {
		log.info("Organization rename started: id {}, new name '{}'", id, request.name());
		try {
			Organization organization = organizationDao.getById(id);
			if (request.name().equals(organization.getName())) {
				log.info("Organization rename: id {} unchanged (same name)", id);
				return OrganizationMapper.toResponse(organization);
			}
			requireNameAvailable(request.name());
			organization.setName(request.name());
			AfterCommit.run(() -> log.info("Organization renamed: id {}", id));
			return OrganizationMapper.toResponse(organization);
		}
		catch (ApiException ex) {
			log.warn("Organization rename rejected: id {}, {}", id, ex.logSummary());
			throw ex;
		}
	}

	private void requireNameAvailable(String name) {
		if (organizationDao.existsByName(name)) {
			throw ApiException.conflict("Organization name '" + name + "' is already taken");
		}
	}

}
