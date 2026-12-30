package com.najda.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Starts the application with whatever the environment points at, so it only runs when asked to: a plain
 * {@code ./mvnw test} must never touch a real database or Firebase project. The end-to-end tests start the packaged
 * application on a throwaway stack every time.
 */
@EnabledIfEnvironmentVariable(named = "NAJDA_CONTEXT_TEST", matches = "true")
@SpringBootTest
class NajdaApplicationTests {

	@Test
	void contextLoads() {
	}

}
