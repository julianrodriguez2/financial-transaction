package com.reconforge.config;

import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.TimeZone;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilderCustomizer;

@Configuration
public class JacksonConfiguration {

  @Bean
  Jackson2ObjectMapperBuilderCustomizer utcJacksonCustomizer() {
    return builder ->
        builder.modulesToInstall(JavaTimeModule.class).timeZone(TimeZone.getTimeZone("UTC"));
  }
}
