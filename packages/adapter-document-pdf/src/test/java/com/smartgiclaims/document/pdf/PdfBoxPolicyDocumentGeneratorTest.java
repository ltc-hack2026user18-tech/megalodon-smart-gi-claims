package com.smartgiclaims.document.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartgiclaims.application.document.PolicyDocumentContent;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PdfBoxPolicyDocumentGeneratorTest {
  @Test
  void generatesStablePdfBytesAndHash() {
    PdfBoxPolicyDocumentGenerator generator = new PdfBoxPolicyDocumentGenerator();
    PolicyDocumentContent content =
        new PolicyDocumentContent(
            new PolicyId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            new ActorRef("insurer:test"),
            new ActorRef("customer:test"),
            "weather-income-shield@1",
            "Weather Income Shield",
            "rainfall-at-or-above@1",
            TriggerType.RAINFALL_AT_OR_ABOVE,
            "mm",
            "location:blr-zone-1",
            new CoverWindow(
                Instant.parse("2026-07-27T00:00:00Z"), Instant.parse("2026-08-03T00:00:00Z")),
            50,
            "Payment follows the configured rainfall event, so actual loss may differ.",
            Money.inr(100_000));

    var first = generator.generate(content);
    var second = generator.generate(content);

    assertArrayEquals(first.content(), second.content());
    assertEquals(first.sha256(), second.sha256());
    assertTrue(
        new String(first.content(), 0, 5, java.nio.charset.StandardCharsets.US_ASCII)
            .startsWith("%PDF-"));
  }
}
