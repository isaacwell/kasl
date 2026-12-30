// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import type { ExposureFindingView } from '../src/admin/exposure/exposure-api.ts';
import { HiddenDecisionDialog } from '../src/admin/exposure/HiddenDecisionDialog.tsx';

/*
 * 숨긴 글의 처리를 글마다 고르는 대화상자. 기한과 서버의 처리는 백엔드 테스트(`ExposuresTest`)가,
 * 화면의 흐름은 화면 E2E(`e2e/exposure.spec.ts`)가 본다.
 */

afterEach(cleanup);

const HIDDEN: ExposureFindingView = {
  id: 3,
  targetType: 'example-post',
  targetId: 24,
  label: '봄 행사 참가자 안내',
  topGrade: 'CERTAIN',
  listed: false,
  status: 'HIDDEN',
  origin: 'SCAN',
  firstFoundAt: '2026-12-01T00:00:00Z',
  checkedAt: '2026-12-01T00:00:00Z',
  handledByName: '김관리',
  handledAt: '2026-12-01T00:00:00Z',
  note: null,
  version: 1,
  findings: [],
  adminPath: null,
  hideable: true,
  authorEditedAt: null,
  recheck: null,
  contentViewable: false,
  contentClosed: false,
  adminEditable: true,
  hideDeadline: '2026-12-31T00:00:00Z',
  remainingDays: 5,
  overdueDays: null,
  trashed: false,
  deletion: null,
};

/** 관리 화면이 없어 목록에서 지우는 종류의 글(다루는 메뉴가 없으면 최고관리자만 지운다) */
const deletable = (
  patch: Partial<NonNullable<ExposureFindingView['deletion']>> = {},
): Partial<ExposureFindingView> => ({
  adminEditable: false,
  deletion: {
    menu: null,
    restorable: false,
    notice: '붙인 이미지도 함께 삭제됩니다.',
    locked: null,
    purgeCheck: 'FREE',
    notifiesAuthor: false,
    ...patch,
  },
});

const account = (superAdmin: boolean, permissions: AdminMe['permissions'] = []): AdminMe =>
  ({ superAdmin, permissions }) as unknown as AdminMe;

const EDITED: Partial<ExposureFindingView> = {
  status: 'AUTHOR_EDITED',
  adminEditable: false,
  authorEditedAt: '2026-12-10T00:00:00Z',
  recheck: [],
};

// 주소가 없는 경우는 null로 받는다(undefined를 넘기면 기본값이 쓰인다)
function renderDialog(
  patch: Partial<ExposureFindingView> = {},
  path: string | null = '/content?post=24',
  me: AdminMe = account(true),
) {
  const onConfirm = vi.fn();
  render(
    <HiddenDecisionDialog
      row={{ ...HIDDEN, ...patch }}
      name="봄 행사 참가자 안내"
      maxDays={30}
      path={path ?? undefined}
      me={me}
      busy={false}
      onConfirm={onConfirm}
      onCancel={() => undefined}
    />,
  );
  return { onConfirm };
}

const choices = () => screen.getByRole('radiogroup', { name: /처리 방법/ });
const radio = (name: string) => screen.getByRole<HTMLInputElement>('radio', { name });
const proceed = () => {
  fireEvent.click(screen.getByRole('button', { name: '선택한 대로 진행' }));
};

