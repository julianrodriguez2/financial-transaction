package com.reconforge.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OpenApiConfigurationTest {

  @Test
  void publishesVersionedApiMetadataAndBearerSecurityScheme() {
    var api = new OpenApiConfiguration().reconForgeOpenApi();

    assertThat(api.getInfo().getVersion()).isEqualTo("v1");
    assertThat(api.getComponents().getSecuritySchemes()).containsKey("bearerAuth");
    assertThat(api.getComponents().getSecuritySchemes().get("bearerAuth").getScheme())
        .isEqualTo("bearer");
  }
}
