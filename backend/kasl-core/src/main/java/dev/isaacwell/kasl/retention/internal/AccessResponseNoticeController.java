package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.retention.RetentionAccessResponseNotice;
import dev.isaacwell.kasl.retention.RetentionSettings;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보 열람 요구에 답변할 때 넣는 안내 문구의 API. 사이트 설정 "개인정보 처리방침" 탭의 구역이 쓴다.
 *
 * <p>
 * 최고관리자 전용이다. 지금 선택을 읽는 것은 재인증 없이 된다(사이트 설정 목록에도 그 값이 나온다): 사이트 설정 화면을 열 때 누르지 않은 재인증 창이 뜨지 않게 한다. 바꾸는 것은 재인증이 필요하고 설정
 * 변경과 함께 감사 로그에 남는다. 주소는 자동 삭제 보류 API 아래에 그대로 둔다(보류 화면이 정하지 않았는지 볼 때도 쓴다).
 */
@RestController
@SuperAdminOnly
public class AccessResponseNoticeController {

    /** 안내 문구 API의 주소. */
    public static final String PATH = RetentionHoldController.BASE + "/access-response-notice";

    private static final String DEFAULT_TEXT_KEY = "kasl.retention.access-response-notice.default";

    private final MessageSource messages;

    private final @Nullable Settings settings;

    private final TransactionTemplate transaction;

    /**
     * @param messages
     *            문구(기본 문구)
     * @param settings
     *            설정 저장소. 없는 구성에서는 {@code null}이고 이 API가 404다
     * @param transaction
     *            고른 값과 글을 함께 저장하는 트랜잭션
     */
    public AccessResponseNoticeController(MessageSource messages, @Nullable Settings settings,
            TransactionTemplate transaction) {
        this.messages = messages;
        this.settings = settings;
        this.transaction = transaction;
    }

    /**
     * 지금 선택. 정하지 않았으면 {@code UNDECIDED}다.
     */
    @GetMapping(PATH)
    AccessResponseNoticeView accessResponseNotice() {
        Settings store = settings();
        String custom = store.get(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT);
        String defaultText = text(DEFAULT_TEXT_KEY);
        return new AccessResponseNoticeView(store.get(RetentionSettings.ACCESS_RESPONSE_NOTICE), custom.isBlank()
                ? defaultText
                : custom, defaultText, !custom.isBlank());
    }

    /**
     * 개인정보 열람 요구에 답변할 때 넣는 안내 문구를 어떻게 표시할지와 그 글을 정한다. "정하지 않음"으로 되돌릴 수는 없다. 누가 언제 무엇으로 바꿨는지는 설정 변경으로 감사 로그에 남는다. 사이트
     * 전체의 방침이라 사유는 받지 않는다. 글을 비우면 기본 문구를 쓴다. 고른 값과 글은 함께 저장되거나 함께 취소된다.
     */
    @PutMapping(PATH)
    @RequiresReauth
    AccessResponseNoticeView updateAccessResponseNotice(@Valid @RequestBody AccessResponseNoticeRequest body) {
        Settings store = settings();
        RetentionAccessResponseNotice choice = body.choice();
        if (choice == null || choice == RetentionAccessResponseNotice.UNDECIDED) {
            throw InvalidInputException.of("choice", "kasl.retention.error.access-response-choice");
        }
        SettingChange change = SettingChange.withoutReason();
        String custom = body.text();
        transaction.executeWithoutResult(status -> {
            store.set(RetentionSettings.ACCESS_RESPONSE_NOTICE, choice, change);
            if (custom == null || custom.isBlank() || custom.strip()
                    .equals(text(DEFAULT_TEXT_KEY))) {
                store.reset(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT, change);
            } else {
                store.set(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT, custom.strip(), change);
            }
        });
        return accessResponseNotice();
    }

    private Settings settings() {
        Settings found = settings;
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }

    /**
     * 열람 요구에 답변할 때 넣는 안내 문구.
     *
     * @param choice
     *            어떻게 표시할지. 정하지 않았으면 {@code UNDECIDED}
     * @param text
     *            쓰는 글(고친 글이 없으면 기본 문구)
     * @param defaultText
     *            기본 문구
     * @param customized
     *            고친 글을 쓰는지
     */
    public record AccessResponseNoticeView(RetentionAccessResponseNotice choice, String text, String defaultText,
            boolean customized) {
    }

    /**
     * 열람 요구에 답변할 때 넣는 안내 문구를 정하는 요청.
     *
     * @param choice
     *            누구에게나 보일지({@code INCLUDE}), 숨긴 내역이 있는 사람에게만 보일지({@code OMIT}). 꼭 고른다
     * @param text
     *            글. 비우면 기본 문구
     */
    public record AccessResponseNoticeRequest(@Nullable RetentionAccessResponseNotice choice,
            @Nullable @Size(max = RetentionSettings.MAX_NOTICE_TEXT) String text) {
    }
}
