package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체의 종류. 제공 대장의 대상, 정보주체 요구의 기록 고르기, 유출 통지와 감사 로그의 사람 고르기가 같은 종류를 쓴다. 빈으로 등록하면 화면의 종류 목록에 나온다. 회원 모듈이
 * {@code member}, 코어가 {@code form-submission}, 댓글 모듈이 {@code comment}(비회원 댓글)를 등록한다. 사이트 기능의 자료(상담 신청 등)도 같은 방법으로 더한다.
 *
 * <p>
 * 찾는 방법({@link DataSubjectSearch}), 파기 확인({@link SubjectExistence}), 세는 방법({@link SubjectCount}) 없이는 만들 수 없다(팩토리의 필수
 * 인자): 화면은 번호를 직접 받지 않고, 원천이 파기되면 코어의 밤 작업이 연결을 지우고, 이 사이트가 개인정보를 보관하는 사람의 수에 빠지는 종류가 없다. 묶음을 줄 수 있는 종류만
 * {@link #withGroups}를 붙인다. 이름이 겹치거나 표시 이름의 문구가 없거나 SQL이 돌지 않으면 웹 앱이 시작하지 않는다.
 *
 * <pre>
 * &#64;Bean
 * DataSubjectKind counselDataSubjectKind(JdbcClient jdbc) {
 *     return DataSubjectKind.of("counsel", "site.counsel.name",
 *             DataSubjectSearch.sql(jdbc, CounselRepository.SUBJECT_SEARCH_SQL,
 *                     CounselRepository.SUBJECT_DESCRIBE_SQL),
 *             SubjectExistence.table(jdbc, "site.counsel"),
 *             SubjectCount.records(jdbc, "SELECT count(*) FROM site.counsel"));
 * }
 * </pre>
 */
public final class DataSubjectKind {

    private final String type;

    private final String labelKey;

    private final DataSubjectSearch search;

    private final SubjectExistence existence;

    private final SubjectCount count;

    private final @Nullable DataSubjectGroups groups;

    private final @Nullable ProvisionConsentCheck consents;

    private DataSubjectKind(String type, String labelKey, DataSubjectSearch search, SubjectExistence existence,
            SubjectCount count, @Nullable DataSubjectGroups groups, @Nullable ProvisionConsentCheck consents) {
        if (!type.matches("[a-z][a-z0-9-]{0,49}")) {
            throw new IllegalArgumentException("정보주체 종류의 이름이 규칙에 맞지 않습니다: " + type);
        }
        this.type = type;
        this.labelKey = labelKey;
        this.search = search;
        this.existence = existence;
        this.count = count;
        this.groups = groups;
        this.consents = consents;
    }

    /**
     * 종류를 만든다.
     *
     * @param type
     *            종류의 이름. 정보주체 참조의 앞부분({@code member:42}의 {@code member})이다. 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다(50자까지)
     * @param labelKey
     *            표시 이름의 메시지 키
     * @param search
     *            찾는 방법
     * @param existence
     *            파기된 기록을 알려 주는 곳
     * @param count
     *            지금 보관하는 기록을 세는 방법
     */
    public static DataSubjectKind of(String type, String labelKey, DataSubjectSearch search,
            SubjectExistence existence, SubjectCount count) {
        return new DataSubjectKind(type, labelKey, search, existence, count, null, null);
    }

    /**
     * 묶음(전체·조건)으로도 고를 수 있는 종류로 만든다. 돌려받은 종류를 빈으로 등록한다.
     */
    public DataSubjectKind withGroups(DataSubjectGroups groups) {
        return new DataSubjectKind(type, labelKey, search, existence, count, groups, consents);
    }

    /**
     * 제공 동의의 기록을 이 사이트 안에 두는 종류로 만든다. 이 종류의 사람에게서 목록 항목마다 제공 동의를 받는 모듈이 붙인다(회원 모듈). 돌려받은 종류를 빈으로 등록한다. 사이트는 부르지 않는다: 동의
     * 항목을 받는 화면이 회원 모듈에만 있어, 붙이기만 하면 동의 없이 제공하게 된다.
     */
    @ModuleApi
    public DataSubjectKind withConsents(ProvisionConsentCheck consents) {
        return new DataSubjectKind(type, labelKey, search, existence, count, groups, consents);
    }

    /** 종류의 이름. */
    public String type() {
        return type;
    }

    /** 표시 이름의 메시지 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 찾는 방법. */
    public DataSubjectSearch search() {
        return search;
    }

    /** 파기된 기록을 알려 주는 곳. */
    public SubjectExistence existence() {
        return existence;
    }

    /** 지금 보관하는 기록을 세는 방법. */
    public SubjectCount count() {
        return count;
    }

    /** 묶음. 묶음을 줄 수 없는 종류는 비어 있다. */
    public Optional<DataSubjectGroups> groups() {
        return Optional.ofNullable(groups);
    }

    /** 제공 동의를 확인하는 자리. 동의 기록을 사이트 안에 두지 않는 종류는 비어 있다. */
    @ModuleApi
    public Optional<ProvisionConsentCheck> consents() {
        return Optional.ofNullable(consents);
    }

    /** 그 기록의 정보주체 참조({@code <종류>:<id>}). */
    public String ref(long id) {
        return type + ":" + id;
    }

    @Override
    public String toString() {
        return "DataSubjectKind[" + type + "]";
    }
}
