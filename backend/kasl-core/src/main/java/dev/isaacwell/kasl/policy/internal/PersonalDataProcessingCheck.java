package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.retention.RetentionTables;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 사이트 기능이 개인정보를 저장하면서 처리 내용의 선언({@link PersonalDataProcessing})이나 그 문구를 빠뜨렸는지 앱이 시작할 때 본다. 빠진 채로 두면 처리방침에 그 처리가 조용히
 * 빠지고, 관리자는 그것을 알 길이 없다.
 *
 * <p>
 * 볼 수 있는 것만 본다: {@code notHeld}·{@code contentOf}로 선언한 테이블이나 콘텐츠 종류의 테이블에 둔 개인정보, 테이블 없이 외부로 보내기만 하는 개인정보는 찾지 못한다. 거래
 * 기록({@code TradeRecordSource})의 테이블은 판매 행이 이미 적으므로 부르는 쪽이 넘기지 않는다.
 */
public final class PersonalDataProcessingCheck {

    /** 사이트의 테이블이 있는 스키마. 모듈과 코어의 테이블은 자기 행이 처리방침에 있다. */
    private static final String SITE_SCHEMA = "site.";

    /** 코어와 선택 모듈이 등록하는 정보주체의 종류. 처리방침에 자기 행이 있다. */
    private static final Set<String> BUILT_IN_KINDS = Set.of("member", "form-submission", "comment");

    private static final String GUIDE = " docs/recipes/README.md \"처리방침에 처리 내용 선언하기\"";

    private static final String OF = "PersonalDataProcessing.of(\"<기능>\", <근거>, <어떤 사람의 정보>, <닉네임이 표시되는지>, \"site.<기능>.policy\")";

    private static final List<String> TEXTS = List.of("name", "purpose", "items", "retention");

    private static final List<String> NICKNAME_TEXTS = List.of("nickname.audience", "nickname.shown");

    private static final List<String> CHILD_TEXTS = List.of("child.purpose", "child.items", "child.retention");

    private PersonalDataProcessingCheck() {
    }

    /**
     * 문제를 모두 찾는다. 없으면 비어 있다.
     *
     * @param declarations
     *            등록한 선언
     * @param tables
     *            테이블의 보관 성격 선언
     * @param kinds
     *            정보주체의 종류
     * @param messages
     *            문구 사전
     * @param children
     *            만 14세 미만의 가입을 받아 아동용 안내를 공개하는 사이트인지
     */
    public static List<String> findProblems(List<PersonalDataProcessing> declarations, List<RetentionTables> tables,
            List<DataSubjectKind> kinds, MessageSource messages, boolean children) {
        List<String> problems = new ArrayList<>();
        Set<String> keys = new TreeSet<>();
        Set<String> declaredTables = new TreeSet<>();
        Set<String> declaredKinds = new TreeSet<>();
        for (PersonalDataProcessing declaration : declarations) {
            if (!keys.add(declaration.key())) {
                problems.add("이름이 " + declaration.key()
                        + "인 PersonalDataProcessing 빈이 둘 이상입니다: 선언마다 다른 이름을 사용하세요." + GUIDE);
            }
            declaredTables.addAll(declaration.tables());
            declaredKinds.addAll(declaration.subjectTypes());
            missingTexts(problems, declaration, messages, children);
        }
        for (RetentionTables held : tables) {
            if (held.kind() != RetentionTables.Kind.HELD) {
                continue;
            }
            for (String table : held.tables()) {
                if (table.startsWith(SITE_SCHEMA) && !declaredTables.contains(table)) {
                    problems.add("개인정보나 글을 담은 테이블 " + table + "의 처리 내용이 선언되지 않았습니다: 기능의 등록 클래스(…Feature)에 " + OF
                            + ".withTables(\"" + table
                            + "\") 빈을 등록하세요. 등록하면 개인정보 처리방침의 처리 목적·항목 표에 자동으로 들어갑니다." + GUIDE);
                }
            }
        }
        for (DataSubjectKind kind : kinds) {
            if (!BUILT_IN_KINDS.contains(kind.type()) && !declaredKinds.contains(kind.type())) {
                problems.add("정보주체의 종류 " + kind.type() + "의 처리 내용이 선언되지 않았습니다: 기능의 등록 클래스(…Feature)에 " + OF
                        + ".withSubjects(<" + kind.type()
                        + "의 DataSubjectKind 빈>) 빈을 등록하세요. 등록하면 개인정보 처리방침의 처리 목적·항목 표에 자동으로 들어갑니다." + GUIDE);
            }
        }
        return problems;
    }

    private static void missingTexts(List<String> problems, PersonalDataProcessing declaration, MessageSource messages,
            boolean children) {
        List<String> needed = new ArrayList<>(TEXTS);
        if (needsLaw(declaration)) {
            needed.add("law");
        }
        if (declaration.nickname() == MemberNickname.SHOWN_TO_OTHERS) {
            needed.addAll(NICKNAME_TEXTS);
        }
        List<String> missing = missing(needed, declaration, messages);
        if (!missing.isEmpty()) {
            problems.add("개인정보 처리 선언 " + declaration.key() + "의 문구가 없습니다: 사이트의 문구 사전(messages/site/<기능>.properties)에 "
                    + String.join(", ", missing) + "을(를) 한국어로 작성하세요. 이 글이 개인정보 처리방침에 그대로 들어갑니다." + GUIDE);
        }
        List<String> missingChild = children ? missing(CHILD_TEXTS, declaration, messages) : List.of();
        if (!missingChild.isEmpty()) {
            problems.add("개인정보 처리 선언 " + declaration.key()
                    + "에 어린이가 읽는 쉬운 말이 없습니다: 만 14세 미만의 가입을 받는 사이트(kasl.member.under-14=guardian-consent)는 아동용 개인정보 안내에 이 처리도 기재해야 합니다. 사이트의 문구 사전(messages/site/<기능>.properties)에 "
                    + String.join(", ", missingChild) + "을(를) 쉬운 한국어로 작성하세요." + GUIDE);
        }
    }

    private static List<String> missing(List<String> names, PersonalDataProcessing declaration,
            MessageSource messages) {
        return names.stream()
                .filter(name -> SiteProcessingFacts.message(messages, declaration, name) == null)
                .map(name -> declaration.messagePrefix() + "." + name)
                .toList();
    }

    /** 근거 법령을 함께 적어야 하는 선언인지. */
    static boolean needsLaw(PersonalDataProcessing declaration) {
        return declaration.basis() == ProcessingBasis.LEGAL_OBLIGATION;
    }

    /** 설정 {@code kasl.member.under-14}의 값이 보호자 동의를 받고 가입시키는 것인지. 설정 파일은 값의 대소문자와 구분 기호를 가리지 않는다. */
    public static boolean acceptsChildren(@Nullable String under14) {
        return under14 != null && under14.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "")
                .equals("guardianconsent");
    }
}
