package com.example.store.identity.organization;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.store.common.ApiException;
import com.example.store.identity.user.UserDao;

// Only reachable by the SUPER_ADMIN (enforced in SecurityConfig).
@Service
@Transactional(readOnly = true)
public class OrganizationService {

	private final OrganizationDao organizationDao;

	private final UserDao userDao;

	public OrganizationService(OrganizationDao organizationDao, UserDao userDao) {
		this.organizationDao = organizationDao;
		this.userDao = userDao;
	}

	@Transactional
	public OrganizationResponse create(OrganizationRequest request) {
		requireNameAvailable(request.name());
		return OrganizationResponse.from(organizationDao.save(new Organization(request.name())));
	}

	public OrganizationResponse findById(UUID id) {
		return OrganizationResponse.from(organizationDao.getById(id));
	}

	public List<OrganizationResponse> findAll() {
		return organizationDao.findAll().stream().map(OrganizationResponse::from).toList();
	}

	@Transactional
	public OrganizationResponse rename(UUID id, OrganizationRequest request) {
		Organization organization = organizationDao.getById(id);
		if (!request.name().equals(organization.getName())) {
			requireNameAvailable(request.name());
			organization.setName(request.name());
		}
		return OrganizationResponse.from(organization);
	}

	// Deletes the organization together with all its ADMIN and REGULAR users. Their tokens stop working
	// immediately, because every request re-checks that the user still exists.
	@Transactional
	public void delete(UUID id) {
		Organization organization = organizationDao.getByIdForUpdate(id);
		userDao.deleteAllByOrganizationId(id);
		organizationDao.delete(organization);
	}

	private void requireNameAvailable(String name) {
		if (organizationDao.existsByName(name)) {
			throw ApiException.conflict("Organization name '" + name + "' is already taken");
		}
	}

}
