package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.core.internal.Json;
import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 봉인한 감사 기록을 서버 폴더에 파일로 내보낸다 ({@code docs/environment/roles/audit-upload.md}).
 *
 * <p>
 * 앱은 파일로 쓰기만 하고, 서버 밖(R2 감사 버킷, 3년 잠금 뒤 삭제)으로 올리는 것은 서버 작업이 한다. 앱에는 R2 자격 증명이 없다.
 *
 * <p>
 * 봉인 하나마다 파일 두 개를 쓴다.
 *
 * <ul>
 * <li>{@code audit-<순번 10자리>-<봉인 값 앞 16자>.jsonl}: 그 봉인 범위의 기록. 한 줄에 한 행(JSON).
 * <li>{@code audit-<순번 10자리>-<봉인 값 앞 16자>.manifest.json}: 목록 파일. 봉인 순번, id 범위, 행 수, 봉인 값, 기록 파일의 SHA-256.
 * </ul>
 *
 * <p>
 * 기록 파일의 해시는 봉인 값과 같지 않다(봉인 값은 DB 함수의 직렬화로 계산한다). 목록 파일에 두 값을 함께 적는다.
 *
 * <p>
 * 임시 파일에 쓰고 디스크에 내린 뒤 이름을 바꾸므로 반쯤 쓴 파일이 올라가지 않는다. 기록 파일을 먼저, 목록 파일을 나중에 쓴다. 목록 파일이 있으면 그 봉인은 내보낸 것이다. 이미 내보낸 봉인은 다시 쓰지
 * 않는다.
 *
 * <p>
 * 파일 이름에 봉인 값을 넣는 이유: DB를 복원하면 봉인 순번이 과거로 돌아가 같은 순번에 다른 내용의 봉인이 생길 수 있다. 그때도 이름이 달라야, 이미 올라가 잠긴 파일과 겹치지 않는다.
 */
public class AuditExporter {

    /** 목록 파일의 형식 버전. */
    public static final int MANIFEST_SCHEMA = 1;

    private static final Logger log = LoggerFactory.getLogger(AuditExporter.class);

    private final AuditExportRepository repository;

    private final AuditSeals seals;

    private final Clock clock;

    private final String siteCode;

    private final @Nullable Path exportDir;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param seals
     *            봉인 조회
     * @param clock
     *            내보낸 시각의 출처
     * @param siteCode
     *            사이트 코드. 목록 파일에 적어 다른 사이트의 파일과 섞이지 않게 한다
     * @param exportDir
     *            내보낼 폴더({@code kasl.audit.export-dir}). {@code null}이면 내보내지 않는다(개발 환경)
     */
    public AuditExporter(JdbcClient jdbcClient, AuditSeals seals, Clock clock, String siteCode,
            @Nullable Path exportDir) {
        this.repository = new AuditExportRepository(jdbcClient);
        this.seals = seals;
        this.clock = clock;
        this.siteCode = siteCode;
        this.exportDir = exportDir;
    }

    /**
     * 아직 내보내지 않은 봉인을 순번 순서로 모두 내보낸다. 파기한 봉인은 건너뛴다. 봉인마다 내보내기 전에 봉인 값을 다시 계산해 보고({@code verify_seal}), 맞지 않는 봉인은 내보내지
     * 않는다. 나머지 봉인은 내보낸다.
     *
     * @return 이번에 쓴 목록 파일. 내보낼 폴더가 설정되지 않았으면 빈 목록
     * @throws AuditSealMismatchException
     *             값이 맞지 않아 내보내지 않은 봉인이 있을 때(다른 봉인을 모두 처리한 뒤에 던진다)
     * @throws IllegalStateException
     *             봉인 범위의 행 수가 봉인할 때와 다를 때(검증과 쓰기 사이에 바뀌었다). 그 봉인부터는 내보내지 않는다
     * @throws UncheckedIOException
     *             파일을 쓸 수 없을 때
     */
    public List<Path> exportPending() {
        Path dir = exportDir;
        if (dir == null) {
            log.debug("kasl.audit.export-dir이 없어 감사 로그를 내보내지 않습니다");
            return List.of();
        }
        List<Path> written = new ArrayList<>();
        List<Long> mismatched = new ArrayList<>();
        List<Long> newlyMismatched = new ArrayList<>();
        for (AuditSeal seal : seals.findAll()) {
            if (seal.purgedAt() != null) {
                continue;
            }
            Path manifest = dir.resolve(baseName(seal) + ".manifest.json");
            if (Files.exists(manifest)) {
                continue;
            }
            // 내보내기 전에 봉인 값을 다시 계산해 본다. 행 수만 보면 내용이 고쳐진 기록이 "봉인된 기록"으로 올라간다
            if (seals.verify(seal.seq()) != SealVerification.OK) {
                mismatched.add(seal.seq());
                if (markMismatch(dir, seal)) {
                    newlyMismatched.add(seal.seq());
                }
                log.error("감사 로그 봉인 {}의 값이 지금의 기록과 맞지 않아 내보내지 않습니다", seal.seq());
                continue;
            }
            export(dir, seal, manifest);
            written.add(manifest);
        }
        if (!mismatched.isEmpty()) {
            throw new AuditSealMismatchException(mismatched, newlyMismatched);
        }
        return written;
    }

