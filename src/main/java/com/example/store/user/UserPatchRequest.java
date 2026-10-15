package com.example.store.user;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

// Payload for partial update: a field left out of the JSON stays unchanged (stays null here),
// a field sent as an explicit null is rejected by Jackson (Nulls.FAIL) and answered with a 400.
// Deliberately a setter-based class, not a record: with a constructor Jackson would treat
// missing fields as nulls and Nulls.FAIL would reject them too.
public class UserPatchRequest {

	@JsonSetter(nulls = Nulls.FAIL)
	private String name;

	@JsonSetter(nulls = Nulls.FAIL)
	private String surname;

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

}
