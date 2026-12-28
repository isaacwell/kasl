package dev.isaacwell.kasl.files.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import jakarta.servlet.ServletContext;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;

/**
 * 받은 멀티파트 파트의 읽기와 판별: 컨테이너가 받아 둔 파트 파일을 읽지 못하면 같은 폴더의 확인 파일로 서버 백신이 막은 것인지 판별한다.
 */
class ReceivedPartTest {

    private static final byte[] CONTENT = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);

    @TempDir
    private Path partDirectory;

    /** 받아 둔 파트 파일을 서버 백신이 지운 파트(Tomcat은 파트 파일을 열 때 NoSuchFileException을 던진다). */
    private static MockMultipartFile createRemovedPart() {
        return new MockMultipartFile("file", "안내문.pdf", "application/pdf", CONTENT) {

            @Override
            public InputStream getInputStream() throws IOException {
                throw new NoSuchFileException("upload_0001.tmp");
            }
        };
    }

    /** 컨테이너가 알린 크기보다 적게 읽히는 파트(서버 백신이 잘라 냄). */
    private static MockMultipartFile createTruncatedPart() {
        return new MockMultipartFile("file", "안내문.pdf", "application/pdf", CONTENT) {

            @Override
            public long getSize() {
                return CONTENT.length + 10L;
            }
        };
    }

    private static long copy(ReceivedPart part) throws IOException {
        return part.copy(new ByteArrayOutputStream()::write, 1024, Reason.TOO_LARGE);
    }

    @Nested
    @DisplayName("copy 테스트")
    class CopyTest {

        @Test
        @DisplayName("파트를 열지 못하면 원본 읽기 실패로 던진다")
        void copy_partRemoved_throwsSourceReadFailure() {
            // Given
            ReceivedPart part = ReceivedPart.of(createRemovedPart(), () -> partDirectory);

            // When & Then
            assertThatThrownBy(() -> copy(part)).isInstanceOf(ReceivedPart.SourceReadException.class);
        }

        @Test
        @DisplayName("읽은 크기가 컨테이너가 알린 크기와 다르면 원본 읽기 실패로 던진다")
        void copy_sizeMismatch_throwsSourceReadFailure() {
            // Given
            ReceivedPart part = ReceivedPart.of(createTruncatedPart(), () -> partDirectory);

            // When & Then
            assertThatThrownBy(() -> copy(part)).isInstanceOf(ReceivedPart.SourceReadException.class);
        }

        @Test
        @DisplayName("한도를 넘으면 그 거부 이유로 던진다")
        void copy_overLimit_rejects() {
            // Given
            ReceivedPart part = ReceivedPart.of(new MockMultipartFile("file", CONTENT), () -> partDirectory);

            // When & Then
            assertThatThrownBy(() -> part.copy(new ByteArrayOutputStream()::write, 4, Reason.TOO_LARGE))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.TOO_LARGE));
        }

        @Test
        @DisplayName("정상 파트는 끝까지 읽는다")
        void copy_part_readsAll() throws IOException {
            // Given
            ReceivedPart part = ReceivedPart.of(new MockMultipartFile("file", CONTENT), () -> partDirectory);

            // When
            long read = copy(part);

            // Then
            assertThat(read).isEqualTo(CONTENT.length);
        }
    }

    @Nested
    @DisplayName("diagnoseReadFailure 테스트")
    class DiagnoseReadFailureTest {

        @Test
        @DisplayName("파트 폴더에 확인 파일을 쓸 수 있으면 받은 파일을 서버 백신이 막은 것으로 본다")
        void diagnoseReadFailure_probeWorks_isReceivedUnreadable() {
            // Given
            ReceivedPart part = ReceivedPart.of(createRemovedPart(), () -> partDirectory);

            // When
            UploadSpool.Diagnosis diagnosis = part.diagnoseReadFailure();

            // Then
            assertThat(diagnosis.cause()).isEqualTo("received-unreadable");
        }

        @Test
        @DisplayName("파트 폴더에 확인 파일을 쓸 수 없으면 저장소의 문제로 본다(500 failed)")
        void diagnoseReadFailure_probeFails_isStorageFault() {
            // Given
            Path missing = partDirectory.resolve("없는 폴더");
            ReceivedPart part = ReceivedPart.of(createRemovedPart(), () -> missing);

            // When
            UploadSpool.Diagnosis diagnosis = part.diagnoseReadFailure();

            // Then
            assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.STORAGE_FAULT);
        }

        @Test
        @DisplayName("파트 폴더를 모르면 저장소의 문제로 본다")
        void diagnoseReadFailure_unknownDirectory_isStorageFault() {
            // Given
            ReceivedPart part = ReceivedPart.of(createRemovedPart(), () -> null);

            // When
            UploadSpool.Diagnosis diagnosis = part.diagnoseReadFailure();

            // Then
            assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.STORAGE_FAULT);
        }

        @Test
        @DisplayName("멀티파트가 아닌 스트림의 읽기 실패는 판별하지 않는다")
        void diagnoseReadFailure_stream_isNone() {
            // Given
            ReceivedPart part = ReceivedPart.of(InputStream.nullInputStream());

            // When
            UploadSpool.Diagnosis diagnosis = part.diagnoseReadFailure();

            // Then
            assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.NONE);
        }

        @Test
        @DisplayName("판별이 쓴 확인 파일은 남지 않는다")
        void diagnoseReadFailure_probe_isDeleted() throws IOException {
            // Given
            ReceivedPart part = ReceivedPart.of(createRemovedPart(), () -> partDirectory);

            // When
            part.diagnoseReadFailure();

            // Then
            try (Stream<Path> entries = Files.list(partDirectory)) {
                assertThat(entries.toList()).isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("partDirectory 테스트")
    class PartDirectoryTest {

        @Test
        @DisplayName("Tomcat처럼 위치 설정이 없으면 서블릿 임시 폴더, 상대 경로면 그 아래, 절대 경로면 그대로다")
        void partDirectory_location_followsTomcat() {
            // Given
            ServletContext context = new MockServletContext();
            context.setAttribute(ServletContext.TEMPDIR, partDirectory.toFile());
            Path absolute = partDirectory.resolve("parts")
                    .toAbsolutePath();

            // When
            List<@Nullable Path> directories = Arrays.asList(ReceivedPart.partDirectory(context, null),
                    ReceivedPart.partDirectory(context, ""), ReceivedPart.partDirectory(context, "parts"),
                    ReceivedPart.partDirectory(context, absolute.toString()));

            // Then
            assertThat(directories).containsExactly(partDirectory, partDirectory, absolute, absolute);
        }
    }
}
