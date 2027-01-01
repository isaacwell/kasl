package org.example.demo;

import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;

/**
 * 견본의 스키마 변경 등록. {@code META-INF/spring.factories}에 적혀 있어 {@code migrate} 모드가 빈 없이 찾는다.
 *
 * <p>
 * 견본은 서로 다른 기능이고 배포한 순서로 이어진 것이 아니라서, 버전 번호가 아니라 이름으로 나눈다: 견본마다 변경 파일의 폴더({@code db/example-post})와 이력 테이블
 * ({@code site.schema_history_example_post})이 따로 있고 버전은 저마다 {@code V1}부터다.
 *
 * <p>
 * 사이트는 이렇게 나누지 않는다. 배포한 순서대로 {@code db/site}에 하나로 쌓고({@code V1}, {@code V2} …), {@code ./kasl new feature}가 견본의
 * {@code V1}을 사이트의 다음 번호로 복사한다.
 */
public final class SampleMigrations {

    /** 첫 견본의 실행 순서. KASL의 선택 모듈이 모두 끝난 뒤다: 견본은 모듈의 테이블을 참조할 수 있다. */
    private static final int FIRST_ORDER = 1000;

    private SampleMigrations() {
    }

    /** 견본 하나. */
    public abstract static class Sample implements ModuleMigration {

        private final String feature;

        private final int order;

        /**
         * @param feature
         *            기능 이름({@code example-post}). 변경 파일의 폴더 이름이다
         */
        Sample(String feature, int order) {
            this.feature = feature;
            this.order = order;
        }

        @Override
        public String name() {
            return feature.replace('-', '_');
        }

        @Override
        public int order() {
            return order;
        }

        @Override
        public String location() {
            return "db/" + feature;
        }

        @Override
        public String schema() {
            return KaslSchema.SITE;
        }
    }

    /** 게시물형 견본. */
    public static final class ExamplePost extends Sample {

        public ExamplePost() {
            super("example-post", FIRST_ORDER);
        }
    }

    /** 정렬 목록형 견본. */
    public static final class ExampleOrdered extends Sample {

        public ExampleOrdered() {
            super("example-ordered", FIRST_ORDER + 10);
        }
    }

    /** 단일 페이지형 견본. */
    public static final class ExamplePage extends Sample {

        public ExamplePage() {
            super("example-page", FIRST_ORDER + 20);
        }
    }

    /** 회원 글 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 돈다. */
    public static final class MemberPost extends Sample {

        public MemberPost() {
            super("member-post", FIRST_ORDER + 30);
        }
    }

    /** 주문 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 돈다. */
    public static final class SampleOrder extends Sample {

        public SampleOrder() {
            super("sample-order", FIRST_ORDER + 40);
        }
    }

    /** 비회원 투표 견본. */
    public static final class HelpfulVote extends Sample {

        public HelpfulVote() {
            super("helpful-vote", FIRST_ORDER + 50);
        }
    }

    /** 세미나 참가 신청 견본의 정원. */
    public static final class Seminar extends Sample {

        public Seminar() {
            super("seminar", FIRST_ORDER + 60);
        }
    }

    /** 모임방 출입 번호 견본. */
    public static final class ClubRoom extends Sample {

        public ClubRoom() {
            super("club-room", FIRST_ORDER + 70);
        }
    }

    /** 회원 부가 정보 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 돈다. */
    public static final class ClubProfile extends Sample {

        public ClubProfile() {
            super("club-profile", FIRST_ORDER + 80);
        }
    }

    /** 동호회 등급 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 돈다. */
    public static final class ClubGrade extends Sample {

        public ClubGrade() {
            super("club-grade", FIRST_ORDER + 90);
        }
    }

    /** 제휴사의 방문 접수 견본. */
    public static final class PartnerVisit extends Sample {

        public PartnerVisit() {
            super("partner-visit", FIRST_ORDER + 100);
        }
    }

    /** 회원 이야기 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 돈다. */
    public static final class OpenPost extends Sample {

        public OpenPost() {
            super("open-post", FIRST_ORDER + 110);
        }
    }

    /** 상점 견본. {@code kasl.member}를 참조하므로 회원 모듈 뒤에 실행한다. */
    public static final class Shop extends Sample {

        public Shop() {
            super("shop", FIRST_ORDER + 120);
        }
    }
}
