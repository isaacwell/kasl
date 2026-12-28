package dev.isaacwell.kasl.member.internal;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import dev.isaacwell.kasl.compliance.SecurityBaseline;

/**
 * 회원 비밀번호의 작성 규칙: 15~128자, 두 종류 이상 조합, 출력 가능한 ASCII만, 흔한 비밀번호·아이디·사이트 이름·연속·반복 문자 금지. 앞뒤 공백을 자르지 않고 공백은 특수문자로 센다. 주기적
 * 변경은 강제하지 않는다.
 *
 * <p>
 * 흔한·유출 비밀번호는 두 목록으로 막는다: KASL이 손으로 고른 작은 목록({@value #COMMON_LIST}, 글자)과 공개 목록에서 15자 이상만 골라 만든 해시 목록
 * ({@value #BREACHED_LIST}, {@code ./kasl-repo update password-list}가 만든다. 출처·라이선스는
 * {@code META-INF/kasl/third-party/breached-passwords.txt}). 둘 다 소문자로 바꾼 비밀번호를 앞뒤 공백을 자르지 않고 비교한다. 해시 목록은 소문자 비밀번호의
 * UTF-8 SHA-256 앞 8바이트를 정렬한 배열이라 이진 탐색으로 찾는다.
 */
public final class PasswordPolicy {

    /** 비밀번호의 최대 길이. 해시 계산에 들어가는 입력을 제한한다. */
    public static final int MAX_LENGTH = SecurityBaseline.PASSWORD_MAX_LENGTH;

    private static final String KEY = "kasl.member.password.";

    private static final String COMMON_LIST = "kasl/member/common-passwords.txt";

    private static final String BREACHED_LIST = "kasl/member/breached-passwords.bin";

    private static final byte[] BREACHED_MAGIC = "KASLPW01".getBytes(StandardCharsets.US_ASCII);

    /** 해시 목록. 클래스를 처음 쓸 때 한 번 읽는다(약 13만 개, 1MB). */
    private static final long[] BREACHED = loadBreached();

    private static final int RUN_LENGTH = 4;

    private static final int IDENTIFIER_MIN = 4;

    private final int minLength;

    private final String siteName;

    private final Set<String> common;

    /**
     * @param minLength
     *            최소 길이
     * @param siteHost
     *            사이트 주소의 호스트. 첫 점 앞의 글자를 사이트 이름으로 본다
     */
    public PasswordPolicy(int minLength, String siteHost) {
        this.minLength = minLength;
        String host = siteHost.toLowerCase(Locale.ROOT);
        int dot = host.indexOf('.');
        this.siteName = dot < 0 ? host : host.substring(0, dot);
        this.common = loadCommon();
    }

    /**
     * 최소 길이.
     */
    public int minLength() {
        return minLength;
    }

    /**
     * 규칙을 어긴 곳의 메시지 키. 지키면 비어 있다.
     *
     * @param password
     *            비밀번호
     * @param email
     *            로그인 아이디(이메일)
     */
    public Optional<Violation> check(String password, String email) {
        if (password.length() < minLength) {
            return Optional.of(new Violation(KEY + "too-short", minLength));
        }
        if (password.length() > MAX_LENGTH) {
            return Optional.of(new Violation(KEY + "too-long", MAX_LENGTH));
        }
        int kinds = 0;
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean special = false;
        for (int index = 0; index < password.length(); index++) {
            char character = password.charAt(index);
            if (character < 0x20 || character > 0x7E) {
                return Optional.of(new Violation(KEY + "not-ascii", 0));
            }
            if (character >= 'A' && character <= 'Z') {
                upper = true;
            } else if (character >= 'a' && character <= 'z') {
                lower = true;
            } else if (character >= '0' && character <= '9') {
                digit = true;
            } else {
                special = true;
            }
        }
        kinds += upper ? 1 : 0;
        kinds += lower ? 1 : 0;
        kinds += digit ? 1 : 0;
        kinds += special ? 1 : 0;
        if (kinds < 2) {
            return Optional.of(new Violation(KEY + "needs-two-kinds", 0));
        }
        if (hasRun(password)) {
            return Optional.of(new Violation(KEY + "sequence", RUN_LENGTH));
        }
        String lowered = password.toLowerCase(Locale.ROOT);
        int at = email.indexOf('@');
        String localPart = (at < 0 ? email : email.substring(0, at)).toLowerCase(Locale.ROOT);
        if ((localPart.length() >= IDENTIFIER_MIN && lowered.contains(localPart))
                || (siteName.length() >= IDENTIFIER_MIN && lowered.contains(siteName))) {
            return Optional.of(new Violation(KEY + "contains-identifier", 0));
        }
        if (common.contains(lowered) || Arrays.binarySearch(BREACHED, hash(lowered)) >= 0) {
            return Optional.of(new Violation(KEY + "too-common", 0));
        }
        return Optional.empty();
    }

