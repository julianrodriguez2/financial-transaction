package com.reconforge.audit.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class AuditMetadataSanitizer {

  private static final String REDACTED = "[REDACTED]";
  private static final int MAX_FIELDS = 20;
  private static final int MAX_VALUE_LENGTH = 256;
  private static final Set<String> SENSITIVE_KEY_PARTS =
      Set.of(
          "password",
          "token",
          "secret",
          "authorization",
          "cookie",
          "email",
          "amount",
          "description",
          "content",
          "csv");

  private final ObjectMapper objectMapper;

  public AuditMetadataSanitizer(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public JsonNode sanitize(Map<String, ?> metadata) {
    ObjectNode sanitized = objectMapper.createObjectNode();
    metadata.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .limit(MAX_FIELDS)
        .forEach(
            entry ->
                sanitized.set(
                    safeKey(entry.getKey()), sanitizeValue(entry.getKey(), entry.getValue())));
    return sanitized;
  }

  private JsonNode sanitizeValue(String key, Object value) {
    if (isSensitive(key)) {
      return objectMapper.getNodeFactory().textNode(REDACTED);
    }
    if (value instanceof Map<?, ?> nestedMap) {
      ObjectNode nested = objectMapper.createObjectNode();
      nestedMap.entrySet().stream()
          .limit(MAX_FIELDS)
          .forEach(
              entry -> {
                String nestedKey = safeKey(String.valueOf(entry.getKey()));
                nested.set(nestedKey, sanitizeValue(nestedKey, entry.getValue()));
              });
      return nested;
    }
    if (value instanceof Collection<?> collection) {
      ArrayNode values = objectMapper.createArrayNode();
      collection.stream().limit(MAX_FIELDS).forEach(item -> values.add(sanitizeValue(key, item)));
      return values;
    }
    if (value instanceof Boolean || value instanceof Number) {
      return objectMapper.valueToTree(value);
    }
    return objectMapper
        .getNodeFactory()
        .textNode(value == null ? "" : truncate(String.valueOf(value), MAX_VALUE_LENGTH));
  }

  private boolean isSensitive(String key) {
    String normalizedKey = key.toLowerCase(Locale.ROOT);
    return SENSITIVE_KEY_PARTS.stream().anyMatch(normalizedKey::contains);
  }

  private String safeKey(String key) {
    return truncate(key.replaceAll("[^A-Za-z0-9_.-]", "_"), 64);
  }

  private String truncate(String value, int maximumLength) {
    return value.length() <= maximumLength ? value : value.substring(0, maximumLength);
  }
}
