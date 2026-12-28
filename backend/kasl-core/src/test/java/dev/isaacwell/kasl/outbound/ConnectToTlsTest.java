package dev.isaacwell.kasl.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.isaacwell.kasl.autoconfigure.internal.OutboundConnectToPostProcessor;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import java.nio.ByteBuffer;
import java.io.DataInputStream;
import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

/**
 * 연결할 주소만 바꾸고 TLS 인증서는 원래 이름으로 확인하는지 실제 연결로 본다. 인증서는 테스트마다 {@code keytool}로 만든다(이름 {@code db.kasl-check.test},
 * {@code smtp.kasl-check.test}). 원래 이름이 인증서에 없으면 연결이 실패해야 한다.
 *
 * <ul>
 * <li>PostgreSQL: TLS 시작만 하는 가짜 서버(테스트 JVM 안)에 실제 드라이버로 {@code sslmode=verify-full}로 잇는다. 앱과 {@code migrate} 모드가 드라이버에
 * 넘기는 연결 속성({@link OutboundProperties#postgresConnectionProperties})을 그대로 쓴다.
 * <li>메일: 테스트 JVM 안의 작은 SMTP 서버(STARTTLS)에 {@link JavaMailSenderImpl}로 보낸다.
 * 후처리기({@link OutboundConnectToPostProcessor})가 넣은 설정을 그대로 쓴다.
 * </ul>
 */
class ConnectToTlsTest {

    private static final String CERT_NAMES = "dns:db.kasl-check.test,dns:smtp.kasl-check.test";

    private static final String STORE_PASSWORD = "changeit";

    @TempDir
    static Path dir;

    private static KeyStore keyStore;

    private static Path rootCert;

