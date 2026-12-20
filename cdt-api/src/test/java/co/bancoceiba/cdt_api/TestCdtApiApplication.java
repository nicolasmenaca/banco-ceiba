package co.bancoceiba.cdt_api;

import org.springframework.boot.SpringApplication;

public class TestCdtApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(CdtApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
