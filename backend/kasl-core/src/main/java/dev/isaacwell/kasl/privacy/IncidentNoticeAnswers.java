package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 유출 통지문을 만드는 질문의 답. 사고 기록과 처리방침에 있는 것은 묻지 않으므로 여기에 없다. 답하지 않은 질문은 비어 있고, 통지문에는 "아직 확인하지 못했다"로 적힌다(시행령 제39조 ②).
 *
 * @param incidentType
 *            어떤 사고인지(유출·분실·도난·위조 등). 꼭 고른다. 통지문의 제목과 문장이 이것을 따른다
 * @param leakedItems
 *            유출 대상마다 유출된 개인정보의 항목. 답하지 않은 대상은 없다
 * @param passwordState
 *            비밀번호가 어떤 상태로 유출됐는지. 항목에 비밀번호가 있을 때만 쓴다
 * @param whenAndHow
 *            유출된 시점과 경위(정보주체가 읽을 글)
 * @param whenAndHowUnknown
 *            시점과 경위를 아직 확인하지 못했다고 골랐는지
 * @param measures
 *            지금까지 한 대응조치
 * @param measuresOther
 *            그 밖의 조치
 * @param remedy
 *            피해 구제를 위해 따로 마련한 절차
 * @param contact
 *            피해 신고를 받는 부서와 연락처. 처리방침의 연락처가 모자랄 때만 쓴다
 * @param update
 *            추가 통지: 더 확인된 내용이나 바로잡는 내용
 * @param notLeakedHow
 *            유출이 아님 통지: 확인한 방법
 */
