package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.LegacyOfficeSamples.Kind;
import dev.isaacwell.kasl.files.ScanResult.Status;
import dev.isaacwell.kasl.files.internal.ClamdScanner;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import dev.isaacwell.kasl.test.ContainerStarts;
import dev.isaacwell.kasl.test.EngineConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * {@link ClamdScanner}를 실제 {@code clamd}에 붙여 본다.
 *
 * <p>
 * 서명을 메모리에 올리는 데 1GB 안팎과 수십 초가 들어 기본 {@code test}에는 넣지 않는다. {@code ./gradlew :kasl-core:clamdTest}로 따로
 * 돌린다({@code clamd} 태그). 운영은 유닉스 소켓으로 붙지만 컨테이너에는 TCP로 붙는다. 프로토콜({@code INSTREAM})은 같다.
 *
 * <p>
 * 이미지는 다이제스트로 고정한다(ClamAV 1.5.5, 2026-12-21의 {@code clamav/clamav-debian:1.5.5}). 이 태그는 서명 DB를 담아 날마다 다시 빌드되므로, 태그만 적으면
 * 내용이 날마다 달라진다. 이 빌드를 고른 것은 Debian의 HIGH 취약점(OpenSSL·zstd·glibc·shadow)을 고친 빌드이기 때문이다. 이미지에 든 서명을 그대로 쓰고 새로 내려받지
 * 않는다(freshclam 끔).
 *
 * <p>
 * 운영 서버와 같은 설정을 환경 변수로 넣는다: {@code AlertEncrypted yes}, {@code AlertExceedsMax yes}, {@code AlertOLE2Macros yes}. 옛 형식
 * 문서의 견본은 테스트가 만든다({@link LegacyOfficeSamples}). 스트림 한도 테스트를 위해 {@code StreamMaxLength}를 1M으로 줄인다.
 */
@Tag("clamd")
class ClamdScannerContainerTest {

    private static final DockerImageName IMAGE = DockerImageName.parse(
            "docker.io/clamav/clamav-debian@sha256:cae7b04f62d66416f2355847b4b300df1d6c18244a15cc6ec1733665eafac9a4");

    private static final int PORT = 3310;

    private static final GenericContainer<?> CLAMD = createContainer();

    private static GenericContainer<?> createContainer() {
        GenericContainer<?> container = new GenericContainer<>(IMAGE).withExposedPorts(PORT)
                .withEnv("CLAMAV_NO_FRESHCLAMD", "true")
                .withEnv("CLAMAV_NO_MILTERD", "true")
                .withEnv("CLAMD_CONF_AlertEncrypted", "yes")
                .withEnv("CLAMD_CONF_AlertExceedsMax", "yes")
                .withEnv("CLAMD_CONF_AlertOLE2Macros", "yes")
                .withEnv("CLAMD_CONF_StreamMaxLength", "1M")
                .waitingFor(Wait.forLogMessage(".*socket found, clamd started.*", 1))
                .withStartupTimeout(Duration.ofMinutes(5));
        ContainerStarts.start(container);
        return container;
    }

    @AfterAll
    static void stopContainer() {
        CLAMD.stop();
    }

    private static ClamdScanner createScanner() {
        return new ClamdScanner(ClamdScanner.Endpoint.tcp(CLAMD.getHost(), CLAMD.getMappedPort(PORT)),
                Duration.ofSeconds(60));
    }

    private static ScanResult scan(byte[] content) {
        return createScanner().scan(new ByteArrayInputStream(content));
    }

