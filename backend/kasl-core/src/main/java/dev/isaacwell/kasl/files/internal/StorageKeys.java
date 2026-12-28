package dev.isaacwell.kasl.files.internal;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 저장 경로({@code storage_key})의 모양: {@code yyyy/mm/{uuid}/이름}.
 *
 * <p>
 * 원래 파일명은 경로에 쓰지 않는다. 이름은 코어가 정한 값({@code file.pdf}, {@code image.jpg}, {@code 960.jpg})뿐이다. uuid가 곧 밖으로 내보내는 파일 id이고
 * 추측할 수 없다. 모양을 정규식 하나로 고정해 두어, 요청 경로나 검사 결과 파일에서 온 값이 업로드 폴더 밖을 가리키지 못하게 한다.
 */
public final class StorageKeys {

    private static final Pattern KEY = Pattern
            .compile("[0-9]{4}/(0[1-9]|1[0-2])/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[a-z0-9][a-z0-9._-]{0,63}");

    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");

    private StorageKeys() {
    }

    /**
     * 새 파일 id를 만든다. 암호학적으로 안전한 난수로 만든 UUID(v4)다.
     */
    public static String newFileId() {
        return UUID.randomUUID()
                .toString();
    }

    /**
     * 파일의 폴더({@code yyyy/mm/{uuid}})를 만든다. 연·월은 올린 시각(UTC)이다.
     */
    public static String directory(Instant uploadedAt, String fileId) {
        ZonedDateTime time = uploadedAt.atZone(ZoneOffset.UTC);
        return String.format("%04d/%02d/%s", time.getYear(), time.getMonthValue(), fileId);
    }

    /**
     * 폴더와 이름으로 키를 만든다.
     *
     * @throws IllegalArgumentException
     *             결과가 키의 모양이 아닐 때
     */
    public static String key(String directory, String name) {
        if (!NAME.matcher(name)
                .matches() || name.contains("..")) {
            throw new IllegalArgumentException("저장 이름의 형식이 잘못됐습니다: " + name);
        }
        return require(directory + "/" + name);
    }

    /**
     * 키의 모양이 맞는지.
     */
    public static boolean isValid(String key) {
        return KEY.matcher(key)
                .matches() && !key.contains("..");
    }

    /**
     * 키의 모양을 확인한다.
     *
     * @throws IllegalArgumentException
     *             모양이 틀렸을 때
     */
    public static String require(String key) {
        if (!isValid(key)) {
            throw new IllegalArgumentException("저장 경로의 형식이 잘못됐습니다");
        }
        return key;
    }
}
