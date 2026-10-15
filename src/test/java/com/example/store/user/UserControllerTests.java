package com.example.store.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.example.store.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class UserControllerTests {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@BeforeEach
	void cleanDb() {
		userRepository.deleteAll();
	}

	@Test
	void createStoresUserWithGeneratedId() throws Exception {
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Mario\",\"surname\":\"Rossi\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.name").value("Mario"))
				.andExpect(jsonPath("$.surname").value("Rossi"));

		assertThat(userRepository.findAll()).singleElement()
				.satisfies(u -> assertThat(u.getId()).isNotNull());
	}

	@Test
	void createRejectsMissingFields() throws Exception {
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mario\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"));
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be null"))
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"));

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void fetchByIdAndFetchAll() throws Exception {
		User mario = userRepository.save(new User("Mario", "Rossi"));
		userRepository.save(new User("Luigi", "Verdi"));

		mockMvc.perform(get("/users/{id}", mario.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(mario.getId().toString()))
				.andExpect(jsonPath("$.name").value("Mario"));
		mockMvc.perform(get("/users"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void fetchUnknownOrMalformedId() throws Exception {
		mockMvc.perform(get("/users/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
		mockMvc.perform(get("/users/not-a-uuid")).andExpect(status().isBadRequest());
	}

	@Test
	void updateWithWholePayload() throws Exception {
		User mario = userRepository.save(new User("Mario", "Rossi"));

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\",\"surname\":\"Bianchi\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Maria"))
				.andExpect(jsonPath("$.surname").value("Bianchi"));

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Maria");
		assertThat(reloaded.getSurname()).isEqualTo("Bianchi");
	}

	@Test
	void partialUpdateChangesOnlyProvidedFields() throws Exception {
		User mario = userRepository.save(new User("Mario", "Rossi"));

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"surname\":\"Bianchi\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Mario"))
				.andExpect(jsonPath("$.surname").value("Bianchi"));

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Mario");
		assertThat(reloaded.getSurname()).isEqualTo("Bianchi");
	}

	@Test
	void updateRejectsExplicitNullAndUnknownId() throws Exception {
		User mario = userRepository.save(new User("Mario", "Rossi"));

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\",\"surname\":null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"));
		mockMvc.perform(patch("/users/{id}", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\"}"))
				.andExpect(status().isNotFound());

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Mario");
		assertThat(reloaded.getSurname()).isEqualTo("Rossi");
	}

	@Test
	void deleteRemovesUser() throws Exception {
		User mario = userRepository.save(new User("Mario", "Rossi"));

		mockMvc.perform(delete("/users/{id}", mario.getId())).andExpect(status().isNoContent());
		assertThat(userRepository.existsById(mario.getId())).isFalse();

		mockMvc.perform(delete("/users/{id}", mario.getId())).andExpect(status().isNotFound());
	}

}
