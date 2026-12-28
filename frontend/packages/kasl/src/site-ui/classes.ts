import type { FormReplyClassNames } from '../site/FormReply.tsx';
import type { PrivacyPolicyClassNames } from '../site/PrivacyPolicy.tsx';
import type { PrivacyRequestClassNames } from '../site/PrivacyRequest.tsx';
import {
  LISTBOX_INDICATOR_CLASS,
  LISTBOX_OPTION_CLASS,
  POPUP_LISTBOX_CLASS,
  SELECT_CHEVRON_CLASS,
} from '../ui/options.ts';
import { noticeClass } from '../ui/Alert.tsx';
import {
  DIALOG_ACTIONS_CLASS,
  DIALOG_BACKDROP_CLASS,
  DIALOG_PANEL_CLASS,
  DIALOG_TITLE_CLASS,
} from '../ui/Dialog.tsx';
import {
  checkClass,
  countClass,
  errorClass,
  formColumnClass,
  helpClass,
  helpRowClass,
  labelClass,
  labelRowClass,
  requiredClass,
  optionalClass,
  selectControlClass,
} from '../ui/form.tsx';
import { primaryButtonClass, inputClass, linkClass, standaloneLinkClass } from './parts.tsx';

/*
 * 코어·선택 모듈의 공개 화면에 입히는 기본 클래스. 화면의 동작은 각 모듈이 맡고, 여기에는 모양만 있다.
 * 사이트는 모듈 묶음의 옵션(`board({ classNames })`)으로 바꾸거나, 토큰과 `src/ui/site.css`로 고친다.
 */

/**
 * 공개 폼·신고 폼의 선택 칸(고르기만 하는 콤보 상자). 칸·꺾쇠(⌄ 20px, 끝에서 10px)·열린 목록(활성 항목의 세로 막대,
 * 고른 항목의 굵은 글자와 ✓)이 관리자 화면의 선택 칸(`SelectField`)과 같은 원천이다.
 * 값이 없을 때의 안내 글자("선택해 주세요")는 보조 글자 색이다.
 */
export const selectClassNames = {
  select: selectControlClass,
  selectChevron: SELECT_CHEVRON_CLASS,
  selectListbox: POPUP_LISTBOX_CLASS,
  selectOption: LISTBOX_OPTION_CLASS,
  selectIndicator: LISTBOX_INDICATOR_CLASS,
};

/**
 * 공개 폼·회원·댓글·신고 폼의 체크박스와 라디오. 관리자 화면의 `checkClass`와 같은 직접 그린 모양(`kasl-check`,
 * `styles/controls.css`)이다: 24×24px(6.1.3), 초점 선이 모양(둥근 네모, 원)을 따르고, 상자나 레이블 글자 위에 마우스를
 * 올리면 둘레에 3px 옅은 판이 보인다. 레이블은 체크박스 바로 뒤(`checkLabel`)나 바로 뒤 묶음 안에 둔다.
 */
export { checkClass };

/*
 * 알림 상자와 칸 오류, 대화상자. 관리자 화면의 `Notice`·`FieldError`·`Dialog`와 같은 원천(`@isaacwell/kasl/ui`)이다.
 * 알림 상자는 색조의 바탕과 테두리에 아이콘(`ToneIcon`)과 글이 나란히 서고, 칸 오류는 ⊗ 아이콘(`FieldErrorIcon`) + 글이다.
 * 아이콘은 모듈 화면이 상자의 첫 자식으로 그린다: 사이트가 이 클래스를 바꿔도 아이콘은 남는다(색만으로 뜻을 전하지 않는다, 5.4.1).
 */
/** 오류 알림(제출 실패 등) */
export const alertClass = noticeClass('danger');
/** 안내 상자(미리 알리는 글, 결과 안내) */
export const noticeBoxClass = noticeClass('info');
/** 끝난 일의 알림(보냈습니다, 저장했습니다) */
export const successClass = noticeClass('success');
/** 칸 아래의 오류 문구 */
export const fieldErrorClass = errorClass;
/** 확인 대화상자(`alertdialog`)의 바탕 막·판·제목 */
export const dialogClassNames = {
  dialog: DIALOG_PANEL_CLASS,
  dialogBackdrop: DIALOG_BACKDROP_CLASS,
  dialogTitle: DIALOG_TITLE_CLASS,
  // [취소]와 위험한 확인 버튼을 양 끝으로 떨어뜨린다(잘못 누르지 않게, 관리자 `ConfirmDialog`와 같다). 좁으면 확인이 아래 줄로 간다
  dialogActions: DIALOG_ACTIONS_CLASS,
};

