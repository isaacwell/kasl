package dev.isaacwell.kasl.autoconfigure;

/**
 * 실행 모드 ({@code kasl.mode}).
 */
public enum KaslMode {

    /** 웹 서버와 예약 작업. {@code app} DB 계정으로 실행하고 스키마를 바꾸지 않는다. */
    APP,

    /** 웹 서버 없이 스키마 변경만 실행하고 끝난다. {@code migrator} DB 계정을 쓴다. */
    MIGRATE,

    /**
     * 웹 서버 없이 실패한 스키마 변경의 뒷정리(이력의 실패 행, 그 파일이 남긴 쓸 수 없는 색인)만 하고 끝난다({@code --kasl.mode=migrate-repair}).
     * {@code migrator} DB 계정을 쓴다. 서버에서는 {@code kasl-cmd <사이트> migrate-repair}로 부른다.
     */
    MIGRATE_REPAIR,

    /**
     * 웹 서버와 예약 작업 없이 사이트 앱의 컨텍스트를 띄워 조건 평가 보고(켜진 모듈, 덮어쓴 빈, {@code kasl.*} 속성의 출처)를 표준 출력에 JSON 줄로 찍고 끝난다
     * ({@code --kasl.mode=conditions}). 앱과 같은 DB 설정을 쓴다(개발용 DB). 사이트에서는 {@code ./kasl site conditions}가 부른다.
     */
    CONDITIONS
}
