package dev.isaacwell.kasl.infra.site;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 공개 API의 횟수를 따로 세는 서버 호출자의 이름({@code site.conf}의 {@code API_CALLERS}, 교체 중이면 {@code API_CALLERS_ROTATING}). 서버의
 * {@code kasl-render}가 이름마다 앱 컨테이너에 비밀 값을 연결한다. 한도는 앱 설정({@code application.yaml})에 있다.
 *
 * <p>
 * 서버의 {@code common.sh}({@code kasl_api_callers_problem})와 같은 규칙이고 알림 문구도 같다(KASL 저장소의 {@code check deploy}가 비교한다). 이름
 * 대신 비밀 값을 적은 실수일 수 있어 적힌 글자는 내지 않는다.
 */
public final class ApiCallerNames {

    /** 호출자의 이름. */
    public static final String KEY = "API_CALLERS";

    /** 비밀 값을 교체하는 중인 호출자의 이름. */
    public static final String ROTATING_KEY = "API_CALLERS_ROTATING";

    /** 앱 설정의 이름. 뒤에 {@code .<이름>.limit} 등이 붙는다. */
    public static final String APP_KEY = "kasl.security.rate-limit.callers";

    private static final Pattern NAMES = Pattern.compile(" *([a-z0-9]{1,30}( +|$))*");

    private ApiCallerNames() {
    }

    /**
     * 틀린 이유. 맞으면 {@code null}이다.
     *
     * @param callers
     *            {@code API_CALLERS}의 값
     * @param rotating
     *            {@code API_CALLERS_ROTATING}의 값
     */
    public static @Nullable String problem(String callers, String rotating) {
        return problem(KEY, callers, ROTATING_KEY, rotating);
    }

    /** 이름의 목록 둘을 검사한다. {@link InboundCallerNames}도 같은 규칙이다. */
    static @Nullable String problem(String key, String callers, String rotatingKey, String rotating) {
        String problem = listProblem(key, callers);
        if (problem == null) {
            problem = listProblem(rotatingKey, rotating);
        }
        if (problem == null && !names(callers).containsAll(names(rotating))) {
            problem = rotatingKey + "에는 " + key + "에 있는 이름만 기재할 수 있습니다";
        }
        return problem;
    }

    private static @Nullable String listProblem(String key, String value) {
        if (!NAMES.matcher(value)
                .matches()) {
            return key + "에는 서버 호출자의 이름(소문자와 숫자 30자 이하)만 공백으로 나눠 기재하세요. 비밀 값은 기재하지 않습니다";
        }
        List<String> names = names(value);
        if (new HashSet<>(names).size() != names.size()) {
            return key + "에 같은 이름이 두 번 있습니다";
        }
        return null;
    }

    /**
     * 앱 설정의 호출자와 {@code API_CALLERS}의 이름이 같은지. 다르면 비밀 값이나 한도가 없어 서버에서 앱이 시작하지 않으므로 올리기 전에 알린다.
     *
     * @param yaml
     *            {@code application.yaml}의 값(점으로 이은 이름)
     */
    static void checkApp(Map<String, String> values, Map<String, String> yaml, List<String> problems) {
        String written = values.getOrDefault(KEY, "");
        if (listProblem(KEY, written) != null) {
            return;
        }
        Set<String> app = new TreeSet<>();
        for (String key : yaml.keySet()) {
            if (key.startsWith(APP_KEY + ".")) {
                app.add(key.substring(APP_KEY.length() + 1)
                        .split("\\.", 2)[0]);
            }
        }
        Set<String> conf = new TreeSet<>(names(written));
        if (!conf.equals(app)) {
            problems.add(KEY + "(" + shown(conf) + ")가 application.yaml의 " + APP_KEY + "에 있는 호출자(" + shown(app)
                    + ")와 다릅니다. 둘을 같게 수정하세요(다르면 서버에서 앱이 시작하지 않습니다)");
        }
    }

    private static String shown(Set<String> names) {
        return names.isEmpty() ? "없음" : String.join(" ", names);
    }

    private static List<String> names(String value) {
        return Arrays.stream(value.split(" "))
                .filter(name -> !name.isEmpty())
                .toList();
    }
}
