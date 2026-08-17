package com.railconnect.user_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.autoconfigure.RefreshAutoConfiguration;
import org.springframework.cloud.client.CommonsClientAutoConfiguration;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryClientAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(exclude = {
		SimpleDiscoveryClientAutoConfiguration.class,
		CommonsClientAutoConfiguration.class,
		RefreshAutoConfiguration.class
})
@EnableFeignClients(basePackages = {"com.railconnect.user_service", "com.railconnect.common"})
@EnableScheduling
@ComponentScan(basePackages = {"com.railconnect.user_service", "com.railconnect.common"})
public class UserServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(UserServiceApplication.class, args);
	}

}

