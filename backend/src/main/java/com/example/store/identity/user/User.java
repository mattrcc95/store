package com.example.store.identity.user;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.example.store.api.user.Role;
import com.example.store.identity.organization.Organization;

@Entity
@Table(schema = "identity", name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String surname;

	@Column(nullable = false, unique = true)
	private String username;

	// Only the hash is stored, never the raw password.
	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Role role;

	// Null only for the SUPER_ADMIN (enforced by a CHECK constraint).
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "organization_id")
	private Organization organization;

	// Embedded in every JWT; bumping it revokes all tokens issued before (see changePassword).
	@Column(name = "token_version", nullable = false)
	private int tokenVersion;

	protected User() {
		// required by JPA
	}

	public User(
			String name,
			String surname,
			String username,
			String passwordHash,
			Role role,
			Organization organization
	) {
		this.name = name;
		this.surname = surname;
		this.username = normalizeUsername(username);
		this.passwordHash = passwordHash;
		this.role = role;
		this.organization = organization;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getSurname() {
		return surname;
	}

	public void setSurname(String surname) {
		this.surname = surname;
	}

	public String getUsername() {
		return username;
	}

	// Usernames are case-insensitive: always stored (and looked up) trimmed and lower-cased.
	public static String normalizeUsername(String username) {
		return username.strip().toLowerCase(Locale.ROOT);
	}

	public void setUsername(String username) {
		this.username = normalizeUsername(username);
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	// A new password logs the user out everywhere: every token issued so far carries the old version.
	public void changePassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.tokenVersion++;
	}

	public Role getRole() {
		return role;
	}

	public Organization getOrganization() {
		return organization;
	}

	// Doesn't initialize the lazy organization proxy, so it is safe outside a transaction.
	public UUID getOrganizationId() {
		return organization == null ? null : organization.getId();
	}

	public int getTokenVersion() {
		return tokenVersion;
	}

}
