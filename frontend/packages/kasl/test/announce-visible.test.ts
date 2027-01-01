/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 낭독기에만 알리는 결과를 막는다. `announce(t('키'))`의 키가 같은 파일의 다른 곳(보이는 글)에
 * 쓰이지 않으면 눈으로 보는 사람에게는 결과가 없다. 결과는 `announce`와 함께 화면의 글로도 남긴다.
 * 문구를 변수에 받아 상태와 `announce`에 함께 넘기는 곳(내 정보 `MePage`의 `saved`)은 이 검사가 보지 않는다.
 *
 * 예외는 화면 변화 자체가 결과인 것(쪽 번호, 테마, 목록에 나타나는 새 항목)뿐이다.
 */
const sources = import.meta.glob<string>(['../src/**/*.tsx', '!../src/**/*.test.tsx'], {
  eager: true,
  query: '?raw',
  import: 'default',
});

/** 화면 변화 자체가 결과라 따로 글을 두지 않는 것: `파일 키`와 까닭 */
const VISIBLE_CHANGE: Readonly<Record<string, string>> = {
  'admin/DataTable.tsx kasl.table.pageChanged': '쪽 번호가 바뀐다',
  'admin/DataTable.tsx kasl.table.pageSizeChanged': '쪽 크기 칸이 바뀐다',
  'admin/DateTimeField.tsx kasl.dateTime.nowFilled': '날짜 칸과 시각 칸이 채워진다',
  'admin/SessionTimeoutWarning.tsx kasl.session.extended':
    '경고 대화상자가 닫히고 머리글의 "자동 로그아웃까지 N분"이 늘어난다',
  'admin/SearchPicker.tsx kasl.picker.removed': '제거한 것이 선택 목록에서 사라진다',
  'admin/auth/AuthProvider.tsx kasl.auth.relogin.done':
    '다시 로그인 대화상자가 닫히고 하던 화면이 그대로 보인다',
  'admin/auth/RecoveryPage.tsx kasl.recovery.extend.done':
    '화면의 끝나는 시각과 남은 연장 횟수 글이 바뀐다',
  'admin/content/TagsField.tsx kasl.content.tags.added': '붙인 태그가 칩으로 나타난다',
  'admin/content/TagsField.tsx kasl.content.tags.removed': '태그 칩이 사라진다',
  'admin/privacy/IncidentNoticeQuestions.tsx kasl.privacyIncidents.draft.unknown.clearedOthers':
    '"확인하지 못함" 등을 선택하면 같은 묶음의 다른 체크박스가 모두 해제되어 보인다',
  'admin/privacy/IncidentNoticeQuestions.tsx kasl.privacyIncidents.draft.unknown.cleared':
    '다른 항목을 선택하면 "확인하지 못함" 등의 체크박스가 해제되어 보인다',
  'admin/review/AccountReviewPage.tsx kasl.review.schedule.cancelled':
    '변경 폼이 닫히고 원래 점검 날짜가 그대로 보인다',
  'admin/review/AccountReviewPage.tsx kasl.form.errorSummary':
    '칸마다 오류가 보이고 초점이 첫 오류로 간다(코어 useForm과 같다)',
  'admin/review/PlanReviewFormPage.tsx kasl.review.plan.answer.cleared':
    '선택과 메모가 비고 [답변 삭제]가 사라지며, 답한 항목 수가 줄어 보인다',
  'admin/review/PrivacyTrainingNewPage.tsx kasl.review.training.attendees.allDone':
    '교육을 받아야 하는 관리자의 체크박스가 모두 선택된다',
  'admin/review/ReviewAlerts.tsx kasl.review.alerts.postponed':
    '그 알림이 목록에서 사라지고 숨긴 알림 수가 보인다',
  'admin/review/ReviewAlerts.tsx kasl.review.alerts.restored': '숨긴 알림이 목록에 다시 나타난다',
  'admin/site/SystemNoticesPage.tsx kasl.table.pageChanged':
    '쪽 번호와 보이는 라이선스 원문이 바뀐다',
  'admin/site/PolicyQuestionsPage.tsx kasl.policy.questions.cleared':
    '답 칸이 비고 [답 지우기]가 사라진다. 저장해야 하는 것은 다른 칸을 고칠 때와 같다',
  'admin/site/PolicyRowsTable.tsx kasl.policy.questions.rows.added': '표에 그 항목의 행이 생긴다',
  'admin/site/PolicyRowsTable.tsx kasl.policy.questions.rows.edited':
    '표에서 그 행의 내용이 바뀐다',
  'admin/site/PolicyRowsTable.tsx kasl.policy.questions.rows.removed': '표에서 그 행이 사라진다',
  'admin/ThemeSelect.tsx kasl.theme.changed': '화면 모드가 바뀐다',
  'admin/upload/AttachmentList.tsx kasl.attachment.removed':
    '파일이 목록에서 사라진다. 저장해야 하는 것은 다른 칸을 고칠 때와 같다',
  'admin/upload/FileDropzone.tsx kasl.dropzone.start':
    '올리는 파일 줄의 상태가 "업로드 중"으로 보인다',
  'commerce/withdrawal-parts.tsx kasl.commerce.withdrawal.cancelled':
    '그 신청의 상태가 "구매자가 신청을 취소했습니다"로 바뀌고 [신청 취소]가 사라진다',
  'commerce/admin/AmountField.tsx kasl.commerceAdmin.amount.filled':
    '환급할 금액의 입력란이 채워진다',
  'ui/ReorderList.tsx kasl.reorder.moved': '항목이 목록의 새 자리로 옮겨 보이고 초점이 따라간다',
  'ui/SearchPicker.tsx kasl.searchPicker.removed': '제거한 것이 선택 목록에서 사라진다',
  'editor/upload/ImageUploadField.tsx kasl.imageField.canceled':
    '진행 막대가 사라지고 파일 선택 버튼만 남는다',
  'editor/upload/ImageUploadField.tsx kasl.imageField.removed': '이미지 미리보기와 정보가 사라진다',
  'ai/VisitorAssistant.tsx kasl.ai.chat.started': '앞의 대화가 지워지고 빈 대화가 보인다',
  'ai/admin/AltTextSuggest.tsx kasl.ai.alt.send.cancelled':
    '확인 대화상자가 닫히고 제안이 오지 않는다(누른 [보내지 않기]가 결과다)',
  'ai/admin/AssistantPanel.tsx kasl.ai.chat.started': '앞의 대화가 지워지고 빈 대화가 보인다',
  'ai/admin/GlossaryPage.tsx kasl.ai.glossary.removed':
    '행이 표에서 사라지고 저장하지 않은 변경 표시가 보인다',
  'ai/admin/GlossaryPage.tsx kasl.ai.glossary.sorted':
    '행이 가나다순으로 바뀌고 저장하지 않은 변경 표시가 보인다',
  'ai/admin/TranslationDraft.tsx kasl.ai.translate.ready':
    '번역 초안 상자가 나타나고 초점을 받는다',
  'ai/admin/WritingAssist.tsx kasl.ai.writing.ready': '제안 상자가 나타나고 초점을 받는다',
  'ai/admin/parts.tsx kasl.ai.personalData.notSent':
    '확인 대화상자가 닫히고 결과가 오지 않는다(누른 [보내지 않기]가 결과다)',
  'board/admin/BoardSettingsEditPage.tsx kasl.board.settings.removal.undone':
    '분류가 목록 끝에 다시 나타나 초점을 받는다',
  'comment/Comments.tsx kasl.comment.pageAnnounce': '쪽 번호가 바뀐다',
  'comment/MyComments.tsx kasl.comment.mine.pageAnnounce': '쪽 번호가 바뀐다',
  'member/MemberDocumentUpload.tsx kasl.member.document.uploaded':
    '첨부 목록에 그 문서가 나타나고 "업로드하는 중" 글이 사라진다',
  'member/MemberDocumentUpload.tsx kasl.member.document.cancelled':
    '"업로드하는 중" 글과 [업로드 취소]가 사라지고 파일 선택 버튼만 남는다',
  'member/MemberDocumentUpload.tsx kasl.member.document.removed':
    '문서가 목록에서 사라진다. 저장해야 하는 것은 다른 입력란을 수정할 때와 같다',
  'member/MemberSession.tsx kasl.session.extended':
    '경고 대화상자가 닫히고 머리글의 "자동 로그아웃까지 N분"이 늘어난다',
  'member/signup-deadline.tsx kasl.member.signup.extended':
    '화면의 가입을 마칠 시각과 남은 연장 횟수 글이 바뀐다',
  'site/code-step.tsx kasl.code.extended': '화면의 코드 사용 기한과 남은 연장 횟수 글이 바뀐다',
  'site-ui/ThemeToggle.tsx kasl.theme.changed': '화면 모드가 바뀐다',
};

