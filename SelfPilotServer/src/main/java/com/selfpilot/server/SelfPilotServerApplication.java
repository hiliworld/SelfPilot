package com.selfpilot.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.selfpilot.server.module.*.mapper")
public class SelfPilotServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(SelfPilotServerApplication.class, args);
	}

}
