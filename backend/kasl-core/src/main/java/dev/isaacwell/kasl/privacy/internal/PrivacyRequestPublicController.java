package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Kind;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Relation;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문자의 홈페이지 요구 API (시행령 제41조 ② 2호·3호, 제43조 ①, 제44조 ①): 화면이 기대는 값과 제출.
 *
 * <p>
 * 제출은 {@code /api/public}의 "GET만" 규칙의 예외다. 코어가 예외 목록에 등록해 CSRF 검사와 방문자 IP별 횟수 제한을 건다(공개 폼 제출과 같은 보호).
 */
@RestController
public class PrivacyRequestPublicController {

    /** 제출의 주소. */
    public static final String SUBMIT = "/api/public/privacy-requests";

    /** 화면이 기대는 값의 주소. */
    public static final String PROFILE = SUBMIT + "/profile";

    private final PrivacyRequests requests;

    private final MessageSource messages;

    /**
     * @param requests
     *            정보주체 요구
     * @param messages
     *            기록의 "적은 사람" 칸 문구를 찾는 사전
     */
    public PrivacyRequestPublicController(PrivacyRequests requests, MessageSource messages) {
        this.requests = requests;
        this.messages = messages;
    }

    /**
     * 화면이 기대는 값: 답할 기한 일수(법정 값)와 처리를 마친 기록을 두는 해 수(사이트가 고른 값). 화면이 이 값을 따로 들지 않는다.
     */
    @GetMapping(PROFILE)
    PublicPrivacyRequestProfile profile() {
        return new PublicPrivacyRequestProfile(ComplianceDefaults.DATA_SUBJECT_REQUEST_DEADLINE_DAYS, requests
                .retentionYears());
    }

    /** 제출. 바로 정보주체 요구 기록이 된다. 값이 맞지 않으면 400이다. */
    @PostMapping(SUBMIT)
    ResponseEntity<PrivacyRequestReceipt> submit(@Valid @RequestBody PrivacyRequestSubmitRequest body) {
        String recorder = messages.getMessage("kasl.privacy.online.recorder", null, KaslLocales.ADMIN_LOCALE);
        PrivacyRequests.OnlineReceipt receipt = requests.receiveOnline(new PrivacyRequests.OnlineForm(body.kinds(),
                body.relation(), body.requestDetail(), body.requesterName(), body.requesterContact(), body
                        .website()),
                recorder);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new PrivacyRequestReceipt(receipt.id(), receipt.receivedOn(), receipt.dueOn()));
    }

    /**
     * 화면이 기대는 값.
     *
     * @param deadlineDays
     *            받은 날부터 답할 기한 일수(시행령 제41조 ④ 등)
     * @param retentionYears
     *            처리를 마친 기록을 두는 해 수(사이트가 고른 값)
     */
    public record PublicPrivacyRequestProfile(int deadlineDays, int retentionYears) {
    }

    /**
     * 방문자가 낸 값. 길이는 서비스가 칸 이름과 함께 다시 본다. 여기의 상한은 큰 본문을 막는 것이다.
     *
     * @param kinds
     *            요구 종류(하나 이상)
     * @param relation
     *            요구한 사람
     * @param requestDetail
     *            요구 내용
     * @param requesterName
     *            이름
     * @param requesterContact
     *            결과를 받을 연락처(이메일 주소나 전화번호)
     * @param website
     *            사람에게 보이지 않는 칸. 비워 보낸다
     */
    public record PrivacyRequestSubmitRequest(@Nullable @Size(max = 6) List<Kind> kinds, @Nullable Relation relation,
            @Nullable @Size(max = 5000) String requestDetail, @Nullable @Size(max = 1000) String requesterName,
            @Nullable @Size(max = 1000) String requesterContact, @Nullable @Size(max = 500) String website) {
    }

    /**
     * 접수 확인.
     *
     * @param id
     *            접수 번호. 자동 등록으로 본 제출이면 {@code null}
     * @param receivedOn
     *            받은 날
     * @param dueOn
     *            답을 받을 기한
     */
    public record PrivacyRequestReceipt(@Nullable Long id, LocalDate receivedOn, LocalDate dueOn) {
    }
}
