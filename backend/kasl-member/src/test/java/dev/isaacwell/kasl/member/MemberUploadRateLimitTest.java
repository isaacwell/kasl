package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 회원 이미지 올리기의 횟수 제한과 동시 처리 제한. 실패한 올리기도 센다. 한도는 테스트를 짧게 하려고 낮췄다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.member.upload.documents.enabled=true",
        "kasl.member.upload.rate.member-per-minute=2",
        "kasl.member.upload.rate.ip-per-minute=3"})
class MemberUploadRateLimitTest {

    private static final String IMAGES = "/api/member/uploads/images";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberUploads uploads;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MockHttpServletResponse upload(AdminBrowser browser, byte[] content) {
        return browser.perform(multipart(IMAGES).file(new MockMultipartFile("file", "사진.jpg", "image/jpeg", content))
                .param("slot", "content"));
    }

    private static MemberPrincipal createPrincipal(String name) {
        return new MemberPrincipal(MemberFixtures.memberId(MemberFixtures.email(name)), "회원", Locale.KOREAN, 0L,
                Instant.EPOCH, Instant.EPOCH, false);
    }

    private static ClientAddress createClient(String ip) {
        return new ClientAddress(InetAddress.ofLiteral(ip));
    }

    /** 처음 읽힐 때 {@code entered}를 열고 {@code release}가 열릴 때까지 기다리는 내용. */
    private static InputStream createBlockingContent(byte[] content, CountDownLatch entered, CountDownLatch release) {
        InputStream delegate = new ByteArrayInputStream(content);
        return new InputStream() {

            private boolean first = true;

            @Override
            public int read() throws IOException {
                block();
                return delegate.read();
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                block();
                return delegate.read(buffer, offset, length);
            }

            private void block() throws IOException {
                if (!first) {
                    return;
                }
                first = false;
                entered.countDown();
                try {
                    if (!release.await(30, TimeUnit.SECONDS)) {
                        throw new IOException("테스트가 30초 안에 업로드를 풀어 주지 않았습니다");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                    throw new IOException(e);
                }
            }
        };
    }

    @Nested
    @DisplayName("uploadDocument 테스트")
    class UploadDocumentTest {

        @Test
        @DisplayName("문서와 이미지의 횟수를 합산해 회원별 분당 한도를 넘으면 429다")
        void uploadDocument_afterImages_sharesLimit() {
            // Given
            AdminBrowser member = createMember("shared");
            upload(member, TestImages.jpeg(64, 64));

            // When
            List<Integer> statuses = Stream.generate(() -> member.perform(multipart("/api/member/uploads/documents")
                    .file(new MockMultipartFile("file", "회의록.txt", "text/plain", new byte[]{'a'})))
                    .getStatus())
                    .limit(2)
                    .toList();

            // Then
            assertThat(statuses).containsExactly(201, 429);
        }
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("회원별 분당 한도를 넘는 올리기는 429이고 Retry-After가 붙는다")
        void uploadImage_overMemberLimit_isTooManyRequestsWithRetryAfter() {
            // Given
            AdminBrowser member = createMember("limit");
            upload(member, TestImages.jpeg(64, 64));
            upload(member, TestImages.jpeg(64, 64));

            // When
            MockHttpServletResponse response = upload(member, TestImages.jpeg(64, 64));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("code")
                    .asString(), Boolean.toString(response.getHeader("Retry-After") != null)))
                    .containsExactly("429", "rate-limited", "true");
        }

        @Test
        @DisplayName("검사에서 거부된 올리기도 횟수에 센다")
        void uploadImage_afterRejectedUploads_countsThem() {
            // Given
            AdminBrowser member = createMember("broken");
            byte[] broken = "not an image".getBytes(StandardCharsets.US_ASCII);
            upload(member, broken);
            upload(member, broken);

            // When
            MockHttpServletResponse response = upload(member, TestImages.jpeg(64, 64));

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("다른 주소의 다른 회원은 한 회원의 한도에 영향을 받지 않는다")
        void uploadImage_otherMemberAfterLimit_isAccepted() {
            // Given
            AdminBrowser first = createMember("first");
            upload(first, TestImages.jpeg(64, 64));
            upload(first, TestImages.jpeg(64, 64));
            upload(first, TestImages.jpeg(64, 64));
            AdminBrowser second = createMember("second").remoteAddress("192.0.2.20");

            // When
            MockHttpServletResponse response = upload(second, TestImages.jpeg(64, 64));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("같은 주소에서 여러 회원이 올리면 IP별 한도로 막는다")
        void uploadImage_manyMembersFromOneAddress_isLimitedByIp() {
            // Given
            AdminBrowser first = createMember("ip-first").remoteAddress("192.0.2.30");
            AdminBrowser second = createMember("ip-second").remoteAddress("192.0.2.30");
            upload(first, TestImages.jpeg(64, 64));
            upload(first, TestImages.jpeg(64, 64));
            upload(second, TestImages.jpeg(64, 64));

            // When
            MockHttpServletResponse response = upload(second, TestImages.jpeg(64, 64));

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("같은 회원의 올리기가 처리 중이면 다음 올리기는 429로 거절한다")
        void uploadImage_whileSameMemberUploading_isRejected() throws Exception {
            // Given
            createMember("busy");
            MemberPrincipal member = createPrincipal("busy");
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            byte[] image = TestImages.jpeg(64, 64);
            CompletableFuture<?> running = CompletableFuture.runAsync(() -> uploads.uploadImage(member,
                    createClient("192.0.2.40"), FileUploads.Upload.of("a.jpg", createBlockingContent(image, entered,
                            release), image.length, null),
                    "content", null));
            assertThat(entered.await(30, TimeUnit.SECONDS)).isTrue();

            // When & Then
            try {
                assertThatThrownBy(() -> uploads.uploadImage(member, createClient("192.0.2.41"),
                        FileUploads.Upload.of("b.jpg", image, null), "content", null))
                        .isInstanceOf(RateLimitExceededException.class);
            } finally {
                release.countDown();
                running.get(60, TimeUnit.SECONDS);
            }
        }
    }
}
