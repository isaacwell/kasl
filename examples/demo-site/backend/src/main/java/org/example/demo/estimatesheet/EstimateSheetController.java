package org.example.demo.estimatesheet;

import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문자가 적은 내용으로 견적 요청서 파일을 만들어 돌려준다.
 *
 * <p>
 * 자유로운 글을 받으므로 {@link PublicWriteData#NOT_STORED}다: 처리하는 동안 코어가 DB 쓰기를 막는다. 받은 값을 로그에 남기지 않고 예외 메시지에도 넣지 않는다(코어가 막지
 * 못한다).
 */
@RestController
public class EstimateSheetController {

    /** 비회원 쓰기 API는 {@code /api/public/site/} 아래에만 둔다. */
    public static final String PATH = "/api/public/site/estimate-sheets";

    private final EstimateSheets sheets;

    EstimateSheetController(EstimateSheets sheets) {
        this.sheets = sheets;
    }

    /** 고쳐 가며 몇 번 다시 만들 수 있고, 사무실의 여러 사람이 IP 하나를 함께 써도 막히지 않을 만큼으로 정했다. */
    @PublicWrite(kind = "estimate-sheet", limit = 20, windowMinutes = 10, dailyLimit = 100, data = PublicWriteData.NOT_STORED)
    @PostMapping(PATH)
    ResponseEntity<byte[]> makeEstimateSheet(@Valid @RequestBody EstimateSheetRequest request, Locale locale) {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(sheets.fileName(locale), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(sheets.write(request, locale));
    }

    /** 필요한 일. */
    public enum Work {
        NEW_SITE, RENEWAL, MAINTENANCE
    }

    /**
     * 적은 내용. 글자 칸에는 모두 길이 한도가 있어야 앱이 시작한다.
     *
     * @param project
     *            프로젝트 이름
     * @param work
     *            필요한 일
     * @param details
     *            요청 사항. 없으면 {@code null}
     */
    public record EstimateSheetRequest(@NotBlank @Size(max = 100) String project, @NotNull Work work,
            @Size(max = 2000) @Nullable String details) {
    }
}
