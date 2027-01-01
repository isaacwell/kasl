import { readFileSync, readdirSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { visitorAssistantClassNames } from '../src/ai/site.tsx';
import { boardClassNames } from '../src/board/site.ts';
import { commentClassNames } from '../src/comment/site.tsx';
import { memberClassNames } from '../src/member/site.tsx';
import { copyrightClassNames } from '../src/moderation/site.ts';
import {
  alertClass,
  dialogClassNames,
  fieldClassNames,
  fieldErrorClass,
  formReplyClassNames,
  noticeBoxClass,
  privacyClassNames,
  selectClassNames,
  successClass,
} from '../src/site-ui/classes.ts';
import {
  primaryButtonClass,
  dangerButtonClass,
  inputClass,
  subtleButtonClass,
} from '../src/site-ui/parts.tsx';
import { noticeClass } from '../src/ui/Alert.tsx';
import { buttonClass as uiButtonClass } from '../src/ui/Button.tsx';
import {
  DIALOG_ACTIONS_CLASS,
  DIALOG_BACKDROP_CLASS,
  DIALOG_PANEL_CLASS,
  DIALOG_TITLE_CLASS,
} from '../src/ui/Dialog.tsx';
import {
  controlClass,
  countClass,
  errorClass,
  helpClass,
  helpRowClass,
  labelClass,
  labelRowClass,
  optionalClass,
  requiredClass,
  selectControlClass,
} from '../src/ui/form.tsx';
import { PAGINATION_CLASS_NAMES } from '../src/ui/pagination.tsx';
import { TABS_CLASS_NAMES } from '../src/ui/Tabs.tsx';
import { toggleButtonClass } from '../src/ui/ToggleButton.tsx';

/*
 * 공개 화면의 기본 부품은 관리자 화면과 같은 원천(`@isaacwell/kasl/ui`)에서 모양을 받는다.
 * 공개 쪽에 클래스 문자열을 복사해 두면 관리자 부품만 바뀌고 공개 화면은 옛 모양에 머문다.
 * 이 테스트는 공개 기본 클래스가 `/ui`의 값과 같은지, 모듈 화면의 알림 상자·칸 오류가 아이콘을 함께 그리는지 본다.
 */

describe('공개 기본 부품의 원천', () => {
  it('버튼·입력란·선택 칸은 기본 UI의 값이다', () => {
    expect(primaryButtonClass).toBe(uiButtonClass('primary'));
    expect(subtleButtonClass).toBe(uiButtonClass('secondary'));
    expect(dangerButtonClass).toBe(uiButtonClass('danger'));
    expect(inputClass).toBe(controlClass);
    expect(selectClassNames.select).toBe(selectControlClass);
  });

  it('공개 폼의 칸 배치는 관리자 칸(FieldShell)과 같은 원천이고 회원·댓글·문의 답변 보기가 그대로 쓴다', () => {
    expect(fieldClassNames).toEqual({
      form: 'flex w-full kasl-form flex-col gap-7',
      field: 'flex flex-col gap-1.5',
      label: labelClass,
      required: requiredClass,
      optional: optionalClass,
      labelRow: labelRowClass,
      help: helpClass,
      helpRow: helpRowClass,
      counter: countClass,
      error: errorClass,
    });
    for (const classNames of [memberClassNames, commentClassNames, formReplyClassNames]) {
      for (const key of ['form', 'field', 'label', 'required', 'help', 'error'] as const) {
        expect(classNames[key], key).toBe(fieldClassNames[key]);
      }
    }
    expect(memberClassNames.labelRow).toBe(labelRowClass);
    expect(commentClassNames.counter).toBe(countClass);
  });

  it('문장 안의 링크는 밑줄로 본문과 구분한다(문의 답변 보기, 처리방침)', () => {
    expect(formReplyClassNames.link).toContain('underline');
    expect(privacyClassNames.link).toContain('underline');
  });

  it('알림 상자·칸 오류·대화상자는 기본 UI의 값이다', () => {
    expect(alertClass).toBe(noticeClass('danger'));
    expect(noticeBoxClass).toBe(noticeClass('info'));
    expect(successClass).toBe(noticeClass('success'));
    expect(fieldErrorClass).toBe(errorClass);
    expect(dialogClassNames).toEqual({
      dialog: DIALOG_PANEL_CLASS,
      dialogBackdrop: DIALOG_BACKDROP_CLASS,
      dialogTitle: DIALOG_TITLE_CLASS,
      dialogActions: DIALOG_ACTIONS_CLASS,
    });
  });

  /** 모듈의 기본 classNames에서 키마다 기대하는 원천. 값은 원천 그대로이거나 그 뒤에 자리 클래스(여백 등)만 붙는다 */
  const SOURCE: Record<string, string> = {
    button: primaryButtonClass,
    secondaryButton: subtleButtonClass,
    dangerButton: dangerButtonClass,
    submit: primaryButtonClass,
    searchButton: primaryButtonClass,
    input: inputClass,
    textarea: inputClass,
    searchInput: inputClass,
    select: selectControlClass,
    error: errorClass,
    alert: noticeClass('danger'),
    submitError: noticeClass('danger'),
    notice: noticeClass('info'),
    done: noticeClass('success'),
    dialog: DIALOG_PANEL_CLASS,
    dialogBackdrop: DIALOG_BACKDROP_CLASS,
    dialogTitle: DIALOG_TITLE_CLASS,
  };

  const MODULES = {
    memberClassNames,
    commentClassNames,
    visitorAssistantClassNames,
    boardClassNames,
    copyrightClassNames,
    formReplyClassNames,
    privacyClassNames,
  } as unknown as Record<string, Record<string, unknown>>;

  for (const [name, classNames] of Object.entries(MODULES)) {
    it(`${name}의 버튼·입력란·알림·대화상자·쪽 이동은 기본 UI에서 온다`, () => {
      for (const [key, source] of Object.entries(SOURCE)) {
        const value = classNames[key];
        if (value === undefined) continue;
        expect(typeof value, `${name}.${key}`).toBe('string');
        const text = value as string;
        expect(`${text} `.startsWith(`${source} `), `${name}.${key}: ${text}`).toBe(true);
      }
      const pagination = classNames['pagination'] as
        { link?: string; list?: string; gap?: string } | undefined;
      if (pagination !== undefined) {
        expect(pagination.link).toBe(PAGINATION_CLASS_NAMES.link);
        expect(pagination.list).toBe(PAGINATION_CLASS_NAMES.list);
        expect(pagination.gap).toBe(PAGINATION_CLASS_NAMES.gap);
      }
    });
  }

  it('회원의 내 정보 탭은 기본 UI의 탭에서 온다', () => {
    expect(memberClassNames.tabs?.list).toBe(TABS_CLASS_NAMES.list);
    expect(memberClassNames.tabs?.tab).toBe(TABS_CLASS_NAMES.tab);
    expect(memberClassNames.tabs?.panel).toContain(TABS_CLASS_NAMES.panel);
  });

  it('회원 화면의 [비밀번호 보기]는 기본 UI의 토글 버튼 모양이다', () => {
    expect(memberClassNames.passwordToggle).toBe(toggleButtonClass('md', 'shrink-0'));
  });
});

const SRC = path.resolve(import.meta.dirname, '../src');
/** 공개 화면 모듈의 코드(관리자 쪽 제외) */
const PUBLIC_DIRS = [
  'ai',
  'board',
  'comment',
  'commerce',
  'member',
  'moderation',
  'site',
  'site-ui',
];

function publicSources(): { file: string; text: string }[] {
  const out: { file: string; text: string }[] = [];
  for (const dir of PUBLIC_DIRS) {
    for (const entry of readdirSync(path.join(SRC, dir), { recursive: true, encoding: 'utf8' })) {
      const parts = entry.split(path.sep);
      if (!entry.endsWith('.tsx') || parts.includes('admin')) continue;
      // 이름은 OS와 관계없이 '/'로 잇는다(NOT_A_BOX와 오류 목록이 Windows에서도 같게)
      const file = [dir, ...parts].join('/');
      out.push({ file, text: readFileSync(path.join(SRC, file), 'utf8') });
    }
  }
  return out;
}

describe('모듈 화면의 알림 상자와 칸 오류', () => {
  /*
   * 알림 상자(`classNames.alert`·`notice`·`submitError`·`done`과 댓글의 `status`)는 첫 자식으로
   * 색조 아이콘(`ToneIcon`)을, 칸 오류(`classNames.error`)는 ⊗ 아이콘(`FieldErrorIcon`)을 그린다.
   * 사이트가 클래스를 바꿔도 뜻이 색만으로 전해지지 않게 한다(5.4.1).
   * 클래스를 단 요소의 여는 태그가 끝난 바로 다음 줄에 아이콘이 있어야 한다.
   */
  const BOX =
    /className=\{[^{}]*classNames\.(alert|notice|submitError|done|status|error)\b[^{}]*\}/g;
  /** 알림 상자가 아닌 자리(방문자 AI의 "작성하고 있습니다" 알림 영역) */
  const NOT_A_BOX = new Set(['ai/VisitorAssistant.tsx:status']);

  it('아이콘을 함께 그린다', () => {
    const missing: string[] = [];
    let checked = 0;
    for (const { file, text } of publicSources()) {
      for (const match of text.matchAll(BOX)) {
        const kind = match[1] ?? '';
        if (NOT_A_BOX.has(`${file}:${kind}`)) continue;
        checked += 1;
        const tagEnd = text.indexOf('>', match.index + match[0].length);
        const next = text.slice(tagEnd + 1, tagEnd + 200).trimStart();
        const icon = kind === 'error' ? '<FieldErrorIcon' : /^\{.*\? <ToneIcon|^<ToneIcon/;
        const ok = typeof icon === 'string' ? next.startsWith(icon) : icon.test(next);
        if (!ok) {
          const line = text.slice(0, match.index).split('\n').length;
          missing.push(`${file}:${String(line)} (${kind})`);
        }
      }
    }
    expect(missing).toEqual([]);
    // 찾는 식이 깨져 아무것도 보지 않은 채 통과하지 않게
    expect(checked).toBeGreaterThan(60);
  });
});
