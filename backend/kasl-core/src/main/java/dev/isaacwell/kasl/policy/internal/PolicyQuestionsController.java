package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyMissingItems;
import dev.isaacwell.kasl.policy.PolicyPreviewRequest;
import dev.isaacwell.kasl.policy.PolicyPreviewView;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 초안 작성 도우미의 질문과 답 API. 최고관리자 전용이다(초안을 만드는 사람과 같다). 범용 설정 API는 답의 키를 볼 수만 있다: 질문마다 검사하고 한 번에 저장해야 해서다.
 */
@RestController
@SuperAdminOnly
public class PolicyQuestionsController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/policy-questions";

    private final PolicyQuestions questions;

    private final PolicyDocuments documents;

    /**
     * @param questions
     *            초안 작성 도우미의 질문과 답
     * @param documents
     *            문서(초안의 미리보기와 채워야 하는 것)
     */
    public PolicyQuestionsController(PolicyQuestions questions, PolicyDocuments documents) {
        this.questions = questions;
        this.documents = documents;
    }

    /** 그 종류의 질문, 저장한 답, 다시 묻지 않는 값. */
    @GetMapping(PATH)
    PolicyQuestionsView get(@RequestParam PolicyKind kind) {
        return questions.view(kind);
    }

    /** 답을 저장한다. 화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409다. */
    @PutMapping(PATH)
    PolicyQuestionsView update(@Valid @RequestBody PolicyAnswersUpdateRequest request) {
        return questions.update(request);
    }

    /** 저장한 답으로 그 종류의 초안을 만들거나 초안에 넣기 전에 채워야 하는 것. 만들 수 없는 종류여도 막지 않는다. */
    @GetMapping(PATH + "/missing")
    PolicyMissingItems missing(@RequestParam PolicyKind kind) {
        return documents.missing(kind);
    }

    /**
     * 저장하지 않고 보낸 답으로 미리보기를 만든다. 저장하지 않으므로 감사 기록을 남기지 않는다. {@code full}이면 문서 전체의 초안(정화한 HTML)도 돌려준다.
     */
    @PostMapping(PATH + "/preview")
    PolicyPreviewView preview(@Valid @RequestBody PolicyPreviewRequest request) {
        return documents.preview(request);
    }
}