    /**
     * 값이 맞지 않는 봉인을 처음 봤을 때 표시 파일({@code <이름>.mismatch})을 남긴다. 같은 봉인으로 날마다 알림을 보내지 않기 위해서다. 올리는 작업은 이 파일을 올리지 않는다.
     *
     * @return 이번에 처음 봤으면 참
     */
    private boolean markMismatch(Path dir, AuditSeal seal) {
        Path marker = dir.resolve(baseName(seal) + ".mismatch");
        try {
            Files.writeString(marker, clock.instant() + "\n", StandardOpenOption.CREATE_NEW);
            return true;
        } catch (FileAlreadyExistsException e) {
            return false;
        } catch (IOException e) {
            throw new UncheckedIOException("감사 로그 봉인 불일치 표시를 쓸 수 없습니다: 봉인 " + seal.seq(), e);
        }
    }

    /**
     * 봉인의 파일 이름(확장자 앞부분).
     */
    public static String baseName(AuditSeal seal) {
        return String.format(Locale.ROOT, "audit-%010d-%s", seal.seq(), seal.hash()
                .substring(0, 16));
    }

    private void export(Path dir, AuditSeal seal, Path manifest) {
        String dataName = baseName(seal) + ".jsonl";
        Path data = dir.resolve(dataName);
        try {
            Path dataTemp = Files.createTempFile(dir, dataName, ".tmp");
            DataFile result;
            try {
                result = writeRows(dataTemp, seal);
                if (result.rows() != seal.rowCount()) {
                    throw new IllegalStateException("봉인 " + seal.seq() + "의 행 수가 봉인할 때와 다릅니다: 봉인 " + seal.rowCount()
                            + ", 지금 " + result.rows());
                }
                Files.move(dataTemp, data, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(dataTemp);
            }

            Map<String, Object> content = new LinkedHashMap<>();
            content.put("schema", MANIFEST_SCHEMA);
            content.put("site", siteCode);
            content.put("seal_seq", seal.seq());
            content.put("from_id", seal.fromId());
            content.put("to_id", seal.toId());
            content.put("row_count", seal.rowCount());
            content.put("seal_hash", seal.hash());
            content.put("seal_format_version", seal.formatVersion());
            content.put("sealed_at", seal.sealedAt()
                    .toString());
            content.put("file", dataName);
            content.put("file_sha256", result.sha256());
            content.put("file_bytes", result.bytes());
            content.put("exported_at", clock.instant()
                    .toString());
            Path manifestTemp = Files.createTempFile(dir, manifest.getFileName()
                    .toString(), ".tmp");
            try {
                try (FileOutputStream output = new FileOutputStream(manifestTemp.toFile())) {
                    output.write((Json.write(content) + "\n").getBytes(StandardCharsets.UTF_8));
                    output.getFD()
                            .sync();
                }
                Files.move(manifestTemp, manifest, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(manifestTemp);
            }
            log.info("감사 로그 내보내기: 봉인 {} ({}행)", seal.seq(), result.rows());
        } catch (IOException e) {
            throw new UncheckedIOException("감사 로그를 내보낼 수 없습니다: 봉인 " + seal.seq(), e);
        }
    }

    private DataFile writeRows(Path file, AuditSeal seal) throws IOException {
        MessageDigest digest = sha256();
        long[] rows = {0};
        try (FileOutputStream output = new FileOutputStream(file.toFile());
                DigestOutputStream digestOutput = new DigestOutputStream(output, digest);
                BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(digestOutput, StandardCharsets.UTF_8))) {
            repository.forEachRow(seal.fromId(), seal.toId(), line -> {
                try {
                    writer.write(Json.write(line));
                    writer.write('\n');
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                rows[0]++;
            });
            writer.flush();
            output.getFD()
                    .sync();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return new DataFile(rows[0], HexFormat.of()
                .formatHex(digest.digest()), Files.size(file));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private record DataFile(long rows, String sha256, long bytes) {
    }
}
