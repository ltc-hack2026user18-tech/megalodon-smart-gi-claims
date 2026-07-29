package com.smartgiclaims.document.pdf;

import com.smartgiclaims.application.document.PolicyDocument;
import com.smartgiclaims.application.document.PolicyDocumentContent;
import com.smartgiclaims.application.port.document.PolicyDocumentGenerator;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

public final class PdfBoxPolicyDocumentGenerator implements PolicyDocumentGenerator {
  // Brand palette mirrors phase2/apps/web/src/styles/tokens.css so the certificate
  // matches the web app instead of looking like an unstyled data dump.
  private static final Color COLOR_BRAND_DEEP = new Color(2, 71, 49);
  private static final Color COLOR_BRAND_PRIMARY = new Color(0, 106, 77);
  private static final Color COLOR_BRAND_SOFT = new Color(199, 255, 198);
  private static final Color COLOR_TEXT = Color.BLACK;
  private static final Color COLOR_TEXT_MUTED = new Color(89, 89, 89);
  private static final Color COLOR_BORDER_SUBTLE = new Color(201, 201, 201);
  private static final Color COLOR_WARNING = new Color(166, 75, 0);
  private static final Color COLOR_WARNING_SURFACE = new Color(255, 247, 232);
  private static final Color COLOR_WHITE = Color.WHITE;

  private static final float PAGE_WIDTH = 612f;
  private static final float PAGE_HEIGHT = 792f;
  private static final float MARGIN = 48f;
  private static final float HEADER_HEIGHT = 96f;
  private static final float FOOTER_TOP = 96f;
  private static final String SUPPORT_CONTACT =
      "Support: support@weatherincomeshield.example (synthetic demo contact)";
  // Mirrors formatDate() in phase2/apps/web/src/content/format.ts: "28 Jul 2026".
  private static final DateTimeFormatter DATE_FORMATTER =
      DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
          .withZone(ZoneId.of("Asia/Kolkata"));

