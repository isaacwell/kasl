package dev.isaacwell.kasl.infra.site;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 사이트가 만든 기능의 비밀 값의 이름({@code site.conf}의 {@code SITE_SECRETS}, 공백으로 나눔). 서버의 {@code kasl-render}가 이름마다 앱 컨테이너에
 * {@code Secret=} 줄을 하나 넣는다. 앱은 파일 이름을 설정 이름으로 읽으므로, KASL·Spring Boot의 설정을 덮거나 앱이 갖지 않아야 하는 자격 증명(DB 관리·백업·감사 버킷·터널)을
 * 연결하는 이름은 받지 않는다.
 *
 * <p>
 * 서버의 {@code common.sh}({@code kasl_site_secrets_problem})와 같은 규칙이고 알림 문구도 같다(KASL 저장소의 {@code check deploy}가 비교한다).
 */
public final class SiteSecrets {

    /** {@code site.conf}의 이름. */
    public static final String KEY = "SITE_SECRETS";

    /** 이름의 첫 세그먼트로 쓸 수 없는 것. */
    public static final List<String> RESERVED = List.of("kasl", "spring", "server", "management", "logging",
            "springdoc", "db", "backup", "audit", "tunnel");

    /** 적을 수 있는 이름의 수. */
    public static final int MAX = 32;

    /** 이름의 최대 길이. */
    public static final int MAX_LENGTH = 80;

    private static final Pattern SHAPE = Pattern.compile("[a-z0-9. -]*");
    private static final Pattern NAME = Pattern
            .compile("[a-z]([a-z0-9-]*[a-z0-9])?([.][a-z0-9]([a-z0-9-]*[a-z0-9])?)+");

    private SiteSecrets() {
    }

    /**
     * 틀린 까닭. 이름 대신 비밀 값을 적은 실수일 수 있어, 적힌 글자는 넣지 않고 몇 번째인지만 알린다.
     *
     * @param value
     *            {@code SITE_SECRETS}의 값
     * @return 맞으면 null
     */
    public static @Nullable String problem(String value) {
        if (!SHAPE.matcher(value)
                .matches()) {
            return "SITE_SECRETS에는 비밀 값의 이름(소문자, 숫자, 점, 하이픈)만 공백으로 나눠 기재하세요. 값은 기재하지 않습니다(예: site.sms.api-key)";
        }
        List<String> names = value.isBlank()
                ? List.of()
                : List.of(value.strip()
                        .split(" +", -1));
        if (names.size() > MAX) {
            return "SITE_SECRETS는 " + MAX + "개까지 기재할 수 있습니다";
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            String nth = (i + 1) + "번째 이름";
            if (name.length() > MAX_LENGTH || !NAME.matcher(name)
                    .matches()) {
                return "SITE_SECRETS의 " + nth + "의 형식이 올바르지 않습니다: 앱의 설정 이름처럼 점으로 나누고 " + MAX_LENGTH
                        + "자 이하로 기재하세요(예: site.sms.api-key)";
            }
            // Spring은 설정 이름의 하이픈을 무시한다(s-pring = spring)
            String first = name.substring(0, name.indexOf('.'))
                    .replace("-", "");
            if (RESERVED.contains(first)) {
                return "SITE_SECRETS의 " + nth + "은 사용할 수 없습니다: " + first
                        + ".으로 시작하는 이름은 KASL, Spring Boot, 서버 작업이 사용합니다. 사이트의 접두어를 사용하세요(예: site.sms.api-key)";
            }
            if (!seen.add(name)) {
                return "SITE_SECRETS에 같은 이름이 두 번 있습니다(" + nth + ")";
            }
        }
        return null;
    }
}
