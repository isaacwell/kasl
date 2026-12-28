package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

/**
 * 주소 하나를 받아 상태 코드를 보고 본문을 파일로 남긴다. 리다이렉트를 따라가지 않는다.
 */
final class HttpProbe {

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(20))
            .build();
    private final Path bodyFile;

    HttpProbe(Path bodyFile) {
        this.bodyFile = bodyFile;
    }

    /** 상태 코드(세 자리). 본문은 {@link #bodyFile}에 쓴다. 받지 못하면 {@code 000}이고 본문은 비운다. */
    String status(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            Files.write(bodyFile, response.body());
            return String.format(Locale.ROOT, "%03d", response.statusCode());
        } catch (IOException e) {
            clearBody();
            return "000";
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            clearBody();
            return "000";
        }
    }

    /** 연결되고 상태 코드가 400보다 작으면 참. */
    boolean ok(String url) {
        String status = status(url);
        return !status.equals("000") && Integer.parseInt(status) < 400;
    }

    String body() {
        try {
            return Files.isRegularFile(bodyFile) ? Files.readString(bodyFile) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void clearBody() {
        try {
            Files.deleteIfExists(bodyFile);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