@ModuleApi
public record IncidentNoticeAnswers(@Nullable IncidentType incidentType, Map<Group, LeakedItemsAnswer> leakedItems,
        @Nullable PasswordState passwordState, @Nullable String whenAndHow, boolean whenAndHowUnknown,
        List<Measure> measures, @Nullable String measuresOther, @Nullable String remedy,
        @Nullable Contact contact, @Nullable String update, @Nullable String notLeakedHow) {

    /** 아무것도 답하지 않은 것. */
    public static final IncidentNoticeAnswers EMPTY = new IncidentNoticeAnswers(null, Map.of(), null, null,
            false, List.of(), null, null, null, null, null);

    /** 글의 앞뒤 공백을 떼고, 요청에 없는 목록은 빈 목록으로 맞춘다. */
    public IncidentNoticeAnswers {
        leakedItems = leakedItems == null || leakedItems.isEmpty() ? Map.of() : new EnumMap<>(leakedItems);
        whenAndHow = whenAndHowUnknown ? null : IncidentNoticeBlocks.clean(whenAndHow);
        measures = measures == null
                ? List.of()
                : measures.stream()
                        .distinct()
                        .sorted()
                        .toList();
        measuresOther = IncidentNoticeBlocks.clean(measuresOther);
        remedy = IncidentNoticeBlocks.clean(remedy);
        update = IncidentNoticeBlocks.clean(update);
        notLeakedHow = IncidentNoticeBlocks.clean(notLeakedHow);
    }

    /**
     * 그 유출 대상의 항목 답. "첫 번째 유출 대상과 같음"이면 첫 번째 대상의 답이다.
     *
     * @param group
     *            유출 대상
     * @param groups
     *            사고의 유출 대상(적은 순서)
     */
    public LeakedItemsAnswer items(Group group, List<Group> groups) {
        LeakedItemsAnswer answer = leakedItems.getOrDefault(group, LeakedItemsAnswer.EMPTY);
        if (answer.sameAsFirst() && !groups.isEmpty()) {
            LeakedItemsAnswer first = leakedItems.getOrDefault(groups.getFirst(), LeakedItemsAnswer.EMPTY);
            return first.sameAsFirst() ? LeakedItemsAnswer.EMPTY : first;
        }
        return answer.sameAsFirst() ? LeakedItemsAnswer.EMPTY : answer;
    }

    /** 고유식별정보(시행령 제19조)를 고른 유출 대상이 있는지. */
    public boolean uniqueIdentifierLeaked() {
        return leakedItems.values()
                .stream()
                .anyMatch(answer -> answer.items()
                        .stream()
                        .anyMatch(LeakedItem::uniqueIdentifier));
    }

    /**
     * 한 유출 대상의 항목.
     *
     * @param items
     *            고른 항목
     * @param others
     *            선택지에 없는 항목의 이름(통지문에 그대로 적는다). 개인의 값은 적지 않는다
     * @param sameAsFirst
     *            첫 번째 유출 대상과 같은지. 참이면 앞의 두 값은 비어 있다
     */
    public record LeakedItemsAnswer(List<LeakedItem> items, List<String> others, boolean sameAsFirst) {

        /** 답하지 않은 것. */
        public static final LeakedItemsAnswer EMPTY = new LeakedItemsAnswer(List.of(), List.of(), false);

        /** 항목을 선택지의 순서로 맞추고 빈 줄을 뺀다. */
        public LeakedItemsAnswer {
            items = items == null || sameAsFirst
                    ? List.of()
                    : items.stream()
                            .distinct()
                            .sorted()
                            .toList();
            others = others == null || sameAsFirst
                    ? List.of()
                    : others.stream()
                            .map(String::strip)
                            .filter(line -> !line.isEmpty())
                            .distinct()
                            .toList();
        }

        /** 이 항목을 골랐는지. */
        public boolean has(LeakedItem item) {
            return items.contains(item);
        }

        /** 통지문에 나열할 항목이 하나도 없는지(답하지 않았거나 "아직 확인하지 못함"). */
        public boolean unknown() {
            return others.isEmpty() && items.stream()
                    .noneMatch(LeakedItem::listed);
        }
    }

    /** 통지문에 적을 사고의 유형. 고르지 않았으면 유출로 적는다(고르기 전에는 보내지 못한다). */
    public IncidentType type() {
        return incidentType == null ? IncidentType.LEAK : incidentType;
    }

    /**
     * 사고의 유형. 법은 분실·도난·유출·위조·변조·훼손을 "유출등"으로 묶고(제23조 ②), 통지와 신고(제34조 ①·②·④)가 모두 "유출등"을 대상으로 하므로 어느 유형이든 알려야 한다.
     */
    public enum IncidentType {

        /** 유출. */
        LEAK,

        /** 분실. */
        LOSS,

        /** 도난. */
        THEFT,

        /** 위조·변조·훼손. */
        DAMAGE
    }

    /**
     * 유출된 개인정보의 항목. 전화번호는 하나로 뭉뚱그리지 않고 셋으로 나눈다(유출대응안내서(2026.9) 35쪽의 잘못된 사례).
     */
    public enum LeakedItem {

        /** 이름. */
        NAME,

        /** 아이디. */
        LOGIN_ID,

        /** 닉네임. */
        NICKNAME,

        /** 이메일 주소. */
        EMAIL,

        /** 비밀번호. */
        PASSWORD,

        /** 휴대전화번호. */
        MOBILE,

        /** 집 전화번호. */
        HOME_PHONE,

        /** 회사 전화번호. */
        WORK_PHONE,

        /** 생년월일. */
        BIRTH_DATE,

        /** 주소. */
        ADDRESS,

        /** 문의·신청에 적은 내용. */
        INQUIRY,

        /** 문의·신청에 첨부한 파일. */
        ATTACHMENT,

        /** 비공개로 쓴 글이나 댓글. */
        COMMENT,

        /** 접속 IP 주소. */
        IP,

        /** 주민등록번호. */
        RRN,

        /** 여권번호. */
        PASSPORT,

        /** 운전면허번호. */
        DRIVER_LICENSE,

        /** 외국인등록번호. */
        ALIEN_REGISTRATION,

        /** 계좌번호. */
        BANK_ACCOUNT,

        /** 신용카드번호. */
        CARD,

        /** 다른 항목이 더 있는지 아직 확인 중. */
        MORE_UNKNOWN,

        /** 아직 확인하지 못함. */
        UNKNOWN;

        /** 통지문에 나열하는 항목인지. */
        public boolean listed() {
            return this != MORE_UNKNOWN && this != UNKNOWN;
        }

        /** 고유식별정보인지(시행령 제19조). */
        public boolean uniqueIdentifier() {
            return this == RRN || this == PASSPORT || this == DRIVER_LICENSE || this == ALIEN_REGISTRATION;
        }
    }

    /** 비밀번호가 유출된 상태. */
    public enum PasswordState {

        /** 일방향으로 암호화된 값. */
        HASHED,

        /** 암호화되지 않은 비밀번호. */
        PLAIN,

        /** 아직 확인하지 못함. */
        UNKNOWN
    }

    /** 지금까지 한 대응조치. */
    public enum Measure {

        /** 유출 경로를 차단함. */
        BLOCKED,

        /** 취약점이나 설정을 고침. */
        PATCHED,

        /** 유출된 정보를 회수하거나 삭제를 요청함. */
        RETRIEVED,

        /** 유출된 정보가 삭제된 것을 확인함. */
        DELETED_CONFIRMED,

        /** 대상 계정의 비밀번호를 초기화함. */
        PASSWORD_RESET,

        /** 대상 계정의 로그인을 모두 종료함. */
        SESSIONS_ENDED,

        /** 수사기관에 신고함. */
        POLICE,

        /** 아직 조치를 시작하지 못했고 확인하는 중. */
        NONE_YET
    }

    /**
     * 피해 신고를 받는 부서와 연락처.
     *
     * @param department
     *            부서
     * @param phone
     *            전화번호
     * @param email
     *            이메일
     */
    public record Contact(@Nullable String department, @Nullable String phone, @Nullable String email) {

        /** 글의 앞뒤 공백을 떼고 빈 글을 없앤다. */
        public Contact {
            department = IncidentNoticeBlocks.clean(department);
            phone = IncidentNoticeBlocks.clean(phone);
            email = IncidentNoticeBlocks.clean(email);
        }
    }
}
