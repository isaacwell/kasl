// @vitest-environment jsdom
/// <reference types="vite/client" />
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmDialog, ReasonDialog } from '../src/admin/index.ts';
import { ConfirmDialog as HeadlessConfirmDialog } from '../src/headless/index.ts';
import { ConfirmStep } from '../src/member/parts.tsx';
import { ConfirmDialog as SiteConfirmDialog } from '../src/site-ui/index.ts';

/*
 * 확인 대화상자의 버튼 순서는 관리자·회원·공개 화면이 같다: [취소]가 먼저, 확인(위험한 동작)이 끝.
 * 화면마다 다르면 오가는 사람이 같은 자리를 눌러 반대 동작을 하게 된다.
 */
afterEach(cleanup);

function buttonNames(dialog: HTMLElement): string[] {
  return within(dialog)
    .getAllByRole('button')
    .map((button) => button.textContent.trim())
    .filter((name) => name !== '');
}

describe('확인 대화상자의 버튼 순서', () => {
  it('관리자 ConfirmDialog: 취소가 먼저, 확인이 끝', () => {
    render(
      <ConfirmDialog
        open
        danger
        title="규칙 삭제"
        description="되돌릴 수 없습니다."
        confirmLabel="규칙 삭제"
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />,
    );
    const names = buttonNames(screen.getByRole('alertdialog', { name: '규칙 삭제' }));
    expect(names.at(-1)).toBe('규칙 삭제');
    expect(names.indexOf('취소')).toBeLessThan(names.indexOf('규칙 삭제'));
  });

  it('관리자 ConfirmDialog의 children: 설명과 버튼 사이에 있고, 열 때 읽히는 설명에는 들어가지 않으며 처음 초점은 취소다', () => {
    render(
      <ConfirmDialog
        open
        title="통지 보내기"
        description="아래 내용을 보냅니다."
        confirmLabel="통지 보내기"
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      >
        <p>통지할 글</p>
      </ConfirmDialog>,
    );
    const dialog = screen.getByRole('alertdialog', { name: '통지 보내기' });
    const description = document.getElementById(dialog.getAttribute('aria-describedby') ?? '');
    expect(description?.textContent).toBe('아래 내용을 보냅니다.');
    const content = within(dialog).getByText('통지할 글');
    const cancel = within(dialog).getByRole('button', { name: '취소' });
    const follows = Node.DOCUMENT_POSITION_FOLLOWING;
    expect(description?.compareDocumentPosition(content)).toBe(follows);
    expect(content.compareDocumentPosition(cancel)).toBe(follows);
    expect(document.activeElement).toBe(cancel);
  });

  it('관리자 ReasonDialog: 취소가 먼저, 확인이 끝', () => {
    render(
      <ReasonDialog
        open
        title="계정 정지"
        description="로그인할 수 없게 됩니다."
        confirmLabel="계정 정지"
        reasonLabel="사유"
        reasonExample="예: 퇴사함"
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />,
    );
    const names = buttonNames(screen.getByRole('dialog', { name: '계정 정지' }));
    expect(names.at(-1)).toBe('계정 정지');
    expect(names.indexOf('취소')).toBeLessThan(names.indexOf('계정 정지'));
  });

  it('회원 ConfirmStep(탈퇴·동의 철회·패스키 삭제·연결 해제): 취소가 먼저, 확인이 끝이고 처음 초점은 취소다', () => {
    render(
      <ConfirmStep
        open
        danger
        title="정말 탈퇴할까요?"
        body="되돌릴 수 없습니다."
        confirmLabel="탈퇴하기"
        busy={false}
        error={null}
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
        classNames={{}}
      />,
    );
    const dialog = screen.getByRole('alertdialog', { name: '정말 탈퇴할까요?' });
    const names = buttonNames(dialog);
    expect(names.at(-1)).toBe('탈퇴하기');
    expect(names[0]).toBe('취소');
    expect(document.activeElement?.textContent).toBe('취소');
  });
});

