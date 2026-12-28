package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.internal.ImageHeader;
import com.github.dockerjava.api.model.Capability;
import dev.isaacwell.kasl.files.ImageProcessor.Rendered;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.internal.ImagingGate;
import dev.isaacwell.kasl.files.internal.ImagingSourceServer;
import dev.isaacwell.kasl.files.internal.ImgproxyImageProcessor;
import dev.isaacwell.kasl.test.TestImages;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import dev.isaacwell.kasl.test.ContainerStarts;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * {@link ImgproxyImageProcessor}를 실제 imgproxy에 붙여 본다.
 *
 * <p>
 * 컨테이너는 운영과 같은 격리 옵션으로 띄운다: 읽기 전용 파일시스템, capability 전부 제거, {@code no-new-privileges}, 비루트, 메모리 256MB. 설정도 운영과 같다(허용 출처는
 * 앱의 원본 전용 포트 하나, 리다이렉트 추적 없음, 작업자 1, 품질 82, 저작권 항목 제거). 이미지는 다이제스트로 고정한다(imgproxy 4.0.28).
 *
 * <p>
 * imgproxy는 원본을 테스트 JVM의 전용 포트에서 가져간다. 컨테이너에서 호스트로 가는 주소는 {@code host.containers.internal}이다(루트 없는 Podman이 컨테이너의
 * {@code /etc/hosts}에 넣어 준다). 그래서 전용 포트는 모든 주소에 묶는다. 이 주소는 링크 로컬 주소라 imgproxy의
 * {@code IMGPROXY_ALLOW_LINK_LOCAL_SOURCE_ADDRESSES}를 켜야 한다(개발 PC의 imgproxy도 같다).
 *
 * <p>
 * 테스트 이미지는 코드로 만들고, 결과는 테스트에서 디코딩해 확인한다. 운영 코드는 디코딩하지 않는다.
 */
@Tag("imaging")
class ImgproxyContainerTest {

    private static final DockerImageName IMAGE = DockerImageName.parse(
            "ghcr.io/imgproxy/imgproxy@sha256:ad2742dd009b8b19d4056b0caa2299ca1f89151edb3a6a8060e2e59555470cae");

    private static final int PORT = 8080;

    private static final ImagingSourceServer SOURCES = createSources();

    private static final GenericContainer<?> IMGPROXY = createContainer();

    private static final ImgproxyImageProcessor PROCESSOR = new ImgproxyImageProcessor(
            URI.create("http://" + IMGPROXY.getHost() + ":" + IMGPROXY.getMappedPort(PORT)), SOURCES,
            new ImagingGate(null, Duration.ofSeconds(30)), Duration.ofSeconds(30));

    @TempDir
    private Path temp;

    private static ImagingSourceServer createSources() {
        ImagingSourceServer server = new ImagingSourceServer(null, 0, null, Duration.ofSeconds(30),
                Clock.systemUTC());
        server.start();
        return server;
    }

    private static GenericContainer<?> createContainer() {
        GenericContainer<?> container = new GenericContainer<>(IMAGE).withExposedPorts(PORT)
                // Docker에는 이 이름이 없어 호스트 게이트웨이로 넣어 준다. Podman은 이미 가진 이름이라 그대로다.
                .withExtraHost("host.containers.internal", "host-gateway")
                .withEnv("IMGPROXY_BIND", ":" + PORT)
                .withEnv("IMGPROXY_ALLOWED_SOURCES", "http://host.containers.internal:" + SOURCES.port() + "/src/")
                // 루트 없는 Podman에서 host.containers.internal은 링크 로컬 주소(169.254.1.2)다. imgproxy는 그런 출처를 기본으로 막는다.
                // 운영에서는 앱이 내부 네트워크의 사설 주소라 이 설정이 필요 없다.
                .withEnv("IMGPROXY_ALLOW_LINK_LOCAL_SOURCE_ADDRESSES", "true")
                .withEnv("IMGPROXY_MAX_REDIRECTS", "0")
                .withEnv("IMGPROXY_MAX_SRC_RESOLUTION", "50")
                .withEnv("IMGPROXY_WORKERS", "1")
                .withEnv("IMGPROXY_TIMEOUT", "30")
                .withEnv("IMGPROXY_DOWNLOAD_TIMEOUT", "10")
                .withEnv("IMGPROXY_QUALITY", "82")
                .withEnv("IMGPROXY_JPEG_PROGRESSIVE", "true")
                .withEnv("IMGPROXY_KEEP_COPYRIGHT", "false")
                .withCreateContainerCmdModifier(command -> {
                    command.withUser("999:999");
                    Objects.requireNonNull(command.getHostConfig())
                            .withReadonlyRootfs(true)
                            .withCapDrop(Capability.ALL)
                            .withSecurityOpts(List.of("no-new-privileges"))
                            .withMemory(256L * 1024 * 1024)
                            .withMemorySwap(256L * 1024 * 1024);
                })
                .waitingFor(Wait.forHttp("/health")
                        .forPort(PORT))
                .withStartupTimeout(Duration.ofMinutes(2));
        ContainerStarts.start(container);
        return container;
    }

