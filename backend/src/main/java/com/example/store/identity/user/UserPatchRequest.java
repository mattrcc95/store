package com.example.store.identity.user;

import jakarta.validation.constraints.Pattern;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

// Payload for PATCH /users/me. Role and organization can't be changed: sending them is an unknown field (400).
// Partial update: a field left out of the JSON stays unchanged (stays null here), a field sent as an explicit
// null is rejected by Jackson (Nulls.FAIL), a blank one by @Pattern (which, unlike @NotBlank, accepts null).
// Deliberately a setter-based class, not a record: with a constructor Jackson would treat missing fields as
// nulls and Nulls.FAIL would reject them too.
public class UserPatchRequest {

	private static final String NOT_BLANK = "(?s).*\\S.*";

	private static final String NOT_BLANK_MESSAGE = "it must not be blank";

	@JsonSetter(nulls = Nulls.FAIL)
	@Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE)
	private String name;

	@JsonSetter(nulls = Nulls.FAIL)
	@Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE)
	private String surname;

	@JsonSetter(nulls = Nulls.FAIL)
	@Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE)
	private String username;

	@JsonSetter(nulls = Nulls.FAIL)
	@Pattern(regexp = NOT_BLANK, message = NOT_BLANK_MESSAGE)
	private String password;

	public String name() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String surname() {
		return surname;
	}

	public void setSurname(String surname) {
		this.surname = surname;
	}

	public String username() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String password() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

}
