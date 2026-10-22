package com.example.store.identity.organization;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.api.organization.OrganizationRequest;
import com.example.store.api.organization.OrganizationResponse;
import com.example.store.common.ApiException;

// Only reachable by the SUPER_ADMIN (enforced in SecurityConfig).
@Service
@Transactional(readOnly = true)
public class OrganizationService {

	private final OrganizationDao organizationDao;

	public OrganizationService(OrganizationDao organizationDao) {
		this.organizationDao = organizationDao;
	}

	@Transactional
	public OrganizationResponse create(OrganizationRequest request) {
		requireNameAvailable(request.name());
		return OrganizationMapper.toResponse(organizationDao.save(new Organization(request.name())));
	}

	public OrganizationResponse findById(UUID id) {
		return OrganizationMapper.toResponse(organizationDao.getById(id));
	}

	public List<OrganizationResponse> findAll() {
		return organizationDao.findAll().stream().map(OrganizationMapper::toResponse).toList();
	}

	@Transactional
	public OrganizationResponse rename(UUID id, OrganizationRequest request) {
		Organization organization = organizationDao.getById(id);
		if (!request.name().equals(organization.getName())) {
			requireNameAvailable(request.name());
			organization.setName(request.name());
		}
		return OrganizationMapper.toResponse(organization);
	}

	private void requireNameAvailable(String name) {
		if (organizationDao.existsByName(name)) {
			throw ApiException.conflict("Organization name '" + name + "' is already taken");
		}
	}

}