const ANNOUNCED_KEY = /announce\(\s*t\(\s*'([^']+)'/gu;

/** `announce`로만 쓰이고 같은 파일의 다른 곳에는 없는 키: `파일 키` */
function silentEntries(): string[] {
  return Object.entries(sources).flatMap(([file, source]) =>
    [...source.matchAll(ANNOUNCED_KEY)]
      .map((match) => match[1] ?? '')
      .filter((key) => source.split(`'${key}'`).length - 1 < 2)
      .map((key) => `${file.replace('../src/', '')} ${key}`),
  );
}

describe('결과를 낭독기와 화면 둘 다에', () => {
  it('부품 파일을 찾는다', () => {
    expect(Object.keys(sources).some((file) => file.endsWith('/comment/Comments.tsx'))).toBe(true);
  });

  it('예외 목록에는 지금 화면에 글이 없는 것만 있다', () => {
    const stale = Object.keys(VISIBLE_CHANGE).filter((entry) => !silentEntries().includes(entry));
    expect(stale, '없어졌거나 화면에도 글이 있는 키입니다. 예외 목록에서 빼세요').toEqual([]);
  });

  it('announce로 알리는 문구 키는 같은 파일의 화면 글에도 쓰인다(예외는 까닭과 함께)', () => {
    expect(silentEntries().filter((entry) => VISIBLE_CHANGE[entry] === undefined)).toEqual([]);
  });
});
