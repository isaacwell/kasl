// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { FORMAT_READOUT_ATTRIBUTE, FormatReadout } from '../src/editor/FormatReadout.tsx';

/*
 * 눈으로 보이는 "현재 서식 읽기" 결과. 에디터(Tiptap) 없이 상자만 그린다.
 * 같은 문장이 낭독기 알림에도 나가는지, 커서 이동으로 사라지는지는 E2E(`e2e/editor.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const TEXT = '본문 문단. 굵게, 기울임. 글자 색 빨강 #b42318. 언어 영어(en)';

function renderReadout(onClose: () => void = () => undefined) {
  return render(
    <div>
      <FormatReadout
        text={TEXT}
        label="현재 서식"
        closeText="닫기"
        closeLabel="현재 서식 닫기"
        onClose={onClose}
      />
    </div>,
  );
}

describe('현재 서식 상자', () => {
  it('알린 문장을 그대로 이름과 함께 보인다', () => {
    const { container } = renderReadout();

    const box = container.querySelector(`[${FORMAT_READOUT_ATTRIBUTE}]`);
    expect(box?.textContent).toContain(`현재 서식 ${TEXT}`);
  });

  it('live 영역이 아니다: 새로 그려져도 낭독기가 한 번 더 읽지 않는다', () => {
    const { container } = renderReadout();

    const box = container.querySelector(`[${FORMAT_READOUT_ATTRIBUTE}]`);
    expect(box).not.toBeNull();
    for (let node: Element | null = box; node !== null; node = node.parentElement) {
      expect(node.getAttribute('aria-live')).toBeNull();
      expect(['status', 'alert', 'log']).not.toContain(node.getAttribute('role'));
    }
    expect(box?.querySelector('[aria-live], [role="status"], [role="alert"]')).toBeNull();
    // 초점을 받는 닫기 버튼이 있어 aria-hidden으로 숨기지 않는다
    expect(box?.closest('[aria-hidden="true"]')).toBeNull();
  });

  it('[닫기]와 Esc로 닫는다. 닫기 버튼의 이름은 보이는 글을 포함한다', () => {
    const onClose = vi.fn();
    renderReadout(onClose);

    const close = screen.getByRole('button', { name: '현재 서식 닫기' });
    expect(close.textContent).toBe('닫기');
    fireEvent.click(close);
    expect(onClose).toHaveBeenCalledTimes(1);

    fireEvent.keyDown(close, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('그려질 때 초점을 가져가지 않는다', () => {
    const outside = document.createElement('button');
    document.body.append(outside);
    outside.focus();

    renderReadout();

    expect(document.activeElement).toBe(outside);
    outside.remove();
  });
});
