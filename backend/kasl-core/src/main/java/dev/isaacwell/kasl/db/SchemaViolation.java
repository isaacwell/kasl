package dev.isaacwell.kasl.db;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 스키마 검사에서 찾은 위반 하나.
 *
 * @param rule
 *            어긴 규칙
 * @param object
 *            위반한 객체(스키마 이름을 붙인 함수·테이블·열 이름 등)
 * @param message
 *            개발자용 설명
 */
@ModuleApi
public record SchemaViolation(Rule rule, String object, String message) {

    /**
     * 검사 규칙.
     */
    public enum Rule {

        /** {@code SECURITY DEFINER} 함수에 {@code search_path} 설정이 없거나 {@code pg_temp}로 끝나지 않는다. */
        SECURITY_DEFINER_SEARCH_PATH,

        /** {@code app}이 객체를 만들 수 있는 스키마나 DB 권한이 있다. */
        APP_CAN_CREATE,

        /** {@code app}이 감사 테이블을 고치거나 지울 수 있다. */
        AUDIT_TABLE_MUTABLE,

        /** {@code app}이 감사 테이블의 {@code id}나 {@code occurred_at}을 직접 넣을 수 있다. */
        AUDIT_COLUMN_INSERTABLE,

        /**
         * 덤프에서 빼지 않은 테이블·시퀀스나 스키마를 {@code backup}이 읽지 못한다: 덤프가 실패한다. 새 테이블에 권한이 빠졌다.
         */
        BACKUP_CANNOT_READ,

        /**
         * 덤프에서 빼는 테이블을 {@code backup}이 읽을 수 있다: 세션 테이블이 목록에 없거나, 목록의 테이블에 SELECT가 있거나, {@code backup}이 모든 테이블을 읽는
         * 역할({@code pg_read_all_data})이나 특권을 갖고 있다.
         */
        BACKUP_CAN_READ_EXCLUDED,

        /** 덤프에서 빼는 테이블을 {@code backup}이 잠글 수 없다({@code MAINTAIN} 없음): 구조만 담는 덤프도 실패한다. */
        BACKUP_CANNOT_LOCK_EXCLUDED,

        /**
         * 덤프에서 빼는 테이블의 목록이 지켜지지 않는다: {@code app}이나 {@code ops}가 목록을 고칠 수 있거나, 목록에 뺄 수 없는 테이블이 있다.
         */
        BACKUP_EXCLUSION_UNPROTECTED,

        /**
         * 보존 스키마({@code kasl_retained})를 {@code backup}이 읽지 못하거나 그 테이블이 덤프에서 빠진다: 복원하면 법령·영장 때문에 보관한 사본이 사라진다. 보존 스키마가
         * 없어도(부트스트랩 SQL을 다시 실행하지 않았다) 여기에 든다.
         */
        RETAINED_BACKUP_UNREADABLE,

        /**
         * 보존 스키마 밖의 스키마나 테이블·뷰·시퀀스를 {@code ops}가 읽지 못한다. 스키마 목록은 카탈로그에서 세므로 새 스키마·새 테이블에 권한이 빠지면 걸린다.
         */
        OPS_CANNOT_READ,

        /**
         * {@code ops}가 보존 스키마에 닿는다: 스키마나 테이블·열·시퀀스의 권한이 있거나, 모든 데이터를 읽고 쓰는 역할({@code pg_read_all_data},
         * {@code pg_write_all_data})이나 특권(superuser, {@code BYPASSRLS}), {@code app}·{@code backup}·{@code migrator}의
         * 구성원이다.
         */
        OPS_CAN_READ_RETAINED,

        /**
         * {@code ops}가 보존 스키마 밖의 데이터를 고칠 수 있다: 테이블(열 하나라도)의 쓰기, 시퀀스의 사용, 함수의 실행, 스키마의 {@code CREATE}. 직접 접속은 읽기만 한다.
         */
        OPS_CAN_WRITE,

        /** 사이트의 테이블이 {@code kasl.member (id)} 밖의 KASL 테이블을 외래 키로 가리킨다: 다음 버전의 스키마 변경이 실패할 수 있다. */
        SITE_FOREIGN_KEY,

        /** 외래 키의 열로 시작하는 인덱스가 없다: 가리키는 행을 지우거나 키를 고칠 때마다 그 테이블을 처음부터 끝까지 읽는다. */
        FOREIGN_KEY_WITHOUT_INDEX
    }
}
