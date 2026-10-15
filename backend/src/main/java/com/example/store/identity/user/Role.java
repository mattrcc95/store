package com.example.store.identity.user;

public enum Role {

	// The single store owner: above all organizations, manages organizations and their users.
	SUPER_ADMIN,

	// Manages the REGULAR users of their own organization.
	ADMIN,

	REGULAR

}