    @BeforeAll
    static void createCertificate() throws Exception {
        Path store = dir.resolve("server.p12");
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool")
                .toString(), "-genkeypair", "-alias", "server", "-keyalg", "EC", "-groupname", "secp256r1", "-dname",
                "CN=db.kasl-check.test", "-ext", "SAN=" + CERT_NAMES, "-validity", "2", "-keystore", store.toString(),
                "-storetype", "PKCS12", "-storepass", STORE_PASSWORD).redirectErrorStream(true)
                .start();
        String output = new String(keytool.getInputStream()
                .readAllBytes(), StandardCharsets.UTF_8);
        assertThat(keytool.waitFor(60, TimeUnit.SECONDS)).isTrue();
        assertThat(keytool.exitValue()).as(output)
                .isZero();
        keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            keyStore.load(in, STORE_PASSWORD.toCharArray());
        }
        rootCert = dir.resolve("root.crt");
        Files.writeString(rootCert, pem("CERTIFICATE", keyStore.getCertificate("server")
                .getEncoded()));
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(der) + "\n-----END " + type + "-----\n";
    }

    @Nested
    @DisplayName("PostgreSQL 연결 테스트")
    class PostgresTest {

        private static final String ACCEPTED = "kasl-fake-postgres-reached";

        private String connectError(String name) throws Exception {
            try (FakePostgresServer server = new FakePostgresServer()) {
                OutboundProperties outbound = new OutboundProperties(
                        List.of(name + ":5432:127.0.0.1:" + server.port()));
                String url = "jdbc:postgresql://" + name + ":5432/site";
                Properties props = new Properties();
                props.putAll(outbound.postgresConnectionProperties(url));
                props.setProperty("user", "app");
                props.setProperty("password", "unused");
                props.setProperty("sslmode", "verify-full");
                props.setProperty("sslrootcert", rootCert.toString());
                props.setProperty("connectTimeout", "10");
                SQLException error = catchThrowableOfType(SQLException.class,
                        () -> DriverManager.getConnection(url, props)
                                .close());
                assertThat((Throwable) error).isNotNull();
                return String.valueOf(error.getMessage());
            }
        }

        @Test
        @DisplayName("주소만 바꿔 잇고, 원래 이름이 인증서에 있으면 TLS를 지나 시작 메시지까지 간다")
        void connect_nameInCertificate_passesTls() throws Exception {
            // When
            String error = connectError("db.kasl-check.test");

            // Then: 가짜 서버가 TLS 안에서 시작 메시지를 받고 정한 오류로 답했다
            assertThat(error).contains(ACCEPTED);
        }

        @Test
        @DisplayName("원래 이름이 인증서에 없으면 같은 서버로 이어도 TLS 확인에서 실패한다")
        void connect_nameNotInCertificate_failsVerification() throws Exception {
            // When
            String error = connectError("other.kasl-check.test");

            // Then
            assertThat(error).doesNotContain(ACCEPTED)
                    .contains("other.kasl-check.test");
        }

        /**
         * PostgreSQL의 TLS 시작(SSLRequest → 'S' → TLS)만 하는 가짜 서버. TLS 안에서 시작 메시지를 받으면 정한 글의 오류로 답한다. 실제 PostgreSQL 컨테이너를
         * 따로 띄우지 않는다(테스트 중간에 컨테이너를 만들면 Podman 소켓 연결이 끊길 수 있다).
         */
        private static final class FakePostgresServer implements AutoCloseable {

            private final ServerSocket socket;

            private final SSLContext context;

            FakePostgresServer() throws Exception {
                socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                keys.init(keyStore, STORE_PASSWORD.toCharArray());
                context = SSLContext.getInstance("TLS");
                context.init(keys.getKeyManagers(), null, null);
                Thread.ofVirtual()
                        .start(this::serve);
            }

            int port() {
                return socket.getLocalPort();
            }

            private void serve() {
                try (Socket plain = socket.accept()) {
                    plain.setSoTimeout(10_000);
                    DataInputStream in = new DataInputStream(plain.getInputStream());
                    int length = in.readInt();
                    in.readFully(new byte[length - 4]);
                    plain.getOutputStream()
                            .write('S');
                    plain.getOutputStream()
                            .flush();
                    SSLSocket tls = (SSLSocket) context.getSocketFactory()
                            .createSocket(plain, null, plain.getPort(), false);
                    tls.setUseClientMode(false);
                    tls.startHandshake();
                    DataInputStream tlsIn = new DataInputStream(tls.getInputStream());
                    int startup = tlsIn.readInt();
                    tlsIn.readFully(new byte[startup - 4]);
                    tls.getOutputStream()
                            .write(errorResponse(ACCEPTED));
                    tls.getOutputStream()
                            .flush();
                } catch (IOException e) {
                    // 클라이언트가 인증서를 받지 않고 끊었다
                }
            }

            private static byte[] errorResponse(String message) {
                ByteArrayOutputStream fields = new ByteArrayOutputStream();
                for (String field : List.of("SFATAL", "VFATAL", "C28000", "M" + message)) {
                    fields.writeBytes(field.getBytes(StandardCharsets.UTF_8));
                    fields.write(0);
                }
                fields.write(0);
                byte[] body = fields.toByteArray();
                ByteBuffer out = ByteBuffer.allocate(1 + 4 + body.length);
                out.put((byte) 'E')
                        .putInt(4 + body.length)
                        .put(body);
                return out.array();
            }

            @Override
            public void close() throws IOException {
                socket.close();
            }
        }
    }

    @Nested
    @DisplayName("메일(SMTP STARTTLS) 테스트")
    class MailTest {

        private JavaMailSenderImpl createSender(String host, int gatePort) throws GeneralSecurityException {
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            KeyStore trusted = KeyStore.getInstance("PKCS12");
            try {
                trusted.load(null, null);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Certificate cert = keyStore.getCertificate("server");
            trusted.setCertificateEntry("server", cert);
            trust.init(trusted);
            SSLContext client = SSLContext.getInstance("TLS");
            client.init(null, trust.getTrustManagers(), null);

            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(587);
            Properties props = sender.getJavaMailProperties();
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.ssl.socketFactory", client.getSocketFactory());
            props.put("mail.smtp.connectiontimeout", "10000");
            props.put("mail.smtp.timeout", "10000");
            MockEnvironment environment = new MockEnvironment().withProperty("kasl.outbound.connect-to[0]",
                    host + ":587:127.0.0.1:" + gatePort);
            return (JavaMailSenderImpl) new OutboundConnectToPostProcessor(environment)
                    .postProcessAfterInitialization(sender, "mailSender");
        }

        private SimpleMailMessage createMessage() {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom("site@kasl-check.test");
            message.setTo("admin@kasl-check.test");
            message.setSubject("test");
            message.setText("body");
            return message;
        }

        @Test
        @DisplayName("주소만 바꿔 잇고, 원래 이름이 인증서에 있으면 STARTTLS로 보낸다")
        void send_nameInCertificate_sends() throws Exception {
            try (FakeSmtpServer server = new FakeSmtpServer()) {
                // Given
                JavaMailSenderImpl sender = createSender("smtp.kasl-check.test", server.port());

                // When
                sender.send(createMessage());

                // Then
                assertThat(server.receivedData()).isTrue();
            }
        }

        @Test
        @DisplayName("원래 이름이 인증서에 없으면 같은 서버로 이어도 보내지 못한다")
        void send_nameNotInCertificate_fails() throws Exception {
            try (FakeSmtpServer server = new FakeSmtpServer()) {
                // Given
                JavaMailSenderImpl sender = createSender("other.kasl-check.test", server.port());

                // When, Then
                assertThatThrownBy(() -> sender.send(createMessage())).isInstanceOf(MailException.class);
                assertThat(server.receivedData()).isFalse();
            }
        }
    }

    /**
     * STARTTLS만 하는 작은 SMTP 서버. 연결 하나를 받는다.
     */
    private static final class FakeSmtpServer implements AutoCloseable {

        private final ServerSocket socket;

        private final Thread thread;

        private volatile boolean data;

        FakeSmtpServer() throws Exception {
            socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(keyStore, STORE_PASSWORD.toCharArray());
            SSLContext server = SSLContext.getInstance("TLS");
            server.init(keys.getKeyManagers(), null, null);
            thread = Thread.ofVirtual()
                    .start(() -> serve(server));
        }

        int port() {
            return socket.getLocalPort();
        }

        boolean receivedData() throws InterruptedException {
            thread.join(10_000);
            return data;
        }

        private void serve(SSLContext server) {
            try (Socket plain = socket.accept()) {
                plain.setSoTimeout(10_000);
                BufferedReader in = reader(plain);
                Writer out = writer(plain.getOutputStream());
                reply(out, "220 smtp.kasl-check.test ESMTP");
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.startsWith("EHLO")) {
                        reply(out, "250-smtp.kasl-check.test\r\n250 STARTTLS");
                    } else if (line.equals("STARTTLS")) {
                        reply(out, "220 go ahead");
                        SSLSocket tls = (SSLSocket) server.getSocketFactory()
                                .createSocket(plain, null, plain.getPort(), false);
                        tls.setUseClientMode(false);
                        tls.startHandshake();
                        serveTls(tls);
                        return;
                    } else {
                        reply(out, "502 no");
                    }
                }
            } catch (IOException e) {
                // 클라이언트가 인증서를 받지 않고 끊었다
            }
        }

        private void serveTls(SSLSocket tls) throws IOException {
            BufferedReader in = reader(tls);
            Writer out = writer(tls.getOutputStream());
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("EHLO")) {
                    reply(out, "250 smtp.kasl-check.test");
                } else if (line.equals("DATA")) {
                    reply(out, "354 end with .");
                    while (!".".equals(in.readLine())) {
                        // 본문은 보지 않는다
                    }
                    data = true;
                    reply(out, "250 queued");
                } else if (line.equals("QUIT")) {
                    reply(out, "221 bye");
                    return;
                } else {
                    reply(out, "250 ok");
                }
            }
        }

        private static BufferedReader reader(Socket s) throws IOException {
            return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
        }

        private static Writer writer(OutputStream s) {
            return new OutputStreamWriter(s, StandardCharsets.US_ASCII);
        }

        private static void reply(Writer out, String text) throws IOException {
            out.write(text + "\r\n");
            out.flush();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
