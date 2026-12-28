package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.Optional;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 등록 화면에서 기관 요청을 요청한 곳·문서 번호·저작물·요청 내용으로 찾는다. 숫자만이면 번호로도 찾는다. 이름은 요청한 곳(요청한 곳 칸을 비워 두는 저작권 게시중단은 저작물, 후보자의 요청은 근거의
 * 이름), 받은 날과 상태는 따로 보이고 상세는 근거, 문서 번호, 요청 내용 앞부분이다. 권리주장자·재개 요청자의 연락처와 후보자의 이름은 암호문이라 찾지 않는다.
 */
public final class LegalRequestHoldTargetSearch implements RetentionHoldTargetSearch {

    /** 근거의 코드는 상세의 첫 자리(이름이 될 것이 없으면 이름에도)에 두고, 읽은 뒤 이름으로 바꾼다({@link #named}). */
    private static final String SQL = """
            SELECT id, coalesce(CASE WHEN requester = '""" + LegalRequests.PERSONAL_REQUESTER + """
            ' THEN work ELSE requester END, basis) AS label,
                   received_on AS date, 'kasl.legal-request.export.status.' || status AS status,
                   concat_ws(' · ', basis, document_no, detail) AS detail
              FROM kasl.legal_request
             WHERE requester ILIKE :pattern ESCAPE '\\' OR document_no ILIKE :pattern ESCAPE '\\'
                OR work ILIKE :pattern ESCAPE '\\' OR detail ILIKE :pattern ESCAPE '\\' OR id = :id
            """;

    private static final String SEPARATOR = " · ";

    private final RetentionHoldTargetSearch search;

    private final MessageSource messages;

    /**
     * @param jdbcClient
     *            DB
     * @param messages
     *            근거의 이름(처리 기록 내려받기와 같은 이름)
     */
    public LegalRequestHoldTargetSearch(JdbcClient jdbcClient, MessageSource messages) {
        this.search = RetentionHoldTargetSearch.sql(jdbcClient, SQL);
        this.messages = messages;
    }

    @Override
    public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
        return search.search(query, page)
                .map(this::named);
    }

    @Override
    public Optional<RetentionHoldCandidate> find(long id) {
        return search.find(id)
                .map(this::named);
    }

    @Override
    public void verify() {
        search.verify();
    }

    /** 근거의 코드를 이름으로 바꾼다. */
    private RetentionHoldCandidate named(RetentionHoldCandidate found) {
        String detail = found.detail();
        if (detail == null) {
            return found;
        }
        String basis = detail.split(SEPARATOR, 2)[0];
        String name = basisName(basis);
        String label = found.label()
                .equals(basis) ? name : found.label();
        return new RetentionHoldCandidate(found.id(), label, found.author(), found.date(), found.statusKey(), name
                + detail.substring(basis.length()));
    }

    private String basisName(String basis) {
        String key = "kasl.legal-request.export.basis." + basis;
        String name = messages.getMessage(key, null, basis, KaslLocales.ADMIN_LOCALE);
        return name == null ? basis : name;
    }
}
