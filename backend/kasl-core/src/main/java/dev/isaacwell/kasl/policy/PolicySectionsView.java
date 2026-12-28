package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.RenderedHtml;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 초안의 항목들(제목(h2)마다)과 다시 만든 모습. 미리보기와 "이 항목 다시 만들기"가 쓴다.
 *
 * @param id
 *            버전의 번호(id)
 * @param lockVersion
 *            읽은 본문의 잠금 값. 항목을 다시 만들 때 그대로 보낸다
 * @param sections
 *            항목들(본문 차례). 첫 제목 앞의 머리말은 제목이 빈 글자다. 본문에 없는 템플릿의 항목은 넣을 자리에 끼워 싣는다
 * @param numbersDiffer
 *            항목의 번호("제18조", "3.")가 템플릿과 다르거나 넣으면 같은 번호가 둘이 되는지. 참이면 본문의 "제N조"가 다른 조를 가리킬 수 있어 화면이 확인하라고 알린다
 * @param renderedHtml
 *            지금 본문 전체(출력본)
 * @param regeneratedHtml
 *            지금의 사실과 도우미의 답으로 다시 만든 본문 전체(출력본). "전체 바꾸기"의 차이표에 쓴다
 */
@ModuleApi
public record PolicySectionsView(long id, long lockVersion, List<PolicySection> sections, boolean numbersDiffer,
        RenderedHtml renderedHtml, RenderedHtml regeneratedHtml) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicySectionsView {
        sections = List.copyOf(sections);
    }

    /**
     * 항목 하나.
     *
     * @param heading
     *            제목의 글자(머리말은 빈 글자). 다시 만들 때 이 값으로 항목을 찾는다
     * @param renderedHtml
     *            지금 본문의 그 항목(공개 화면과 같은 출력본). 본문에 없는 항목이면 빈 글자
     * @param regeneratedHtml
     *            지금의 사실과 답으로 다시 만든 그 항목(출력본). 지금의 템플릿에 같은 제목의 항목이 없으면 {@code null}
     * @param edited
     *            템플릿으로 만들거나 다시 만든 뒤 손으로 고친 항목인지. 시행 중인 버전을 복사한 초안은 그 버전을 만들 때부터 센다. 다시 만들어도 같은 항목은 거짓이다
     * @param differs
     *            다시 만들면 내용이 달라지는지
     * @param placeholders
     *            그 항목에 남은 작성할 자리의 수. 본문에 없는 항목이면 넣을 내용에 있는 수
     * @param state
     *            지금의 템플릿과 어떤 사이인지
     */
    public record PolicySection(String heading, RenderedHtml renderedHtml, @Nullable RenderedHtml regeneratedHtml,
            boolean edited,
            boolean differs, int placeholders, PolicySectionState state) {
    }
}
