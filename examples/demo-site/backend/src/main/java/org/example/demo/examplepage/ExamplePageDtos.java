package org.example.demo.examplepage;

import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.html.RenderedHtml;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 견본 페이지의 요청과 응답.
 */
public final class ExamplePageDtos {

    private ExamplePageDtos() {
    }

    /**
     * 저장 요청.
     *
     * @param locale
     *            고칠 언어판. 없으면 기본 언어
     * @param version
     *            화면이 읽은 버전. 그 언어판을 처음 저장할 때는 보내지 않는다({@code null})
     */
    public record ExamplePageRequest(@NotBlank @Size(max = 200) String title, @NotNull @Valid BodyRequest body,
            @Nullable String locale, @Nullable Long version) {
    }

    /**
     * 관리자 화면에 넣을 값.
     *
     * @param version
     *            지금 버전. 그 언어판을 아직 저장한 적이 없으면 {@code null}
     */
    public record ExamplePageAdminView(String locale, String title, BodyView body, @Nullable Instant updatedAt,
            @Nullable Long version) {
    }

    /**
     * 공개 화면의 값.
     *
     * @param renderedHtml
     *            화면에 그대로 넣는 출력본
     */
    public record ExamplePageView(String locale, String title, RenderedHtml renderedHtml, @Nullable Instant updatedAt) {
    }
}
