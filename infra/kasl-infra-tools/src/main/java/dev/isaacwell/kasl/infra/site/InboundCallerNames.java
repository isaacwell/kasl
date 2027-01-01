package dev.isaacwell.kasl.infra.site;

import org.jspecify.annotations.Nullable;

/**
 * 비밀 값으로 확인하는 외부 서버(앱의 {@code @InboundCall})의 이름({@code site.conf}의 {@code INBOUND_CALLERS}, 교체 중이면
 * {@code INBOUND_CALLERS_ROTATING}). 서버의 {@code kasl-render}가 이름마다 앱 컨테이너에 비밀 값을 연결한다.
 *
 * <p>
 * 규칙과 알림 문구는 {@link ApiCallerNames}와 같고, 서버의 {@code common.sh}와도 같다(KASL 저장소의 {@code check deploy}가 비교한다). 호출자는 앱의 코드에
 * 선언하고 {@code application.yaml}에는 없으므로 둘의 이름은 비교하지 않는다. 빠진 이름은 앱이 시작할 때 알린다.
 */
public final class InboundCallerNames {

    /** 호출자의 이름. */
    public static final String KEY = "INBOUND_CALLERS";

    /** 비밀 값을 교체하는 중인 호출자의 이름. */
    public static final String ROTATING_KEY = "INBOUND_CALLERS_ROTATING";

    private InboundCallerNames() {
    }

    /**
     * 틀린 이유. 맞으면 {@code null}이다.
     *
     * @param callers
     *            {@code INBOUND_CALLERS}의 값
     * @param rotating
     *            {@code INBOUND_CALLERS_ROTATING}의 값
     */
    public static @Nullable String problem(String callers, String rotating) {
        return ApiCallerNames.problem(KEY, callers, ROTATING_KEY, rotating);
    }
}
