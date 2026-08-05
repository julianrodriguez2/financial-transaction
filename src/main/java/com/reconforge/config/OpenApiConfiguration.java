package com.reconforge.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

  @Bean
  OpenAPI reconForgeOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("ReconForge API")
                .version("v1")
                .description("Financial transaction reconciliation engine API."));
  }
}
