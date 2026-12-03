package com.project.springboot_thymeleaf;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.SecureRandom;
import java.util.HexFormat;

@SpringBootTest
class SpringbootThymeleafApplicationTests {

	/** JWT 서명 키는 필수라서, 테스트할 때마다 무작위 키를 만들어 넣는다 (저장소에 고정 키를 두지 않으려고) */
	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		byte[] key = new byte[64];
		new SecureRandom().nextBytes(key);
		registry.add("jwt.secret", () -> HexFormat.of().formatHex(key));
	}

	@Test
	void contextLoads() {
	}

}