/** 그 요소의 `aria-describedby`가 가리키는 글 */
function description(element: HTMLElement): string {
  return (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ');
}

describe('HiddenDecisionDialog', () => {
  it('선택지는 삭제·수정한 뒤 공개·숨김 해제 셋이고, 처음에는 아무것도 고르지 않았다', () => {
    renderDialog();

    const radios = screen.getAllByRole<HTMLInputElement>('radio');
    expect(radios.map((each) => each.value)).toEqual(['delete', 'fix', 'unhide']);
    expect(radios.filter((each) => each.checked)).toEqual([]);
  });

  it('기한과 남은 날, 자동으로 처리하지 않는다는 것, 작성자에게 알리지 않는다는 것을 늘 보인다', () => {
    renderDialog();

    const text = screen.getByRole('dialog').textContent;
    expect(text).toContain(
      '숨긴 때부터 30일 안에 하나를 꼭 선택해야 하고, 기한은 늘릴 수 없습니다.',
    );
    expect(text).toContain('기한이 지나도 자동으로 삭제하거나 다시 공개하지 않습니다.');
    expect(text).toContain('(남은 날 5일)');
    expect(text).toContain('숨긴 사실을 작성자에게 자동으로 알리지 않습니다.');
  });

  it('기한이 지났으면 며칠 지났는지 보인다', () => {
    renderDialog({ remainingDays: null, overdueDays: 3 });

    expect(screen.getByRole('dialog').textContent).toContain('(기한 3일 지남)');
  });

  it('법 근거를 펼치면 정보통신망법의 조항을 보인다', () => {
    renderDialog();

    fireEvent.click(screen.getByRole('button', { name: /처리 방법의 관련 법령/ }));

    expect(screen.getByRole('dialog').textContent).toContain('제44조의3 ②, 제44조의2 ④ 후단');
  });

  it('고르지 않고 진행하면 선택 묶음에 오류를 잇고 진행하지 않는다', () => {
    const { onConfirm } = renderDialog();

    proceed();

    expect(choices().getAttribute('aria-invalid')).toBe('true');
    expect(description(choices())).toContain('처리 방법을 선택해 주세요.');
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it.each([
    ['삭제', 'delete'],
    ['수정한 뒤 공개', 'fix'],
    ['숨김 해제', 'unhide'],
  ])('"%s"를 고르고 진행하면 그것을 넘긴다', (label, choice) => {
    const { onConfirm } = renderDialog();

    fireEvent.click(radio(label));
    proceed();

    expect(onConfirm).toHaveBeenCalledExactlyOnceWith(choice);
  });

  it('작성자가 고쳤고 다시 검사에서 찾은 것이 없으면 "수정한 뒤 공개"를 고를 수 있다', () => {
    const { onConfirm } = renderDialog(EDITED, '/comments/8');

    fireEvent.click(radio('수정한 뒤 공개'));
    proceed();

    expect(description(radio('수정한 뒤 공개'))).toContain('다시 검사에서 찾은 것이 없습니다.');
    expect(onConfirm).toHaveBeenCalledExactlyOnceWith('fix');
  });

  it.each<[string, Partial<ExposureFindingView>, AdminMe]>([
    ['다루는 메뉴가 없는 글을 최고관리자가', deletable(), account(true)],
    [
      '메뉴가 있는 글을 그 메뉴의 삭제 권한이 있는 관리자가',
      deletable({ menu: 'notes' }),
      account(false, ['notes:DELETE']),
    ],
  ])('관리 화면이 없는 종류: %s 삭제를 고를 수 있다', (_name, patch, me) => {
    const { onConfirm } = renderDialog(patch, null, me);

    fireEvent.click(radio('삭제'));
    proceed();

    expect(description(radio('삭제'))).toContain('이 목록에서 바로 삭제합니다.');
    expect(onConfirm).toHaveBeenCalledExactlyOnceWith('delete');
  });

  it.each<[string, Partial<ExposureFindingView>, AdminMe, string]>([
    [
      '다루는 메뉴가 없는 글을 최고관리자가 아닌 관리자가',
      deletable(),
      account(false, ['exposure:UPDATE']),
      '이 종류의 글은 최고관리자만 삭제할 수 있어 선택할 수 없습니다.',
    ],
    [
      '그 메뉴의 수정 권한만 있는 관리자가',
      deletable({ menu: 'notes' }),
      account(false, ['exposure:UPDATE', 'notes:UPDATE']),
      '이 글을 다루는 메뉴의 삭제 권한이 없어 선택할 수 없습니다.',
    ],
    [
      '처리 중인 신고가 있는 글을',
      deletable({ locked: '처리 중인 신고가 있어 삭제할 수 없습니다.' }),
      account(true),
      '처리 중인 신고가 있어 삭제할 수 없습니다.',
    ],
  ])(
    '관리 화면이 없는 종류: %s 지우려 하면 고를 수 없고 이유를 잇는다',
    (_name, patch, me, reason) => {
      const { onConfirm } = renderDialog(patch, null, me);

      fireEvent.click(radio('삭제'));
      proceed();

      expect(radio('삭제').getAttribute('aria-disabled')).toBe('true');
      expect(radio('삭제').checked).toBe(false);
      expect(description(radio('삭제'))).toContain(reason);
      expect(onConfirm).not.toHaveBeenCalled();
    },
  );

  it.each<[string, Partial<ExposureFindingView>, string | null, string, string]>([
    [
      '지울 관리 화면의 주소를 모르는 글',
      {},
      null,
      '삭제',
      '이 글을 삭제할 관리 화면을 찾을 수 없어 선택할 수 없습니다.',
    ],
    [
      '작성자만 고칠 수 있는데 아직 고치지 않은 글',
      { adminEditable: false },
      '/comments/3',
      '수정한 뒤 공개',
      '이 글은 작성자만 수정할 수 있어 아직 선택할 수 없습니다.',
    ],
    [
      '작성자가 고쳤지만 찾은 것이 남은 글',
      {
        ...EDITED,
        recheck: [{ field: 'body', kind: 'PHONE', grade: 'SUSPECT', count: 1, list: false }],
      },
      '/comments/9',
      '수정한 뒤 공개',
      '개인정보로 보이는 값이 남아 있어 선택할 수 없습니다.',
    ],
    [
      '고칠 관리 화면의 주소를 모르는 글',
      {},
      null,
      '수정한 뒤 공개',
      '이 글을 수정할 관리 화면을 찾을 수 없어 선택할 수 없습니다.',
    ],
  ])('%s: 고를 수 없게 두고 이유를 잇는다', (_name, patch, path, label, reason) => {
    const { onConfirm } = renderDialog(patch, path);

    fireEvent.click(radio(label));
    proceed();

    expect(radio(label).getAttribute('aria-disabled')).toBe('true');
    expect(radio(label).checked).toBe(false);
    expect(description(radio(label))).toContain(reason);
    expect(onConfirm).not.toHaveBeenCalled();
  });
});
