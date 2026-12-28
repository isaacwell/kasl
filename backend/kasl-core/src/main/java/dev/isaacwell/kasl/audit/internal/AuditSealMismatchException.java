package dev.isaacwell.kasl.audit.internal;

import java.util.List;

/**
 * 내보내려는 봉인의 값이 지금의 기록과 맞지 않아 내보내지 않았다 ({@code docs/manual/operator/07-audit-export.md} "봉인 값이 맞지 않을 때").
 *
 * <p>
 * 봉인한 뒤에 기록이 고쳐졌거나 지워졌다는 뜻이다. 맞지 않는 내용을 3년 잠기는 버킷에 "봉인된 기록"으로 올리지 않는다.
 */
public class AuditSealMismatchException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    private final List<Long> seqs;

    private final List<Long> newSeqs;

    /**
     * @param seqs
     *            값이 맞지 않아 내보내지 않은 봉인의 순번
     * @param newSeqs
     *            그 가운데 이번에 처음 알게 된 것(운영 알림을 보낼 것)
     */
    public AuditSealMismatchException(List<Long> seqs, List<Long> newSeqs) {
        super("감사 로그 봉인 값이 맞지 않아 내보내지 않았습니다: 봉인 " + seqs);
        this.seqs = List.copyOf(seqs);
        this.newSeqs = List.copyOf(newSeqs);
    }

    /**
     * 값이 맞지 않아 내보내지 않은 봉인의 순번.
     */
    public List<Long> seqs() {
        return seqs;
    }

    /**
     * 그 가운데 이번에 처음 알게 된 것.
     */
    public List<Long> newSeqs() {
        return newSeqs;
    }
}
