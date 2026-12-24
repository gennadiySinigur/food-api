package com.gennadiysinigur.foodapi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;

@SpringBootTest
@ImportTestcontainers(TestDatabase.class)
class FoodApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