/** 공개 화면의 확인 대화상자: 모양 없는 것(headless)과 기본 모양을 입힌 것(site-ui). 회원·댓글·사이트 화면이 이 둘을 쓴다 */
describe.each([
  { name: 'headless ConfirmDialog', Component: HeadlessConfirmDialog },
  { name: 'site-ui ConfirmDialog', Component: SiteConfirmDialog },
])('$name', ({ Component }) => {
  function Sample({
    onConfirm,
    onCancel = () => undefined,
    ...props
  }: {
    onConfirm: () => void;
    onCancel?: () => void;
    busy?: boolean;
    error?: string | null;
  }) {
    const [open, setOpen] = useState(false);
    return (
      <>
        <button
          type="button"
          onClick={() => {
            setOpen(true);
          }}
        >
          글 삭제
        </button>
        <Component
          open={open}
          danger
          title="글을 삭제할까요?"
          description="되돌릴 수 없습니다."
          confirmLabel="삭제"
          busy={false}
          error={null}
          {...props}
          onConfirm={onConfirm}
          onCancel={() => {
            onCancel();
            setOpen(false);
          }}
        />
      </>
    );
  }

  function openSample(props: Parameters<typeof Sample>[0]) {
    render(<Sample {...props} />);
    const opener = screen.getByRole('button', { name: '글 삭제' });
    opener.focus();
    fireEvent.click(opener);
    return { opener, dialog: screen.getByRole('alertdialog', { name: '글을 삭제할까요?' }) };
  }

  it('버튼은 [취소], 확인 둘뿐이고 처음 초점은 [취소]이며 설명이 대화상자에 연결된다', () => {
    const { dialog } = openSample({ onConfirm: vi.fn() });
    expect(within(dialog).getAllByRole('button')).toHaveLength(2);
    expect(buttonNames(dialog)).toEqual(['취소', '삭제']);
    expect(document.activeElement?.textContent).toBe('취소');
    const description = document.getElementById(dialog.getAttribute('aria-describedby') ?? '');
    expect(description?.textContent).toBe('되돌릴 수 없습니다.');
  });

  it.each(['버튼', 'Esc'])(
    '취소(%s)하면 확인을 부르지 않고 닫히며 연 버튼으로 초점이 돌아간다',
    (how) => {
      const onConfirm = vi.fn();
      const { opener, dialog } = openSample({ onConfirm });
      if (how === 'Esc') fireEvent.keyDown(dialog, { key: 'Escape' });
      else fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
      expect(screen.queryByRole('alertdialog')).toBeNull();
      expect(document.activeElement).toBe(opener);
      expect(onConfirm).not.toHaveBeenCalled();
    },
  );

  it('바깥을 눌러도 닫히지 않는다', () => {
    const { dialog } = openSample({ onConfirm: vi.fn() });
    fireEvent.click(document.querySelector('[data-kasl-backdrop]') as HTMLElement);
    expect(screen.getByRole('alertdialog')).toBe(dialog);
  });

  it('처리 중에는 확인을 다시 누를 수 없고 [취소]·Esc로도 닫히지 않는다', () => {
    const onConfirm = vi.fn();
    const onCancel = vi.fn();
    const { dialog } = openSample({ onConfirm, onCancel, busy: true });
    for (const button of within(dialog).getAllByRole('button')) {
      // 초점을 잃지 않게 disabled가 아니라 aria-disabled다
      expect(button.getAttribute('aria-disabled')).toBe('true');
      expect((button as HTMLButtonElement).disabled).toBe(false);
      fireEvent.click(button);
    }
    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(onConfirm).not.toHaveBeenCalled();
    expect(onCancel).not.toHaveBeenCalled();
    expect(screen.getByRole('alertdialog')).toBe(dialog);
  });

  it('실패한 이유는 안의 알림 자리에 보인다. 이유가 없어도 자리는 있다', () => {
    const { dialog } = openSample({ onConfirm: vi.fn(), error: '삭제하지 못했습니다.' });
    expect(within(dialog).getByRole('alert').textContent).toBe('삭제하지 못했습니다.');
    cleanup();
    const empty = openSample({ onConfirm: vi.fn() });
    expect(within(empty.dialog).getByRole('alert').textContent).toBe('');
  });
});

/** 공개 댓글 화면의 소스. 확인 대화상자를 직접 조립하지 않는지와, 인라인 폼의 버튼 차례를 본다 */
const commentSources = import.meta.glob<string>(
  [
    '../src/comment/Comments.tsx',
    '../src/comment/MyComments.tsx',
    '../src/comment/DeleteDialog.tsx',
  ],
  { eager: true, query: '?raw', import: 'default' },
);
const commentSource = (name: string) => {
  const source = commentSources[`../src/comment/${name}`];
  if (source === undefined) throw new Error(`${name}이 없습니다`);
  return source;
};

/**
 * 대화상자를 직접 조립하면 [취소]가 둘이 되거나 처리 중 다시 누르기를 막지 못하기 쉽다.
 * 버튼 차례와 처리 중 막기는 위에서 본 공용 부품이 지킨다.
 */
describe('공개 댓글 삭제 대화상자는 공용 부품을 쓴다', () => {
  it.each(['Comments.tsx', 'MyComments.tsx'])(
    '%s: DeleteDialog를 쓰고 Dialog를 직접 조립하지 않는다',
    (file) => {
      expect(commentSource(file)).toContain('<DeleteDialog');
      expect(commentSource(file)).not.toContain('headless/Dialog.tsx');
    },
  );

  it('DeleteDialog.tsx: 공용 ConfirmDialog를 쓴다', () => {
    expect(commentSource('DeleteDialog.tsx')).toContain("from '../headless/ConfirmDialog.tsx'");
    expect(commentSource('DeleteDialog.tsx')).not.toContain('headless/Dialog.tsx');
  });
});

/**
 * 인라인 확인 폼(비회원 댓글 삭제: 비밀번호로 삭제, 이메일로 삭제 확인 링크 받기)도 대화상자와 같은 차례다.
 * 대화상자가 아니라 댓글 아래에 열리는 폼이라 위의 대화상자 검사가 보지 못한다.
 */
describe('공개 댓글의 인라인 삭제 폼의 버튼 순서', () => {
  it('Comments.tsx GuestDeleteForm: 두 폼 모두 [취소]가 확인 버튼보다 앞에 있다', () => {
    const source = commentSource('Comments.tsx');
    const start = source.indexOf('function GuestDeleteForm(');
    expect(start).toBeGreaterThan(-1);
    const body = source.slice(start, source.indexOf('\nfunction ', start + 1));
    const blocks = [...body.matchAll(/<p className=\{classNames\.actions\}>[\s\S]*?<\/p>/gu)].map(
      (match) => match[0],
    );
    const confirms = ["'kasl.comment.confirmDelete'", "'kasl.comment.forgot.send'"];
    expect(blocks).toHaveLength(confirms.length);
    for (const [index, block] of blocks.entries()) {
      const cancel = block.indexOf("'kasl.comment.action.cancel'");
      expect(cancel).toBeGreaterThan(-1);
      expect(cancel).toBeLessThan(block.indexOf(confirms[index] ?? ''));
    }
  });
});