/**
 * 공개 폼의 칸 배치. 관리자 칸(`FieldShell`)과 같은 원천(`@isaacwell/kasl/ui`의 클래스)이다:
 * 레이블(굵기 600, 필수면 "(필수)") [(?)] → 펼친 보조 도움말 → 칸 → 한 줄에 도움말(왼쪽, `--text-help`)과 글자 수(오른쪽) → 오류.
 * 칸 사이 28px(`gap-7`), 폼 폭은 48rem까지(`kasl-form`, 더 좁은 화면 레이아웃 안에서는 그 폭. 본문 편집기만 놓인 자리의 너비를 모두 쓴다). 공개 토큰의 `--text-help`는 1rem이라
 * 도움말 글자는 본문과 같은 크기다. 회원·댓글·신고·폼 접수·문의 답변 보기의 기본 모양이 이것을 펼쳐 쓴다.
 */
export const fieldClassNames = {
  form: `flex w-full ${formColumnClass} flex-col gap-7`,
  field: 'flex flex-col gap-1.5',
  label: labelClass,
  required: requiredClass,
  optional: optionalClass,
  labelRow: labelRowClass,
  help: helpClass,
  helpRow: helpRowClass,
  counter: countClass,
  error: fieldErrorClass,
};

/** 처리방침과 게시판 화면이 함께 쓰는 모양 */
export const sharedPageClassNames = {
  header: 'mb-8 flex flex-col gap-3',
  title: 'text-3xl leading-tight font-extrabold tracking-tight text-balance md:text-4xl',
  link: standaloneLinkClass,
  back: 'mt-8',
};

/** 개인정보 처리방침(`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`, `/privacy/children`) */
export const privacyClassNames: PrivacyPolicyClassNames = {
  ...sharedPageClassNames,
  meta: 'text-text-muted text-lg',
  notice: `${noticeBoxClass} mb-6`,
  body: 'max-w-prose',
  history: 'mt-10',
  historyTitle: 'mb-2 text-xl font-bold',
  // 링크가 `inline-block`이라 위로 맞추지 않으면 두 줄이 된 링크의 글머리표가 둘째 줄에 붙는다
  historyList: 'flex list-disc flex-col gap-1 ps-6 [&_a]:align-top',
  requestLink: 'mb-6',
};

/** 문의 답변 보기(`/form-reply`)와 회원의 "내 문의" */
export const formReplyClassNames: FormReplyClassNames = {
  root: 'flex max-w-prose flex-col gap-6',
  title: 'text-3xl leading-tight font-extrabold tracking-tight text-balance md:text-4xl',
  lead: 'text-text-muted',
  inquiry: 'flex flex-col gap-6',
  sectionTitle: 'mb-2 text-xl font-bold',
  list: 'flex flex-col gap-1',
  term: 'text-text-muted',
  value: 'mb-2',
  link: linkClass,
  notice: noticeBoxClass,
  reply: 'border-line bg-surface-raised rounded-card border p-4',
  meta: 'text-text-muted',
  // 오류는 색만이 아니라 아이콘과 글로 알린다 (KWCAG 5.4.1)
  alert: alertClass,
  ...fieldClassNames,
  input: inputClass,
  submit: `${primaryButtonClass} self-start`,
  done: successClass,
};

/** 개인정보 열람·정정·삭제·처리정지 요구(`/privacy-request`). 칸 배치는 공개 폼과 같다 */
export const privacyRequestClassNames: PrivacyRequestClassNames = {
  root: 'flex flex-col gap-6',
  title: 'text-3xl leading-tight font-extrabold tracking-tight text-balance md:text-4xl',
  intro: 'flex max-w-prose flex-col gap-3',
  introList: 'flex list-disc flex-col gap-1 ps-6',
  warning: noticeClass('warning'),
  ...fieldClassNames,
  fieldset: 'border-line rounded-card flex flex-col gap-3 border p-4',
  legend: `${labelClass} px-1`,
  input: inputClass,
  checkRow: 'flex items-start gap-2',
  check: checkClass,
  checkLabel: 'min-w-0',
  privacy: 'border-line bg-surface-raised rounded-card flex flex-col gap-2 border p-4',
  privacyTitle: 'text-xl font-bold',
  privacyList: 'flex flex-col',
  privacyTerm: 'font-bold',
  privacyValue: 'mb-2',
  link: `${standaloneLinkClass} font-bold`,
  submit: `${primaryButtonClass} self-start`,
  submitError: alertClass,
  done: `${successClass} max-w-prose`,
  doneTitle: 'text-2xl font-bold',
  doneList: 'flex flex-col',
};
