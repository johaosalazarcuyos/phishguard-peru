package pe.phishguard;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:phishguard-test;MODE=PostgreSQL",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"phishguard.storage-dir=target/test-storage"
})
class PhishguardPeruApplicationTests {

	@Test
	void contextLoads() {
	}

}
