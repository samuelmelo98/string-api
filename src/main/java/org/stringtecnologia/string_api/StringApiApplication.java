package org.stringtecnologia.string_api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {
		"org.stringtecnologia.string_api",
		"com.stringtecnologia"
})
@EntityScan(basePackages = {
		"org.stringtecnologia.string_api",
		"com.stringtecnologia.data.venda"
})
@EnableJpaRepositories(basePackages = {
		"org.stringtecnologia.string_api",
		"com.stringtecnologia.data.venda"
})
@ConfigurationPropertiesScan
public class StringApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(StringApiApplication.class, args);
	}
}