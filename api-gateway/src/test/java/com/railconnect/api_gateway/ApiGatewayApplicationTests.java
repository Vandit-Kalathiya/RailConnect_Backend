package com.railconnect.api_gateway;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Disabled("Context loading disabled in unit test suite")
class ApiGatewayApplicationTests {

	@Test
	void contextLoads() {
	}

}
