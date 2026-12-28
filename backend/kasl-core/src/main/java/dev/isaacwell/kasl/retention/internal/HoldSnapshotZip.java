package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;

/**
 * 보류 사본의 수사기관 제출용 ZIP.
 *
 * <pre>
 * manifest.json                         보류 번호·근거·근거 번호, 내보낸 시각·관리자·사유, 사본마다의 경로와 파일의 SHA-256
 * snapshots/&lt;사본 id&gt;/fields.json      칸(이름, 메시지 키, 값)
 * snapshots/&lt;사본 id&gt;/files/&lt;id&gt;-&lt;이름&gt;  풀어 낸 원본
 * </pre>
 *
 * 칸 파일의 SHA-256도 목록에 적어 받는 쪽이 대조할 수 있게 한다.
 */
final class HoldSnapshotZip {

    /** 목록의 형식 이름. 바꾸면 수를 올린다. */
    static final String MANIFEST_FORMAT = "hold-snapshot-export/1";

    private HoldSnapshotZip() {
    }

    /**
     * @param export
     *            푼 사본
     * @param reason
     *            내보낸 사유
     * @param exportedBy
     *            내보낸 관리자
     * @param label
     *            메시지 키를 화면 이름으로 바꾼다(칸 이름, 종류 이름)
     * @param typeLabel
     *            대상 종류를 화면 이름으로 바꾼다
     */
    static byte[] write(RetentionHoldOperations.SnapshotExport export, String reason, String exportedBy,
            Function<String, String> label, Function<String, String> typeLabel) {
        RetentionHold hold = export.hold();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        List<Map<String, @Nullable Object>> entries = new ArrayList<>();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (RetentionHoldOperations.ExportedSnapshot exported : export.snapshots()) {
                RetainedSnapshot snapshot = exported.snapshot();
                String base = "snapshots/" + snapshot.id() + "/";
                List<Map<String, String>> fields = new ArrayList<>();
                for (RetainedField field : exported.fields()) {
                    Map<String, String> value = new LinkedHashMap<>();
                    value.put("label", label.apply(field.labelKey()));
                    value.put("labelKey", field.labelKey());
                    value.put("value", field.value());
                    fields.add(value);
                }
                byte[] fieldsJson = Json.write(fields)
                        .getBytes(StandardCharsets.UTF_8);
                put(out, base + "fields.json", fieldsJson);
                List<Map<String, @Nullable Object>> files = new ArrayList<>();
                for (RetentionHoldOperations.ExportedFile file : exported.files()) {
                    String path = base + "files/" + file.file()
                            .id() + "-"
                            + safeName(file.file()
                                    .originalName());
                    put(out, path, file.content());
                    Map<String, @Nullable Object> entry = new LinkedHashMap<>();
                    entry.put("path", path);
                    entry.put("originalName", file.file()
                            .originalName());
                    entry.put("contentType", file.file()
                            .contentType());
                    entry.put("sizeBytes", file.content().length);
                    entry.put("sha256", FileVault.sha256(file.content()));
                    files.add(entry);
                }
                Map<String, @Nullable Object> entry = new LinkedHashMap<>();
                entry.put("snapshotId", snapshot.id());
                entry.put("targetType", snapshot.targetType());
                entry.put("targetTypeLabel", typeLabel.apply(snapshot.targetType()));
                entry.put("targetId", snapshot.targetId());
                entry.put("via", snapshot.via()
                        .name());
                entry.put("memberId", snapshot.memberId());
                entry.put("writtenAt", snapshot.writtenAt() == null
                        ? null
                        : snapshot.writtenAt()
                                .toString());
                entry.put("capturedAt", snapshot.capturedAt()
                        .toString());
                entry.put("restricted", snapshot.restricted());
                entry.put("fieldsPath", base + "fields.json");
                entry.put("fieldsSha256", FileVault.sha256(fieldsJson));
                entry.put("files", files);
                entries.add(entry);
            }
            Map<String, @Nullable Object> manifest = new LinkedHashMap<>();
            manifest.put("format", MANIFEST_FORMAT);
            manifest.put("holdId", hold.id());
            manifest.put("basis", hold.basis()
                    .name());
            manifest.put("basisLabel", label.apply(hold.basis()
                    .labelKey()));
            manifest.put("reference", hold.reference());
            manifest.put("targetType", hold.targetType());
            manifest.put("targetId", hold.targetId());
            manifest.put("heldAt", hold.createdAt()
                    .toString());
            manifest.put("exportedAt", export.exportedAt()
                    .toString());
            manifest.put("exportedBy", exportedBy);
            manifest.put("reason", reason.strip());
            manifest.put("snapshots", entries);
            put(out, "manifest.json", Json.write(manifest)
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void put(ZipOutputStream out, String path, byte[] content) throws IOException {
        out.putNextEntry(new ZipEntry(path));
        out.write(content);
        out.closeEntry();
    }

    /** ZIP 안의 파일 이름: 경로 구분자와 제어 문자를 뺀다. */
    static String safeName(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_")
                .strip();
        if (cleaned.isEmpty() || cleaned.startsWith(".")) {
            cleaned = "file" + cleaned;
        }
        return cleaned.length() > 120 ? cleaned.substring(cleaned.length() - 120) : cleaned;
    }
}