    /**
     * 암호를 건 것으로 표시된 ZIP. 항목 하나를 압축 없이 넣은 뒤 머리의 "암호화" 표시(일반 목적 비트 0)를 켠다. 진짜 암호화는 아니지만 검사기는 풀 수 없는 항목으로 본다.
     */
    private static byte[] createEncryptedZip() throws IOException {
        byte[] data = "secret content secret content".getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(data);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            ZipEntry entry = new ZipEntry("secret.txt");
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(data.length);
            entry.setCompressedSize(data.length);
            entry.setCrc(crc.getValue());
            zip.putNextEntry(entry);
            zip.write(data);
            zip.closeEntry();
        }
        byte[] archive = bytes.toByteArray();
        // 지역 머리(PK\3\4)의 표시는 6번째 바이트, 목차 머리(PK\1\2)의 표시는 8번째 바이트에 있다.
        archive[6] |= 1;
        for (int i = 0; i < archive.length - 4; i++) {
            if (archive[i] == 'P' && archive[i + 1] == 'K' && archive[i + 2] == 1 && archive[i + 3] == 2) {
                archive[i + 8] |= 1;
            }
        }
        return archive;
    }

    @Nested
    @DisplayName("scan 테스트")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class ScanTest {

        @Test
        @Order(1)
        @DisplayName("EICAR 테스트 문자열을 탐지하고 탐지 이름을 돌려준다")
        void scan_eicar_returnsInfected() {
            // Given
            byte[] content = EicarOnlyScanner.eicar();

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result).extracting(ScanResult::status, r -> String.valueOf(r.signature())
                    .toLowerCase(Locale.ROOT)
                    .contains("eicar"))
                    .containsExactly(Status.INFECTED, true);
        }

        @Test
        @Order(2)
        @DisplayName("깨끗한 파일은 깨끗함으로 돌려준다")
        void scan_cleanContent_returnsClean() {
            // Given
            byte[] content = "%PDF-1.7\n% clean test document\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @Test
        @Order(3)
        @DisplayName("여러 조각으로 나눠 보내는 크기의 깨끗한 파일도 끝까지 보내고 결과를 받는다")
        void scan_multiChunkContent_returnsClean() {
            // Given
            byte[] content = new byte[300 * 1024];
            Arrays.fill(content, (byte) 'a');

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @Test
        @Order(4)
        @DisplayName("암호가 걸린 압축 파일은 깨끗함이 아니라 검사할 수 없는 파일로 돌려준다 (AlertEncrypted)")
        void scan_encryptedZip_returnsUnscannable() throws IOException {
            // Given
            byte[] content = createEncryptedZip();

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result).extracting(ScanResult::status, ScanResult::signature)
                    .containsExactly(Status.UNSCANNABLE, "Heuristics.Encrypted.Zip");
        }

        @Test
        @Order(5)
        @DisplayName("StreamMaxLength를 넘는 스트림은 깨끗함이 아니라 검사 불가로 돌려준다")
        void scan_streamOverLimit_returnsUnavailable() {
            // Given
            byte[] content = new byte[3 * 1024 * 1024];

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
        }

        @Test
        @Order(6)
        @DisplayName("한도 초과로 끊긴 뒤에도 다음 검사는 정상으로 된다")
        void scan_afterStreamOverLimit_stillWorks() {
            // Given
            scan(new byte[3 * 1024 * 1024]);

            // When
            ScanResult result = scan("clean".getBytes(StandardCharsets.US_ASCII));

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @ParameterizedTest
        @Order(7)
        @EnumSource(Kind.class)
        @DisplayName("VBA 매크로가 든 옛 형식 문서(DOC·XLS·PPT)는 매크로 탐지로 돌려준다 (AlertOLE2Macros)")
        void scan_legacyDocumentWithVbaMacro_returnsMacroSignature(Kind kind) throws IOException {
            // Given
            byte[] content = LegacyOfficeSamples.withVbaMacro(kind);

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result).extracting(ScanResult::status,
                    r -> String.valueOf(r.signature())
                            .startsWith(FileUploads.OLE2_MACRO_SIGNATURE))
                    .containsExactly(Status.INFECTED, true);
        }

        @Test
        @Order(8)
        @DisplayName("ZIP 안에 든 VBA 매크로 문서도 매크로 탐지로 돌려준다(압축 안도 검사한다)")
        void scan_zipWithVbaMacroDocument_returnsMacroSignature() throws IOException {
            // Given
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("회의록.doc"));
                zip.write(LegacyOfficeSamples.withVbaMacro(Kind.DOC));
                zip.closeEntry();
            }

            // When
            ScanResult result = scan(bytes.toByteArray());

            // Then
            assertThat(result).extracting(ScanResult::status,
                    r -> String.valueOf(r.signature())
                            .startsWith(FileUploads.OLE2_MACRO_SIGNATURE))
                    .containsExactly(Status.INFECTED, true);
        }

        @ParameterizedTest
        @Order(9)
        @EnumSource(Kind.class)
        @DisplayName("매크로 없는 옛 형식 문서는 매크로 검사를 켜도 깨끗함으로 돌려준다")
        void scan_legacyDocumentWithoutMacro_returnsClean(Kind kind) throws IOException {
            // Given
            byte[] content = LegacyOfficeSamples.withoutMacro(kind);

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @Test
        @Order(10)
        @DisplayName("암호가 걸린 XLS는 검사할 수 없는 파일로 돌려준다 (AlertEncrypted)")
        void scan_encryptedXls_returnsUnscannable() throws IOException {
            // Given
            byte[] content = LegacyOfficeSamples.encryptedXls();

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result).extracting(ScanResult::status, ScanResult::signature)
                    .containsExactly(Status.UNSCANNABLE, "Heuristics.Encrypted.OLE2");
        }

        @Test
        @Order(11)
        @DisplayName("암호화 표시가 켜진 DOC는 검사할 수 없는 파일로 돌려준다 (AlertEncrypted)")
        void scan_encryptedDoc_returnsUnscannable() throws IOException {
            // Given
            byte[] content = LegacyOfficeSamples.doc(true);

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result).extracting(ScanResult::status, ScanResult::signature)
                    .containsExactly(Status.UNSCANNABLE, "Heuristics.Encrypted.OLE2");
        }

        @Test
        @Order(12)
        @DisplayName("암호화 표시가 꺼진 같은 구조의 DOC는 깨끗함으로 돌려준다(위 테스트의 대조군)")
        void scan_unencryptedDoc_returnsClean() throws IOException {
            // Given
            byte[] content = LegacyOfficeSamples.doc(false);

            // When
            ScanResult result = scan(content);

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @Test
        @Order(100)
        @DisplayName("clamd가 죽으면 검사 불가로 돌려준다(맨 끝에 돈다: 컨테이너 안의 clamd를 끝낸다)")
        void scan_clamdKilled_returnsUnavailable() throws IOException, InterruptedException {
            // Given
            ClamdScanner scanner = new ClamdScanner(
                    ClamdScanner.Endpoint.tcp(CLAMD.getHost(), CLAMD.getMappedPort(PORT)), Duration.ofSeconds(5));
            EngineConnection.dropClosedIdle();
            CLAMD.execInContainer("sh", "-c", "kill -9 $(pidof clamd)");

            // When
            ScanResult result = scanner.scan(new ByteArrayInputStream("clean".getBytes(StandardCharsets.US_ASCII)));

            // Then
            assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
        }
    }
}
