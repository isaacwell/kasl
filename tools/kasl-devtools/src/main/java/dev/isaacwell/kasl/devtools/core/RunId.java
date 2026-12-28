package dev.isaacwell.kasl.devtools.core;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Predicate;

/**
 * 이 프로세스(한 번의 실행)의 이름 조각. 같은 PC에서 동시에 도는 검사({@code check all} 대기열의 동시 작업, 다른 작업 트리의 검사)가 컨테이너·볼륨·이미지 이름을 함께 쓰지 않게 이름에
 * 붙인다.
 *
 * <p>
 * 모양은 소문자와 숫자 {@value #LENGTH}글자다: 앞 5글자는 프로세스 번호(PID)의 36진수(0으로 채운다), 끝 1글자는 무작위다. 사이트 코드(소문자로 시작, 소문자·숫자 16글자까지)에도
 * 그대로 붙일 수 있다. 살아 있는 프로세스끼리는 PID가 달라 겹치지 않고, 끝 글자는 PID를 다시 쓴 새 프로세스가 죽은 실행의 남은 이름과 겹치는 일을 줄인다. 이름에서 PID를 다시
 * 읽어({@link #pid(String)}) 그 프로세스가 끝났으면 남은 것으로 보고 지운다({@link #isStale(String)}).
 */
public final class RunId {

    /** 글자 수. */
    public static final int LENGTH = 6;

    private static final int PID_DIGITS = 5;
    private static final String DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz";
    private static final String CURRENT = create(ProcessHandle.current()
            .pid(), new SecureRandom().nextInt(DIGITS.length()));

    private RunId() {
    }

    /** 이 프로세스의 이름 조각(프로세스 안에서는 늘 같다). */
    public static String current() {
        return CURRENT;
    }

    /** PID와 끝 글자(0~35)로 만든다. PID가 36진수 5글자를 넘으면 아래 자리만 쓴다. */
    static String create(long pid, int last) {
        String digits = Long.toString(pid, Character.MAX_RADIX);
        if (digits.length() > PID_DIGITS) {
            digits = digits.substring(digits.length() - PID_DIGITS);
        }
        return "0".repeat(PID_DIGITS - digits.length()) + digits + DIGITS.charAt(last);
    }

    /** 이름 조각에서 PID를 읽는다. 모양이 아니면 비어 있다. */
    public static OptionalLong pid(String id) {
        if (id.length() != LENGTH || !id.chars()
                .allMatch(ch -> DIGITS.indexOf(ch) >= 0)) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(Long.parseLong(id.substring(0, PID_DIGITS), Character.MAX_RADIX));
    }

    /**
     * 그 이름 조각을 만든 실행이 끝났는가(그 PID의 프로세스가 없다). 모양이 아니면 끝났다고 보지 않는다(남의 것일 수 있다). PID를 다시 쓴 다른 프로세스가 살아 있으면 끝나지 않았다고 본다: 다음
     * 실행이 지운다.
     */
    public static boolean isStale(String id) {
        OptionalLong pid = pid(id);
        return pid.isPresent() && ProcessHandle.of(pid.getAsLong())
                .isEmpty();
    }

    /**
     * 이름들 가운데 {@code <접두어><실행 id>…} 모양이고 그 실행이 끝난({@code stale}) 것. 지금 도는 다른 실행의 것은 고르지 않는다.
     *
     * @param stale
     *            실행 id가 끝났는가(보통 {@link #isStale}, 테스트는 바꿔 끼운다)
     */
    public static List<String> staleNames(List<String> names, String prefix, Predicate<String> stale) {
        List<String> found = new ArrayList<>();
        for (String name : names) {
            if (!name.startsWith(prefix) || name.length() < prefix.length() + LENGTH) {
                continue;
            }
            String id = name.substring(prefix.length(), prefix.length() + LENGTH);
            if (pid(id).isPresent() && stale.test(id)) {
                found.add(name);
            }
        }
        return found;
    }
}
