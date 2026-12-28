package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.forms.FormViews.InquirySummary;
import dev.isaacwell.kasl.forms.FormViews.InquiryView;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import java.util.List;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보의 "내 문의": 로그인해서 낸 1:1 문의(답변하는 공개 폼)의 목록과 질문·답변. 자기 문의만 보인다(다른 사람의 문의 번호를 넣으면 404).
 */
@RestController
public class MemberInquiryController {

    /** 내 문의 목록의 주소. */
    public static final String INQUIRIES_PATH = MemberMeController.ME_PATH + "/inquiries";

    private final FormReplies replies;

    /**
     * @param replies
     *            코어의 답변 서비스
     */
    public MemberInquiryController(FormReplies replies) {
        this.replies = replies;
    }

    /** 내 문의 목록(최근 것부터). */
    @GetMapping(INQUIRIES_PATH)
    ResponseEntity<List<InquirySummary>> list(@CurrentMember MemberPrincipal member, Locale locale) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(replies.memberInquiries(member.id(), locale));
    }

    /** 내 문의 하나: 질문과 답변. */
    @GetMapping(INQUIRIES_PATH + "/{id}")
    ResponseEntity<InquiryView> get(@CurrentMember MemberPrincipal member, @PathVariable long id, Locale locale) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(replies.memberInquiry(member.id(), id, locale));
    }
}