    /** 같은 글자나 1씩 오르내리는 글자가 {@value #RUN_LENGTH}자 이상 이어지는지. */
    private static boolean hasRun(String password) {
        int same = 1;
        int ascending = 1;
        int descending = 1;
        for (int index = 1; index < password.length(); index++) {
            int difference = password.charAt(index) - password.charAt(index - 1);
            same = difference == 0 ? same + 1 : 1;
            ascending = difference == 1 ? ascending + 1 : 1;
            descending = difference == -1 ? descending + 1 : 1;
            if (same >= RUN_LENGTH || ascending >= RUN_LENGTH || descending >= RUN_LENGTH) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> loadCommon() {
        Set<String> words = new HashSet<>();
        try (InputStream input = PasswordPolicy.class.getClassLoader()
                .getResourceAsStream(COMMON_LIST)) {
            if (input == null) {
                throw new IllegalStateException("흔한 비밀번호 목록이 없습니다: " + COMMON_LIST);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            String line = reader.readLine();
            while (line != null) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    words.add(line.strip()
                            .toLowerCase(Locale.ROOT));
                }
                line = reader.readLine();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("흔한 비밀번호 목록을 읽을 수 없습니다", e);
        }
        return Set.copyOf(words);
    }

    /** 소문자 비밀번호의 UTF-8 SHA-256 앞 8바이트(big-endian). 목록을 만드는 {@code PasswordListCommand.hash}와 같아야 한다. */
    static long hash(String lowered) {
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256")
                    .digest(lowered.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        long value = 0;
        for (int index = 0; index < Long.BYTES; index++) {
            value = (value << 8) | (digest[index] & 0xFF);
        }
        return value;
    }

    /** 해시 목록의 개수(테스트용). */
    static int breachedCount() {
        return BREACHED.length;
    }

    private static long[] loadBreached() {
        try (InputStream input = PasswordPolicy.class.getClassLoader()
                .getResourceAsStream(BREACHED_LIST)) {
            if (input == null) {
                throw new IllegalStateException("유출 비밀번호 목록이 없습니다: " + BREACHED_LIST);
            }
            DataInputStream data = new DataInputStream(new BufferedInputStream(input, 1 << 16));
            byte[] magic = new byte[BREACHED_MAGIC.length];
            data.readFully(magic);
            if (!Arrays.equals(magic, BREACHED_MAGIC)) {
                throw new IllegalStateException("유출 비밀번호 목록의 형식이 예상과 다릅니다: " + BREACHED_LIST);
            }
            data.skipNBytes(data.readInt());
            long[] hashes = new long[data.readInt()];
            for (int index = 0; index < hashes.length; index++) {
                hashes[index] = data.readLong();
                if (index > 0 && hashes[index] <= hashes[index - 1]) {
                    throw new IllegalStateException("유출 비밀번호 목록이 정렬되어 있지 않습니다: " + BREACHED_LIST);
                }
            }
            return hashes;
        } catch (IOException e) {
            throw new UncheckedIOException("유출 비밀번호 목록을 읽을 수 없습니다", e);
        }
    }

    /**
     * 어긴 규칙 하나.
     *
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param argument
     *            문구에 넣을 수(길이 등). 없으면 0
     */
    public record Violation(String messageKey, int argument) {
    }
}
