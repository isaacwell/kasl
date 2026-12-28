package dev.isaacwell.kasl.repotools.checkdeploy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * ⑧ 작업 결과 파일({@code status/<작업>.json})을 형식 정의(JSON 스키마 2020-12, format 검사 포함)와 그 규칙을 직접 적은 Java 검사로 함께 본다. 스키마 검증기가 규칙을
 * 놓쳐도 잡기 위해서다. 정의가 바뀌면 {@link #rules}도 함께 고친다.
 */
final class JobStatusRules {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .build();

    /** 검사 결과: 찍을 줄들과 잘못된 파일 수. */
    record Result(List<String> lines, int bad) {
    }

    private JobStatusRules() {
    }

    static Result check(Path schemaFile, Path statusDir) {
        JsonNode schemaNode = readJson(schemaFile);
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(read(schemaFile), InputFormat.JSON);
        List<String> lines = new ArrayList<>();
        int bad = 0;
        for (Path path : jsonFiles(statusDir)) {
            JsonNode document = readJson(path);
            List<String> errors = new ArrayList<>(rules(schemaNode, document));
            for (Error error : schema.validate(document, context -> context
                    .executionConfig(config -> config.formatAssertionsEnabled(true)))) {
                errors.add(error.toString());
            }
            String stem = path.getFileName()
                    .toString()
                    .replaceFirst("\\.json$", "");
            if (!stem.equals(text(document.get("job")))) {
                errors.add("job이 파일 이름과 다릅니다");
            }
            lines.add(path.getFileName() + ": " + text(document.get("result"))
                    + (errors.isEmpty() ? "" : "  오류: " + Texts.quotedList(errors)));
            if (!errors.isEmpty()) {
                bad++;
            }
        }
        lines.add("검증 방법: jsonschema + 규칙 검사");
        return new Result(lines, bad);
    }

    /** 형식 정의의 규칙을 직접 적은 검사. */
    static List<String> rules(JsonNode schema, JsonNode document) {
        JsonNode properties = schema.get("properties");
        List<String> errors = new ArrayList<>();
        for (JsonNode key : schema.get("required")) {
            if (!document.has(key.asString())) {
                errors.add("없는 항목: " + key.asString());
            }
        }
        for (Iterator<Map.Entry<String, JsonNode>> it = document.properties()
                .iterator(); it.hasNext();) {
            String key = it.next()
                    .getKey();
            if (!properties.has(key)) {
                errors.add("정의에 없는 항목: " + key);
            }
        }
        JsonNode version = document.get("schema");
        if (version == null || !version.isNumber() || version.asDouble() != properties.get("schema")
                .get("const")
                .asDouble()) {
            errors.add("schema");
        }
        String jobPattern = properties.get("job")
                .get("pattern")
                .asString()
                .replaceAll("^[\\^$]+|[\\^$]+$", "");
        JsonNode job = document.get("job");
        if (!Pattern.compile(jobPattern)
                .matcher(job == null ? "" : text(job))
                .matches()) {
            errors.add("job");
        }
        JsonNode result = document.get("result");
        boolean known = false;
        for (JsonNode value : properties.get("result")
                .get("enum")) {
            if (result != null && result.isString() && value.asString()
                    .equals(result.asString())) {
                known = true;
            }
        }
        if (!known) {
            errors.add("result");
        }
        for (String key : List.of("started_at", "finished_at", "next_expected_by")) {
            JsonNode value = document.get(key);
            if (value != null && !value.isNull() && !isIsoTime(value)) {
                errors.add(key);
            }
        }
        boolean running = result != null && result.isString() && result.asString()
                .equals("running");
        JsonNode finished = document.get("finished_at");
        if (!running && (finished == null || !finished.isString())) {
            errors.add("running이 아니면 finished_at이 있어야 합니다");
        }
        JsonNode message = document.get("message");
        String messageText = message == null || message.isNull() ? "" : text(message);
        if (messageText.codePointCount(0, messageText.length()) > properties.get("message")
                .get("maxLength")
                .asInt()) {
            errors.add("message");
        }
        JsonNode details = document.get("details");
        if (details != null && !details.isNull() && !details.isObject()) {
            errors.add("details");
        }
        return errors;
    }

    /** ISO 8601 날짜나 시각인가(시간대 {@code Z} 포함). */
    private static boolean isIsoTime(JsonNode value) {
        if (!value.isString()) {
            return false;
        }
        String text = value.asString()
                .replace("Z", "+00:00");
        try {
            DateTimeFormatter.ISO_DATE_TIME.parse(text);
            return true;
        } catch (DateTimeParseException e) {
            try {
                LocalDate.parse(text);
                return true;
            } catch (DateTimeParseException ignored) {
                return false;
            }
        }
    }

    /** 오류 줄에 보일 글. */
    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return "None";
        }
        return node.isString() ? node.asString() : node.toString();
    }

    private static List<Path> jsonFiles(Path directory) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(path -> path.getFileName()
                    .toString()
                    .endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonNode readJson(Path path) {
        return MAPPER.readTree(read(path));
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
