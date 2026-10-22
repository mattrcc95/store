package com.example.store.identity.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

// store.super-admin.*: all four come from env vars (STORE_SUPER_ADMIN_*) or the git-ignored local properties.
// The username is checked at every startup; password, name and surname are only used to create the account.
@ConfigurationProperties("store.super-admin")
public record SuperAdminProperties(String username, String password, String name, String surname) {
}
