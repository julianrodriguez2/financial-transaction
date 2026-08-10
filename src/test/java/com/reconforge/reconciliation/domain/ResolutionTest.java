package com.reconforge.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolutionTest {

  @Test
  void manuallyLinkedResolutionCanResolveExactlyOnce() {
    Resolution resolution =
        Resolution.manualLink(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            "Linked after review");

    resolution.resolve("Confirmed by analyst");

    assertThat(resolution.getStatus()).isEqualTo(ResolutionStatus.RESOLVED);
    assertThat(resolution.getResolvedAt()).isNotNull();
    assertThatThrownBy(() -> resolution.resolve("again")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void directResolutionHasNoManualTransactionPair() {
    Resolution resolution =
        Resolution.resolve(UUID.randomUUID(), UUID.randomUUID(), "Accepted variance");

    assertThat(resolution.getStatus()).isEqualTo(ResolutionStatus.RESOLVED);
    assertThat(resolution.getManualInternalTransactionId()).isNull();
    assertThat(resolution.getManualExternalTransactionId()).isNull();
  }
}
