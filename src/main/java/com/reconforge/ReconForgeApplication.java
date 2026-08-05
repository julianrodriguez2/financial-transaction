package com.reconforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ReconForgeApplication {

  public static void main(String[] args) {
    SpringApplication.run(ReconForgeApplication.class, args);
  }
}
