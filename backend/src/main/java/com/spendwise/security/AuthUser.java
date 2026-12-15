package com.spendwise.security;

/** The logged-in user, taken only from the verified token and never from the request body. */
public record AuthUser(Long id) {
}
