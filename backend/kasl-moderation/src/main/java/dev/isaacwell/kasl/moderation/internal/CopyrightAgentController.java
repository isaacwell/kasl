package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.internal.CopyrightAgentAdmin.CopyrightAgentAdminView;
import dev.isaacwell.kasl.moderation.internal.CopyrightAgentAdmin.CopyrightAgentUpdateRequest;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 저작권 수령인 폼의 관리 API. 최고관리자 전용이다. 사이트 설정 "저작권" 탭의 수령인 폼이 쓴다. 범용 설정 API는 이 키들을 볼 수만 있다: 팩스의 선택과 칸을 함께 검사하고 한 번에 저장해야 해서다.
 */
@RestController
@SuperAdminOnly
public class CopyrightAgentController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/copyright-agent";

    private final CopyrightAgentAdmin agents;

    /**
     * @param agents
     *            수령인 폼
     */
    public CopyrightAgentController(CopyrightAgentAdmin agents) {
        this.agents = agents;
    }

    /** 지금 값. */
    @GetMapping(PATH)
    CopyrightAgentAdminView get() {
        return agents.view();
    }

    /** 값을 바꾼다. 화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409다. */
    @PutMapping(PATH)
    CopyrightAgentAdminView update(@Valid @RequestBody CopyrightAgentUpdateRequest request) {
        return agents.update(request);
    }
}
