package dev.isaacwell.kasl.status;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 서버 작업의 상태. 앞의 넷은 결과 파일의 {@code result} 값이고, {@link #UNREADABLE}은 앱이 파일을 읽지 못했을 때 붙인다.
 */
@ModuleApi
public enum HostJobState {

    /** 실행 중. 작업이 시작할 때 먼저 쓴다. */
    RUNNING,

    /** 성공. */
    OK,

    /** 실패. */
    FAILED,

    /** 작업이 스스로 결과를 거부했다(예: 국내 IP 목록의 변화 폭이 커서 적용하지 않음). */
    REJECTED,

    /** 파일을 읽을 수 없거나 형식 정의에 맞지 않는다. 그 자체가 알릴 일이다. */
    UNREADABLE
}
