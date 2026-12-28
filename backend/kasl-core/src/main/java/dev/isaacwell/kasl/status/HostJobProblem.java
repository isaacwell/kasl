package dev.isaacwell.kasl.status;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;

/**
 * 서버 작업의 문제 종류 ({@link HostJobAlerts}).
 */
@ModuleApi
public enum HostJobProblem {

    /** 결과가 실패({@code failed})나 거부({@code rejected})다. */
    FAILED("failed"),

    /** 다음 결과가 나와야 하는 시각({@code next_expected_by})이 지났다. "26시간 넘게 성공 없음"은 작업이 이 시각으로 알린다. */
    OVERDUE("overdue"),

    /** 결과 파일을 읽을 수 없거나 형식에 맞지 않는다. */
    UNREADABLE("unreadable"),

    /** 권장 인프라가 맡는 작업인데 결과 파일이 26시간 넘게 없다. */
    MISSING("missing");

    private final String code;

    HostJobProblem(String code) {
        this.code = code;
    }

    /** 메시지 키와 감사 로그에 쓰는 이름. */
    public String code() {
        return code;
    }
}
