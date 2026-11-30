package com.academiacirculo.academia;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties="academia.finanzas.emision-automatica=false")
class AcademiaApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
