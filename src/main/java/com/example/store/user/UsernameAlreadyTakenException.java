package com.example.store.user;

public class UsernameAlreadyTakenException extends RuntimeException {

	public UsernameAlreadyTakenException(String username) {
		super("Username '" + username + "' is already taken");
	}

}
