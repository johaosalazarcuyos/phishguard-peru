package pe.phishguard;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:phishguard-test",
		"phishguard.storage-dir=target/test-storage"
})
class PhishguardPeruApplicationTests {

	@Test
	void contextLoads() {
	}

}
