package dev.isaacwell.kasl.autoconfigure;

/**
 * 실행 환경({@code kasl.environment}).
 *
 * <p>
 * 운영에서만 꼭 있어야 하는 설정(다시 적용 기록 폴더, 감사 로그 내보내기 폴더)을 가르는 기준이다. 기본값은 {@link #PRODUCTION}이다. 설정을 빠뜨린 운영 서버가 기록 없이 도는 대신 시작하지
 * 않게 하려는 것이다. 개발 PC와 테스트는 {@code development}를 명시한다.
 */
public enum KaslEnvironment {

    /** 개발 PC와 테스트. 서버 폴더가 없으면 그 기능(파일 기록)을 건너뛴다. */
    DEVELOPMENT,

    /** 운영과 스테이징. 서버 폴더 설정이 없거나 폴더가 없으면 시작하지 않는다. */
    PRODUCTION
}