    @AfterAll
    static void stop() {
        PROCESSOR.close();
        IMGPROXY.stop();
    }

    private Path createFile(byte[] content) throws IOException {
        return Files.write(Files.createTempFile(temp, "source", ".bin"), content);
    }

    private Path createTarget() throws IOException {
        return Files.createTempFile(temp, "target", ".bin");
    }

    @Nested
    @DisplayName("render 테스트")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class RenderTest {

        @Test
        @Order(1)
        @DisplayName("보관 상자보다 큰 JPEG는 상자 안에 들어가게 줄인다")
        void render_largeJpeg_fitsIntoBox() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(3000, 2000));

            // When
            Rendered rendered = PROCESSOR.render(new Source(source, ImageFormat.JPEG, 3000, 2000),
                    ImageTransform.fit(1520, 4096, ImageFormat.JPEG), createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(1520, 1013));
        }

        @Test
        @Order(2)
        @DisplayName("상자보다 작은 이미지는 확대하지 않는다")
        void render_smallJpeg_isNotEnlarged() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(400, 300));

            // When
            Rendered rendered = PROCESSOR.render(new Source(source, ImageFormat.JPEG, 400, 300),
                    ImageTransform.fit(1520, 4096, ImageFormat.JPEG), createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(400, 300));
        }

        @Test
        @Order(3)
        @DisplayName("결과는 요청한 형식의 이미지다")
        void render_jpegAsked_writesJpeg() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(1200, 800));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 1200, 800),
                    ImageTransform.fit(480, 0, ImageFormat.JPEG), target);

            // Then
            assertThat(ImageHeader.read(target)).get()
                    .extracting(ImageHeader::format, ImageHeader::width, ImageHeader::height)
                    .containsExactly(ImageFormat.JPEG, 480, 320);
        }

        @Test
        @Order(4)
        @DisplayName("EXIF 방향을 반영해 바로잡는다(돌려 찍은 사진의 가로와 세로가 바뀐다)")
        void render_exifOrientation_isApplied() throws IOException {
            // Given
            Path source = createFile(TestImages.jpegWithExif(600, 400, 6));

            // When
            Rendered rendered = PROCESSOR.render(new Source(source, ImageFormat.JPEG, 400, 600),
                    ImageTransform.fit(1520, 4096, ImageFormat.JPEG), createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(400, 600));
        }

        @Test
        @Order(5)
        @DisplayName("방향을 바로잡으면 원본의 왼쪽 위(빨강)가 오른쪽 위에 온다")
        void render_exifOrientation_rotatesPixels() throws IOException {
            // Given
            Path source = createFile(TestImages.jpegWithExif(600, 400, 6));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 400, 600),
                    ImageTransform.fit(1520, 4096, ImageFormat.JPEG), target);

            // Then
            BufferedImage image = TestImages.decode(Files.readAllBytes(target));
            assertThat(TestImages.colorAt(image, 300, 100)).isEqualTo("red");
        }

        @Test
        @Order(6)
        @DisplayName("위치 정보(GPS)와 그 밖의 EXIF 항목을 지운다")
        void render_exifWithGps_stripsMetadata() throws IOException {
            // Given
            Path source = createFile(TestImages.jpegWithExif(600, 400, 1));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 600, 400),
                    ImageTransform.fit(1520, 4096, ImageFormat.JPEG), target);

            // Then
            byte[] result = Files.readAllBytes(target);
            assertThat(List.of(TestImages.exifTags(result)
                    .contains(TestImages.EXIF_TAG_GPS),
                    new String(result, StandardCharsets.ISO_8859_1).contains(TestImages.EXIF_MAKE)))
                    .containsExactly(false, false);
        }

        @Test
        @Order(7)
        @DisplayName("PNG의 투명도를 유지한다")
        void render_pngWithAlpha_keepsTransparency() throws IOException {
            // Given
            Path source = createFile(TestImages.pngWithAlpha(800, 600));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.PNG, 800, 600),
                    ImageTransform.fit(400, 400, ImageFormat.PNG),
                    target);

            // Then
            BufferedImage image = TestImages.decode(Files.readAllBytes(target));
            assertThat(TestImages.colorAt(image, 300, 225)).isEqualTo("transparent");
        }

        @Test
        @Order(8)
        @DisplayName("og 사본은 1200×630으로 자른다")
        void render_og_cropsTo1200x630() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(2400, 1600));

            // When
            Rendered rendered = PROCESSOR.render(new Source(source, ImageFormat.JPEG, 2400, 1600),
                    ImageTransform.og(0.5, 0.5), createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(1200, 630));
        }

        @Test
        @Order(9)
        @DisplayName("og 사본은 기준점 쪽을 남긴다(아래쪽 기준점이면 위쪽이 잘린다)")
        void render_ogWithBottomFocalPoint_keepsBottom() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(2400, 1600));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 2400, 1600), ImageTransform.og(0.0, 1.0), target);

            // Then
            BufferedImage image = TestImages.decode(Files.readAllBytes(target));
            assertThat(TestImages.colorAt(image, 100, 300)).isEqualTo("blue");
        }

        @Test
        @Order(10)
        @DisplayName("og 사본은 위쪽 기준점이면 위쪽을 남긴다")
        void render_ogWithTopFocalPoint_keepsTop() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(2400, 1600));
            Path target = createTarget();

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 2400, 1600), ImageTransform.og(0.0, 0.0), target);

            // Then
            BufferedImage image = TestImages.decode(Files.readAllBytes(target));
            assertThat(TestImages.colorAt(image, 100, 300)).isEqualTo("red");
        }

        @Test
        @Order(11)
        @DisplayName("og 사본은 보관본이 작으면 확대하지 않고 비율만 맞춘다")
        void render_ogFromSmallSource_keepsRatioWithoutEnlarging() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(600, 400));

            // When
            Rendered rendered = PROCESSOR.render(new Source(source, ImageFormat.JPEG, 600, 400),
                    ImageTransform.og(0.5, 0.5), createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(600, 315));
        }

        @Test
        @Order(12)
        @DisplayName("imgproxy는 원본을 일회용 주소에서 한 번 가져가고, 주소는 남지 않는다")
        void render_done_leavesNoPendingSourceUrl() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(800, 600));

            // When
            PROCESSOR.render(new Source(source, ImageFormat.JPEG, 800, 600),
                    ImageTransform.fit(480, 0, ImageFormat.JPEG), createTarget());

            // Then
            assertThat(SOURCES.pending()).isZero();
        }

        @Test
        @Order(13)
        @DisplayName("그림이 없는(깨진) 파일은 처리할 수 없는 이미지로 거부한다")
        void render_brokenImage_isRejected() throws IOException {
            // Given
            Path source = createFile(TestImages.jpegHeaderOnly(800, 600, false));
            Path target = createTarget();

            // When & Then
            assertThatThrownBy(() -> PROCESSOR.render(new Source(source, ImageFormat.JPEG, 800, 600),
                    ImageTransform.fit(480, 0, ImageFormat.JPEG), target))
                    .isInstanceOfSatisfying(ImageProcessingException.class,
                            e -> assertThat(e.reason()).isEqualTo(ImageProcessingException.Reason.REJECTED));
        }

        @Test
        @Order(100)
        @DisplayName("imgproxy가 죽어 있으면 실패로 끝난다")
        void render_imgproxyStopped_fails() throws IOException {
            // Given
            Path source = createFile(TestImages.jpeg(800, 600));
            Path target = createTarget();
            IMGPROXY.stop();

            // When & Then
            assertThatThrownBy(() -> PROCESSOR.render(new Source(source, ImageFormat.JPEG, 800, 600),
                    ImageTransform.fit(480, 0, ImageFormat.JPEG), target)).isInstanceOf(ImageProcessingException.class);
        }
    }
}
