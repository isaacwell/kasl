package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.member.internal.MemberPurgeInspectionRepository;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 파기 검사.
 *
 * <p>
 * DB 카탈로그에서 {@code kasl.member (id)}를 외래 키로 참조하는 모든 테이블과 열을 찾고, 그 회원을 가리키는 행이 남아 있는지 센다. 사이트의 테스트가 탈퇴 뒤에
 * {@link #remainingRows(long)}가 비어 있는지 확인한다: 새 테이블이 회원을 참조하면 저절로 검사 대상이 된다. 회원을 가리키지 않고 주소만 담는 발송 대기는
 * {@link #remainingOutboxAddresses(String)}로 따로 본다.
 *
 * <p>
 * 카탈로그를 읽으므로 테스트에서는 관리자 연결(슈퍼유저)을 준다.
 */
public final class MemberPurgeInspector {

    private final MemberPurgeInspectionRepository repository;

    /**
     * @param dataSource
     *            카탈로그와 모든 테이블을 읽을 수 있는 연결
     */
    public MemberPurgeInspector(DataSource dataSource) {
        this.repository = new MemberPurgeInspectionRepository(JdbcClient.create(dataSource));
    }

    /**
     * {@code kasl.member}를 참조하는 열.
     */
    public List<Reference> references() {
        return repository.references();
    }

    /**
     * 그 회원을 가리키는 행이 남은 곳. 탈퇴한 뒤에는 비어 있어야 한다. 회원 행 자체가 남아 있어도 넣는다.
     *
     * @return {@code <스키마>.<테이블>.<열>: <행 수>} 형식의 목록
     */
    public List<String> remainingRows(long memberId) {
        List<String> remaining = new ArrayList<>();
        long members = repository.countMembers(memberId);
        if (members > 0) {
            remaining.add("kasl.member.id: " + members);
        }
        for (Reference reference : references()) {
            long count = repository.countReferencing(reference, memberId);
            if (count > 0) {
                remaining.add(reference.schema() + "." + reference.table() + "." + reference.column() + ": " + count);
            }
        }
        return remaining;
    }

    /**
     * 발송 대기({@code kasl.mail_outbox})에 그 주소가 평문으로 남은 행 수. 발송 대기는 회원을 외래 키로 가리키지 않아 {@link #remainingRows}에 잡히지 않는다. 받는
     * 사람 주소는 다시 보내야 하는 동안(PENDING)만 두므로 그 행은 세지 않는다. 탈퇴한 뒤 보낼 메일을 다 보내면 0이어야 한다.
     */
    public long remainingOutboxAddresses(String email) {
        return repository.countOutboxAddresses(email);
    }

    /**
     * 회원을 참조하는 열 하나.
     *
     * @param schema
     *            스키마
     * @param table
     *            테이블
     * @param column
     *            열
     */
    public record Reference(String schema, String table, String column) {
    }
}
