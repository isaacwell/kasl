package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 처리방침에 적는 사이트의 값(처리자 이름, 개인정보 보호책임자, 열람 청구 접수 부서)의 관리 API. 최고관리자 전용이다. 사이트 설정 화면의 "개인정보 처리방침에 적는 정보" 구역이 쓴다. 범용 설정
 * API는 이 키들을 볼 수만 있다: 여러 칸을 한 번에 검사하고 저장해야 해서다.
 */
@RestController
@SuperAdminOnly
public class PolicyContactsController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/policy-contacts";

    private final PolicyContacts contacts;

    /**
     * @param contacts
     *            처리방침에 적는 값
     */
    public PolicyContactsController(PolicyContacts contacts) {
        this.contacts = contacts;
    }

    /** 지금 값. */
    @GetMapping(PATH)
    PolicyContactsView get() {
        return contacts.view();
    }

    /** 값을 바꾼다. 화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409다. */
    @PutMapping(PATH)
    PolicyContactsView update(@Valid @RequestBody PolicyContactsUpdateRequest request) {
        return contacts.update(request);
    }
}
