package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.core.ConflictException;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.support.DefaultMessageSourceResolvable;

/**
 * 신고가 처리 중인 동안 내용을 고치지 못하게 하는 확인. 관리자의 판단과 방송미디어통신심의위원회 심의 요청에 쓸 내용이 처리 중에 바뀌지 않게 한다: 고치는 사람이 작성자 본인이든 관리자든 같다.
 *
 * <p>
 * 신고를 받는 기능은 내용을 고치는 <b>모든 경로</b>에서 대상 행을 잠근 뒤, 덮어쓰기 전에 {@link #check}를 부른다. 처리 중인 신고(접수, 차단: 임시조치·즉시 차단·심의 중)가 있으면
 * 409({@value #CODE})다. 그 종류의 {@link ReportTarget#editPolicy()}는 {@link ReportEditPolicy#guarded()}여야 한다. 관리자 화면은 수정
 * 단추를 누르기 전에 알도록 조회 응답에 {@link #blockingReportId}의 값을 싣는다({@code purgeCheck}와 같은 방식).
 *
 * <p>
 * 내용을 바꾸지 않는 관리 동작(승인, 가림, 삭제, 신고 조치)은 이 확인을 거치지 않는다. 신고 접수와 수정이 같은 순간에 겹치면 고친 뒤의 글에 신고가 남을 수 있다(신고보다 수정이 먼저인 경우와 같다).
 */
public final class ReportEdits {

    /** 409 응답의 {@code code}. */
    public static final String CODE = "under-report";

    /** 작성자 본인에게 보이는 문구의 메시지 키. 신고 때문에 고칠 수 없다는 이유를 알린다. 자리 값은 종류의 이름이다. */
    public static final String AUTHOR_MESSAGE_KEY = "kasl.report.error.edit-author";

    /** 관리자에게 보이는 문구의 메시지 키. 할 일(신고를 먼저 처리)과 신고 상세 링크는 화면이 덧붙인다. */
    public static final String ADMIN_MESSAGE_KEY = "kasl.report.error.edit-admin";

    /** 종류 이름을 모를 때 쓰는 메시지 키("글"). */
    static final String FALLBACK_NAME_KEY = "kasl.report.edit.target";

    private final ReportLookup lookup;

    ReportEdits(ReportLookup lookup) {
        this.lookup = lookup;
    }

    /**
     * 고치는 사람.
     */
    public enum Editor {
        /** 작성자 본인(회원, 비밀번호를 아는 비회원). */
        AUTHOR,
        /** 관리자. */
        ADMIN
    }

    /**
     * 그 글을 지금 고쳐도 되는지 본다. 처리 중인 신고가 있으면 {@link Blocked}(409)를 던진다. 대상 행을 잠근 트랜잭션 안에서, 내용을 덮어쓰기 전에 부른다.
     *
     * @param target
     *            신고 대상(종류 이름이 아니라 등록한 빈)
     * @param targetId
     *            글의 id
     * @param editor
     *            고치는 사람. 문구가 달라진다
     * @throws IllegalStateException
     *             그 종류가 {@link ReportEditPolicy#notEditable}로 고치는 경로가 없다고 밝혔다
     */
    public void check(ReportTarget target, long targetId, Editor editor) {
        Optional<Long> reportId = blockingReportId(target, targetId);
        if (reportId.isEmpty()) {
            return;
        }
        throw switch (editor) {
            case AUTHOR -> new Blocked(AUTHOR_MESSAGE_KEY, Map.of(), typeName(target));
            case ADMIN -> new Blocked(ADMIN_MESSAGE_KEY, Map.of("reportId", reportId.get()));
        };
    }

    /**
     * 그 글을 지금 고칠 수 없게 하는 처리 중인 신고의 id(여럿이면 가장 최근 것). 없으면 빈 값이다. 관리자 화면의 조회 응답에 실어 수정 단추를 누르기 전에 알리고 신고 상세로 잇는다.
     *
     * @param target
     *            신고 대상
     * @param targetId
     *            글의 id
     * @throws IllegalStateException
     *             그 종류가 {@link ReportEditPolicy#notEditable}로 고치는 경로가 없다고 밝혔다
     */
    public Optional<Long> blockingReportId(ReportTarget target, long targetId) {
        if (target.editPolicy() instanceof ReportEditPolicy.NotEditable notEditable) {
            throw new IllegalStateException("신고 대상 " + target.type()
                    + "은(는) 수정 경로가 없다고 밝혔습니다(editPolicy: notEditable, " + notEditable.reason()
                    + "). 수정 경로를 추가했으면 ReportEditPolicy.guarded()로 변경하고 계약 테스트 ReportEditContractTest에 추가하세요");
        }
        return lookup.pendingReportId(target.type(), targetId);
    }

    private static DefaultMessageSourceResolvable typeName(ReportTarget target) {
        String nameKey = target.nameKey();
        String[] codes = nameKey == null
                ? new String[]{"kasl.type." + target.type(), FALLBACK_NAME_KEY}
                : new String[]{nameKey, "kasl.type." + target.type(), FALLBACK_NAME_KEY};
        return new DefaultMessageSourceResolvable(codes);
    }

    /**
     * 처리 중인 신고가 있어 고칠 수 없다(409 {@value ReportEdits#CODE}). 관리자에게는 신고 상세로 잇도록 응답에 {@code reportId}를 싣는다.
     */
    public static final class Blocked extends ConflictException {

        private static final long serialVersionUID = 1L;

        private final transient Map<String, Object> properties;

        Blocked(String messageKey, Map<String, Object> properties, Object... arguments) {
            // ConflictException.CODE가 아니라 이 확인의 코드다(물려받은 이름이 바깥 클래스의 이름을 가린다)
            super(ReportEdits.CODE, messageKey, arguments);
            this.properties = Map.copyOf(properties);
        }

        @Override
        public Map<String, Object> properties() {
            return properties;
        }
    }
}
