package dev.isaacwell.kasl.infra.secretspush;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/**
 * 서버의 {@code kasl-secret set-batch <사이트>}에 표준 입력으로 보내는 내용: 줄마다 {@code 이름 base64값}. base64로 싸서 줄바꿈이 든 값(CA 인증서 등)도 한 줄로
 * 간다. 값은 {@code String}을 거치지 않는다.
 */
final class SecretBatch {

    private SecretBatch() {
    }

    /** 보낼 내용. 다 보내면 {@link SecretBytes#close()}로 0으로 덮는다. */
    static SecretBytes payload(Map<String, byte[]> values) {
        SecretBytes out = new SecretBytes();
        Base64.Encoder encoder = Base64.getEncoder();
        for (Map.Entry<String, byte[]> entry : values.entrySet()) {
            byte[] encoded = encoder.encode(entry.getValue());
            try {
                out.append(entry.getKey()
                        .getBytes(StandardCharsets.US_ASCII));
                out.append((byte) ' ');
                out.append(encoded);
                out.append((byte) '\n');
            } finally {
                Arrays.fill(encoded, (byte) 0);
            }
        }
        return out;
    }
}
