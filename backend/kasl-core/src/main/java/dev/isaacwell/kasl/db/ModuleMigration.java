package dev.isaacwell.kasl.db;

import java.util.regex.Pattern;

/**
 * 선택 모듈이 자기 스키마 변경을 등록하는 SPI.
 *
 * <p>
 * 모듈은 구현 클래스를 {@code META-INF/spring.factories}에 {@code dev.isaacwell.kasl.db.ModuleMigration} 키로 등록한다. 빈이 아니라 파일로 등록하는
 * 이유는 {@code migrate} 모드가 사이트의 빈을 하나도 만들지 않고 실행되기 때문이다.
 *
 * <p>
 * 이름이 {@code board}이면 변경 파일은 {@code classpath:db/kasl-board}, 이력 테이블은 {@code kasl.schema_history_board}다. 테이블은
 * {@code kasl} 스키마에 둔다. 모듈은 코어 테이블을 참조할 수 있고 코어는 모듈 테이블을 참조하지 않는다.
 *
 * <p>
 * KASL의 모듈이 아니라 사이트 쪽 기능의 묶음(데모 사이트의 견본)이면 {@link #schema()}를 {@link KaslSchema#SITE}로 정한다. 테이블과 이력 테이블을 {@code site}
 * 스키마에 두고, 켠 선택 모듈로 세지 않는다. 보통의 사이트는 이 등록을 쓰지 않고 {@code db/site}에 배포한 순서대로 쌓는다.
 */
public interface ModuleMigration {

    /** 모듈 이름으로 쓸 수 있는 모양. 테이블 이름과 폴더 이름에 그대로 들어간다. */
    Pattern NAME_PATTERN = Pattern.compile("[a-z][a-z0-9_]{0,30}");

    /**
     * 모듈 이름. 소문자로 시작하고 소문자·숫자·밑줄만 쓴다(예: {@code board}).
     */
    String name();

    /**
     * 실행 순서. 작은 값이 먼저 실행된다. 다른 모듈의 테이블을 참조하는 모듈은 그 모듈보다 큰 값을 준다. 값이 같으면 이름 순서다.
     */
    int order();

    /**
     * 변경 파일의 클래스패스 위치.
     */
    default String location() {
        return KaslSchema.CORE_LOCATION + "-" + name();
    }

    /**
     * 테이블과 이력 테이블을 두는 스키마: {@link KaslSchema#KASL}(기본)이나 {@link KaslSchema#SITE}. 변경 파일에서 스키마를 적지 않은 이름도 이 스키마를 가리킨다.
     */
    default String schema() {
        return KaslSchema.KASL;
    }

    /**
     * 이력 테이블 이름({@link #schema()} 스키마). {@code schema_history_}로 시작해야 테이블의 보관 성격 검사가 이력 테이블로 안다.
     */
    default String historyTable() {
        return KaslSchema.CORE_HISTORY_TABLE + "_" + name();
    }

    /**
     * 이 클래스패스에서 적용할지. 다른 선택 모듈과 함께 있을 때만 필요한 스키마(예: 댓글 모듈의 회원 연결 {@code comment_member}는 회원 모듈이 있을 때만)를 따로 등록하고 여기서
     * 거른다. 기본은 참이다.
     */
    default boolean enabled() {
        return true;
    }

    /**
     * 이름과 순서만으로 등록 정보를 만든다. 테스트와 간단한 모듈이 쓴다.
     */
    static ModuleMigration of(String name, int order) {
        return new ModuleMigration() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public int order() {
                return order;
            }
        };
    }
}
