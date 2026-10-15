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
import org.springframework.security.crypto.password.PasswordEncoder;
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

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void cleanDb() {
		userRepository.deleteAll();
	}

	private User saveUser(String name, String surname, String username, String password) {
		return userRepository.save(new User(name, surname, username, passwordEncoder.encode(password)));
	}

	@Test
	void createStoresUserWithGeneratedIdAndHashedPassword() throws Exception {
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Mario\",\"surname\":\"Rossi\",\"username\":\"mrossi\",\"password\":\"s3cret\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.name").value("Mario"))
				.andExpect(jsonPath("$.surname").value("Rossi"))
				.andExpect(jsonPath("$.username").value("mrossi"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		User stored = userRepository.findAll().get(0);
		assertThat(stored.getId()).isNotNull();
		assertThat(stored.getPasswordHash()).isNotEqualTo("s3cret");
		assertThat(passwordEncoder.matches("s3cret", stored.getPasswordHash())).isTrue();
	}

	@Test
	void createRejectsMissingFields() throws Exception {
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Mario\",\"surname\":\"Rossi\",\"username\":\"mrossi\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must not be null"));
		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").value("it must not be null"))
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"))
				.andExpect(jsonPath("$.errors.username").value("it must not be null"))
				.andExpect(jsonPath("$.errors.password").value("it must not be null"));

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void createRejectsDuplicateUsername() throws Exception {
		saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Marco\",\"surname\":\"Rossi\",\"username\":\"mrossi\",\"password\":\"other\"}"))
				.andExpect(status().isConflict());

		assertThat(userRepository.count()).isEqualTo(1);
	}

	@Test
	void createRejectsPasswordLongerThan72Bytes() throws Exception {
		String tooLong = "x".repeat(73);

		mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Mario\",\"surname\":\"Rossi\",\"username\":\"mrossi\",\"password\":\"" + tooLong + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must not exceed 72 bytes"));

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void fetchByIdAndFetchAll() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");
		saveUser("Luigi", "Verdi", "lverdi", "s3cret");

		mockMvc.perform(get("/users/{id}", mario.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(mario.getId().toString()))
				.andExpect(jsonPath("$.name").value("Mario"))
				.andExpect(jsonPath("$.username").value("mrossi"))
				.andExpect(jsonPath("$.password").doesNotExist());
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
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\",\"surname\":\"Bianchi\",\"username\":\"mbianchi\",\"password\":\"n3w\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Maria"))
				.andExpect(jsonPath("$.surname").value("Bianchi"))
				.andExpect(jsonPath("$.username").value("mbianchi"));

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Maria");
		assertThat(reloaded.getSurname()).isEqualTo("Bianchi");
		assertThat(reloaded.getUsername()).isEqualTo("mbianchi");
		assertThat(passwordEncoder.matches("n3w", reloaded.getPasswordHash())).isTrue();
	}

	@Test
	void partialUpdateChangesOnlyProvidedFields() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"surname\":\"Bianchi\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Mario"))
				.andExpect(jsonPath("$.surname").value("Bianchi"))
				.andExpect(jsonPath("$.username").value("mrossi"));

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Mario");
		assertThat(reloaded.getSurname()).isEqualTo("Bianchi");
		assertThat(passwordEncoder.matches("s3cret", reloaded.getPasswordHash())).isTrue();
	}

	@Test
	void partialUpdateOfPasswordOnly() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"password\":\"n3w\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("mrossi"))
				.andExpect(jsonPath("$.password").doesNotExist());

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(passwordEncoder.matches("n3w", reloaded.getPasswordHash())).isTrue();
		assertThat(reloaded.getUsername()).isEqualTo("mrossi");
	}

	@Test
	void updateToSameUsernameIsAllowedButTakenUsernameIsRejected() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");
		saveUser("Luigi", "Verdi", "lverdi", "s3cret");

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"mrossi\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"lverdi\"}"))
				.andExpect(status().isConflict());

		assertThat(userRepository.findById(mario.getId()).orElseThrow().getUsername()).isEqualTo("mrossi");
	}

	@Test
	void updateRejectsExplicitNullAndUnknownId() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\",\"surname\":null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.surname").value("it must not be null"));
		mockMvc.perform(patch("/users/{id}", mario.getId()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"password\":null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.password").value("it must not be null"));
		mockMvc.perform(patch("/users/{id}", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Maria\"}"))
				.andExpect(status().isNotFound());

		User reloaded = userRepository.findById(mario.getId()).orElseThrow();
		assertThat(reloaded.getName()).isEqualTo("Mario");
		assertThat(reloaded.getSurname()).isEqualTo("Rossi");
		assertThat(passwordEncoder.matches("s3cret", reloaded.getPasswordHash())).isTrue();
	}

	@Test
	void deleteRemovesUser() throws Exception {
		User mario = saveUser("Mario", "Rossi", "mrossi", "s3cret");

		mockMvc.perform(delete("/users/{id}", mario.getId())).andExpect(status().isNoContent());
		assertThat(userRepository.existsById(mario.getId())).isFalse();

		mockMvc.perform(delete("/users/{id}", mario.getId())).andExpect(status().isNotFound());
	}

}
