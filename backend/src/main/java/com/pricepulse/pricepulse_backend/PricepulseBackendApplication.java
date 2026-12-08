package com.pricepulse.pricepulse_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling 
public class PricepulseBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(PricepulseBackendApplication.class, args);
	}

}
