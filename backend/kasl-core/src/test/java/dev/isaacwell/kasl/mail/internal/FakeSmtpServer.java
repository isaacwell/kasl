package dev.isaacwell.kasl.mail.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * 테스트 JVM 안의 작은 SMTP 서버. 명령마다 정한 응답을 실제 소켓으로 돌려준다. 정하지 않은 명령은 받아들인다.
 */
public final class FakeSmtpServer implements AutoCloseable {

    private final ServerSocket socket;

    private final Map<String, String> replies = new ConcurrentHashMap<>();

    private final List<String> accepted = new CopyOnWriteArrayList<>();

    private final List<String> recipientCommands = new CopyOnWriteArrayList<>();

    /** 빈 포트에 띄운다. */
    public FakeSmtpServer() throws IOException {
        socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual()
                .start(this::acceptAll);
    }

    /**
     * 명령에 돌려줄 응답을 정한다.
     *
     * @param command
     *            명령의 앞부분(예: {@code MAIL FROM}, {@code RCPT TO:<a@example.org>}). 본문이 끝난 뒤의 응답은 {@code .}
     * @param reply
     *            응답 한 줄
     */
    public FakeSmtpServer reply(String command, String reply) {
        replies.put(command, reply);
        return this;
    }

    /** 본문까지 받아들인 메일의 받는 사람(받은 순서). */
    public List<String> accepted() {
        return List.copyOf(accepted);
    }

    /** 받은 {@code RCPT TO} 명령의 수. */
    public int recipientAttempts() {
        return recipientCommands.size();
    }

    /** 이 서버로 보내는 SMTP 접속. 로그인한다. */
    public JavaMailSenderImpl createSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(socket.getLocalPort());
        sender.setUsername("user");
        sender.setPassword("unused");
        sender.getJavaMailProperties()
                .put("mail.smtp.auth", "true");
        sender.getJavaMailProperties()
                .put("mail.smtp.connectiontimeout", "10000");
        sender.getJavaMailProperties()
                .put("mail.smtp.timeout", "10000");
        return sender;
    }

    private void acceptAll() {
        while (!socket.isClosed()) {
            try (Socket client = socket.accept()) {
                client.setSoTimeout(10_000);
                serve(client);
            } catch (IOException e) {
                // 서버를 닫았거나 클라이언트가 끊었다
            }
        }
    }

    private void serve(Socket client) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(),
                StandardCharsets.US_ASCII));
        OutputStream out = client.getOutputStream();
        write(out, "220 smtp.example.org ESMTP");
        String recipient = "";
        String line;
        while ((line = in.readLine()) != null) {
            if (line.startsWith("EHLO")) {
                write(out, "250-smtp.example.org\r\n250-AUTH PLAIN\r\n250 ENHANCEDSTATUSCODES");
            } else if (line.startsWith("AUTH")) {
                write(out, replyTo(line, "235 2.7.0 ok"));
            } else if (line.startsWith("RCPT TO:")) {
                recipientCommands.add(line);
                recipient = line.substring(line.indexOf('<') + 1, line.indexOf('>'));
                write(out, replyTo(line, "250 2.1.5 ok"));
            } else if (line.equals("DATA")) {
                write(out, "354 go ahead");
                while (!".".equals(in.readLine())) {
                    // 본문은 보지 않는다
                }
                String reply = replyTo(".", "250 2.0.0 queued");
                if (reply.startsWith("250")) {
                    accepted.add(recipient);
                }
                write(out, reply);
            } else if (line.equals("QUIT")) {
                write(out, "221 2.0.0 bye");
                return;
            } else {
                write(out, replyTo(line, "250 2.0.0 ok"));
            }
        }
    }

    private String replyTo(String line, String fallback) {
        return replies.entrySet()
                .stream()
                .filter(entry -> line.startsWith(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(fallback);
    }

    private static void write(OutputStream out, String text) throws IOException {
        out.write((text + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
