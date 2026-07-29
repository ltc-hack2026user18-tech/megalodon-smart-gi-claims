package com.smartgiclaims.worker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SmartGiClaimsWorkerApplicationTest {
  @LocalServerPort private int port;

  @Autowired private TestRestTemplate restTemplate;

  @Test
  void exposesWorkerLiveness() {
    assertThat(
            restTemplate
                .getForEntity(url("/actuator/health/liveness"), String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