  @Override
  public PolicyDocument generate(PolicyDocumentContent content) {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      document.setDocumentId(
          content.policyId().value().getMostSignificantBits()
              ^ content.policyId().value().getLeastSignificantBits());
      configureMetadata(document, content);
      PDPage page = new PDPage();
      document.addPage(page);
      try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
        renderDocument(stream, content);
      }
      document.save(output);
      byte[] bytes = output.toByteArray();
      return new PolicyDocument(
          content.policyId(), bytes, sha256(bytes), content.coverWindow().startsAt());
    } catch (IOException exception) {
      throw new IllegalStateException("policy PDF generation failed", exception);
    }
  }

  private static void configureMetadata(PDDocument document, PolicyDocumentContent content) {
    PDDocumentInformation information = new PDDocumentInformation();
    information.setTitle("Weather Income Shield - " + content.policyId().value());
    information.setAuthor(content.issuer().value());
    information.setSubject("Synthetic non-production policy certificate");
    GregorianCalendar generatedAt =
        GregorianCalendar.from(content.coverWindow().startsAt().atZone(ZoneOffset.UTC));
    generatedAt.setTimeZone(TimeZone.getTimeZone("UTC"));
    information.setCreationDate(generatedAt);
    information.setModificationDate(generatedAt);
    document.setDocumentInformation(information);
  }

  private static void renderDocument(PDPageContentStream stream, PolicyDocumentContent content)
      throws IOException {
    drawHeaderBand(stream);

    float x = MARGIN;
    float y = PAGE_HEIGHT - HEADER_HEIGHT - 32;

    y = drawSectionHeading(stream, x, y, "Policy details");
    y = drawFieldRow(stream, x, y, "Policy ID", content.policyId().value().toString(), false);
    y = drawFieldRow(stream, x, y, "Issuer", content.issuer().value(), false);
    y = drawFieldRow(stream, x, y, "Policyholder reference", content.policyholder().value(), false);
    y =
        drawFieldRow(
            stream,
            x,
            y,
            "Product",
            content.productDisplayName() + " (" + content.productVersion() + ")",
            false);
    y = drawFieldRow(stream, x, y, "Rule version", content.ruleVersion(), false);
    y =
        drawFieldRow(
            stream, x, y, "Location bucket", locationLabel(content.locationBucket()), false);
    y =
        drawFieldRow(
            stream,
            x,
            y,
            "Cover starts",
            DATE_FORMATTER.format(content.coverWindow().startsAt()),
            false);
    y =
        drawFieldRow(
            stream,
            x,
            y,
            "Cover ends",
            DATE_FORMATTER.format(content.coverWindow().endsAt()),
            false);
    y =
        drawFieldRow(
            stream,
            x,
            y,
            "Trigger",
            content.triggerType() + " " + content.triggerThreshold() + " " + content.triggerUnit(),
            false);
    y = drawFieldRow(stream, x, y, "Benefit", formatRupees(content.benefit().minorUnits()), true);

    y -= 8;
    drawCallout(stream, x, y, "Basis risk", content.basisRiskNotice());

    drawFooter(stream);
  }

  // Mirrors locationLabel() in phase2/apps/web/src/content/format.ts:
  // "location:blr-zone-1" -> "Bengaluru - central". Buckets stay coarse for privacy, so the label
  // names the area without revealing a precise place. Mirrors locationLabel() in
  // phase2/apps/web/src/content/format.ts.
  private static final Map<String, String> LOCATION_NAMES =
      Map.of(
          "blr-zone-1", "Bengaluru - central",
          "blr-zone-100", "Bengaluru - outer",
          "coastal-high", "Coastal belt - high rainfall");

  private static final Map<String, String> LOCATION_WORDS =
      Map.of("blr", "Bengaluru", "mh", "Maharashtra", "ka", "Karnataka", "tn", "Tamil Nadu");

  private static String locationLabel(String locationBucket) {
    String stripped = locationBucket.replaceFirst("^location:", "");
    String named = LOCATION_NAMES.get(stripped.toLowerCase(Locale.ROOT));
    if (named != null) {
      return named;
    }
    StringBuilder label = new StringBuilder();
    for (String part : stripped.split("-")) {
      if (part.isEmpty()) {
        continue;
      }
      if (label.length() > 0) {
        label.append(' ');
      }
      String expanded = LOCATION_WORDS.get(part.toLowerCase(Locale.ROOT));
      if (expanded != null) {
        label.append(expanded);
      } else {
        label.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
      }
    }
    return label.toString();
  }

  private static void drawHeaderBand(PDPageContentStream stream) throws IOException {
    stream.setNonStrokingColor(COLOR_BRAND_DEEP);
    stream.addRect(0, PAGE_HEIGHT - HEADER_HEIGHT, PAGE_WIDTH, HEADER_HEIGHT);
    stream.fill();

    stream.setNonStrokingColor(COLOR_BRAND_PRIMARY);
    stream.addRect(0, PAGE_HEIGHT - HEADER_HEIGHT, PAGE_WIDTH, HEADER_HEIGHT - 6);
    stream.fill();

    drawShieldMark(stream, MARGIN, PAGE_HEIGHT - HEADER_HEIGHT + 28);

    drawText(
        stream,
        PDType1Font.HELVETICA_BOLD,
        20,
        COLOR_WHITE,
        MARGIN + 44,
        PAGE_HEIGHT - 44,
        "Weather Income Shield");
    drawText(
        stream,
        PDType1Font.HELVETICA,
        10,
        COLOR_BRAND_SOFT,
        MARGIN + 44,
        PAGE_HEIGHT - 60,
        "Policy certificate - synthetic, non-production");

    String meta = "Smart GI Claims - Phase 2 prototype";
    float metaWidth = PDType1Font.HELVETICA.getStringWidth(meta) / 1000f * 9f;
    drawText(
        stream,
        PDType1Font.HELVETICA,
        9,
        COLOR_BRAND_SOFT,
        PAGE_WIDTH - MARGIN - metaWidth,
        PAGE_HEIGHT - 30,
        meta);
  }

  private static void drawShieldMark(PDPageContentStream stream, float x, float yBottom)
      throws IOException {
    float w = 28f;
    float h = 32f;
    stream.setNonStrokingColor(COLOR_BRAND_SOFT);
    stream.moveTo(x, yBottom + h);
    stream.lineTo(x + w, yBottom + h);
    stream.lineTo(x + w, yBottom + h * 0.55f);
    stream.lineTo(x + w / 2f, yBottom);
    stream.lineTo(x, yBottom + h * 0.55f);
    stream.closePath();
    stream.fill();

    stream.setStrokingColor(COLOR_WHITE);
    stream.setLineWidth(1.4f);
    stream.moveTo(x + w * 0.26f, yBottom + h * 0.52f);
    stream.lineTo(x + w * 0.44f, yBottom + h * 0.32f);
    stream.lineTo(x + w * 0.76f, yBottom + h * 0.68f);
    stream.stroke();
  }

  private static float drawSectionHeading(PDPageContentStream stream, float x, float y, String text)
      throws IOException {
    stream.setNonStrokingColor(COLOR_BRAND_PRIMARY);
    stream.addRect(x, y - 4, 4, 16);
    stream.fill();
    drawText(stream, PDType1Font.HELVETICA_BOLD, 12, COLOR_TEXT, x + 12, y, text);
    return y - 26;
  }

  private static float drawFieldRow(
      PDPageContentStream stream, float x, float y, String label, String value, boolean highlight)
      throws IOException {
    float rowHeight = 34f;
    float width = PAGE_WIDTH - 2 * MARGIN;
    if (highlight) {
      stream.setNonStrokingColor(COLOR_BRAND_SOFT);
      stream.addRect(x - 8, y - rowHeight + 12, width + 16, rowHeight);
      stream.fill();
    }
    drawText(
        stream,
        PDType1Font.HELVETICA_BOLD,
        7.5f,
        COLOR_TEXT_MUTED,
        x,
        y,
        label.toUpperCase(Locale.ROOT));
    drawText(stream, PDType1Font.HELVETICA_BOLD, 12, COLOR_TEXT, x, y - 16, value);
    stream.setStrokingColor(COLOR_BORDER_SUBTLE);
    stream.setLineWidth(0.75f);
    stream.moveTo(x - 8, y - rowHeight + 10);
    stream.lineTo(x - 8 + width + 16, y - rowHeight + 10);
    stream.stroke();
    return y - rowHeight - 6;
  }

  private static float drawCallout(
      PDPageContentStream stream, float x, float y, String title, String body) throws IOException {
    float width = PAGE_WIDTH - 2 * MARGIN;
    List<String> wrapped = wrap(body, PDType1Font.HELVETICA, 9.5f, width - 24);
    float height = 30 + wrapped.size() * 13;

    stream.setNonStrokingColor(COLOR_WARNING_SURFACE);
    stream.addRect(x, y - height, width, height);
    stream.fill();

    stream.setNonStrokingColor(COLOR_WARNING);
    stream.addRect(x, y - height, 4, height);
    stream.fill();

    drawText(
        stream,
        PDType1Font.HELVETICA_BOLD,
        10,
        COLOR_WARNING,
        x + 16,
        y - 16,
        title.toUpperCase(Locale.ROOT));

    float lineY = y - 32;
    for (String line : wrapped) {
      drawText(stream, PDType1Font.HELVETICA, 9.5f, COLOR_TEXT, x + 16, lineY, line);
      lineY -= 13;
    }
    return y - height - 12;
  }

  private static void drawFooter(PDPageContentStream stream) throws IOException {
    stream.setStrokingColor(COLOR_BORDER_SUBTLE);
    stream.setLineWidth(1f);
    stream.moveTo(MARGIN, FOOTER_TOP);
    stream.lineTo(PAGE_WIDTH - MARGIN, FOOTER_TOP);
    stream.stroke();

    drawText(
        stream,
        PDType1Font.HELVETICA,
        8,
        COLOR_TEXT_MUTED,
        MARGIN,
        FOOTER_TOP - 18,
        "Synthetic hackathon prototype using demo data only. A licensed insurer remains");
    drawText(
        stream,
        PDType1Font.HELVETICA,
        8,
        COLOR_TEXT_MUTED,
        MARGIN,
        FOOTER_TOP - 30,
        "responsible for regulated cover, claims, and payouts.");
    drawText(
        stream,
        PDType1Font.HELVETICA,
        8,
        COLOR_TEXT_MUTED,
        MARGIN,
        FOOTER_TOP - 46,
        "The ledger governs claim state; this PDF is stored off-ledger.");
    drawText(
        stream,
        PDType1Font.HELVETICA_BOLD,
        8,
        COLOR_BRAND_PRIMARY,
        MARGIN,
        FOOTER_TOP - 62,
        SUPPORT_CONTACT);
    drawText(
        stream,
        PDType1Font.HELVETICA,
        8,
        COLOR_TEXT_MUTED,
        MARGIN,
        FOOTER_TOP - 78,
        "Smart GI Claims - Phase 2 prototype");
  }

  private static void drawText(
      PDPageContentStream stream,
      PDType1Font font,
      float size,
      Color color,
      float x,
      float y,
      String text)
      throws IOException {
    stream.setNonStrokingColor(color);
    stream.beginText();
    stream.setFont(font, size);
    stream.newLineAtOffset(x, y);
    stream.showText(text);
    stream.endText();
  }

  private static List<String> wrap(String text, PDType1Font font, float fontSize, float maxWidth)
      throws IOException {
    List<String> lines = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    for (String word : text.split(" ")) {
      String candidate = current.isEmpty() ? word : current + " " + word;
      float width = font.getStringWidth(candidate) / 1000f * fontSize;
      if (width > maxWidth && !current.isEmpty()) {
        lines.add(current.toString());
        current = new StringBuilder(word);
      } else {
        current = new StringBuilder(candidate);
      }
    }
    if (!current.isEmpty()) {
      lines.add(current.toString());
    }
    return lines;
  }

  private static String formatRupees(long minorUnits) {
    long rupees = minorUnits / 100;
    long paise = minorUnits % 100;
    String digits = Long.toString(rupees);
    StringBuilder grouped = new StringBuilder();
    int count = 0;
    for (int i = digits.length() - 1; i >= 0; i--) {
      grouped.append(digits.charAt(i));
      count++;
      if (count % 3 == 0 && i != 0) {
        grouped.append(',');
      }
    }
    grouped.reverse();
    return paise == 0
        ? "INR " + grouped
        : "INR " + grouped + "." + String.format(Locale.ROOT, "%02d", paise);
  }

  private static String sha256(byte[] value) {
    try {
      return "sha256:"
          + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }
}
