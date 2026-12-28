package dev.isaacwell.kasl.privacy;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체 종류의 "묶음": 전체나 조건에 맞는 사람 모두를 한 번에 고르는 방법. 묶음을 줄 수 있는 종류만 {@link DataSubjectKind#withGroups}로 붙인다(회원, 폼 제출). 화면은
 * {@link #fields()}로 조건 칸을 그리고, 코어는 기준일의 명단({@link #snapshot})을 대장 행에 고정한다. 나중에 가입한 사람이나 조건에 들지 않는 사람의 열람에 보이지 않게 하려는
 * 것이다.
 *
 * <p>
 * 기준일이 과거이면 그날의 상태를 다시 만들 수 없다. 그래서 "지금 남아 있는 기록 가운데 기준일까지 가입·제출한 것"을 돌려준다. 화면이 그 한계와 인원을 보이고 확인받는다.
 */
public interface DataSubjectGroups {

    /**
     * 조건 칸. 모든 칸은 선택이고 비우면 그 조건을 걸지 않는다(모두 비우면 전체).
     */
    List<GroupField> fields();

    /**
     * 기준일의 명단(id).
     *
     * @param condition
     *            칸의 이름과 값(코어가 {@link #fields()}로 검사했다)
     * @param asOf
     *            명단의 기준일(오늘이거나 그 전)
     */
    List<Long> snapshot(GroupCondition condition, LocalDate asOf);

    /** 조건 칸의 종류. */
    enum FieldKind {

        /** 날짜({@code yyyy-MM-dd}). */
        DATE,

        /** 정해진 값 가운데 하나. */
        SELECT,

        /** 글. */
        TEXT
    }

    /**
     * 조건 칸 하나.
     *
     * @param name
     *            칸의 이름(영문 소문자로 시작, 영문·숫자)
     * @param labelKey
     *            이름표의 메시지 키
     * @param kind
     *            칸의 종류
     * @param options
     *            {@link FieldKind#SELECT}의 값들. 다른 종류는 빈 목록
     */
    record GroupField(String name, String labelKey, FieldKind kind, List<Option> options) {

        /** 목록을 고칠 수 없게 복사하고 이름을 검사한다. */
        public GroupField {
            if (!name.matches("[a-z][A-Za-z0-9]{0,49}")) {
                throw new IllegalArgumentException("조건 입력란의 이름이 규칙에 맞지 않습니다: " + name);
            }
            options = List.copyOf(options);
        }

        /** 날짜 칸. */
        public static GroupField date(String name, String labelKey) {
            return new GroupField(name, labelKey, FieldKind.DATE, List.of());
        }

        /** 고르는 칸. */
        public static GroupField select(String name, String labelKey, List<Option> options) {
            return new GroupField(name, labelKey, FieldKind.SELECT, options);
        }
    }

    /**
     * 고르는 칸의 값 하나.
     *
     * @param value
     *            값
     * @param labelKey
     *            이름표의 메시지 키. 메시지가 없으면 이 글을 그대로 보인다
     */
    record Option(String value, String labelKey) {
    }

    /**
     * 조건의 값.
     *
     * @param values
     *            칸의 이름과 값. 비운 칸은 없다
     */
    record GroupCondition(Map<String, String> values) {

        /** 고칠 수 없게 복사한다. */
        public GroupCondition {
            values = Map.copyOf(values);
        }

        /** 그 칸의 글. */
        public Optional<String> text(String name) {
            return Optional.ofNullable(values.get(name));
        }

        /** 그 칸의 날짜. */
        public Optional<LocalDate> date(String name) {
            return text(name).map(LocalDate::parse);
        }

        /** 그 칸의 글. 없으면 {@code null}. */
        public @Nullable String textOrNull(String name) {
            return values.get(name);
        }
    }
}
