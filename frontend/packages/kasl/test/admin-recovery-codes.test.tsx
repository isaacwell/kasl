// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type * as LiveRegionModule from '../src/headless/a11y/live-region.tsx';
import { announce } from '../src/headless/a11y/live-region.tsx';
import { RecoveryCodeList } from '../src/admin/auth/RecoveryCodeList.tsx';

/*
 * 복구 코드 상자의 [복사] 결과. 화면 낭독기 알림과 눈에 보이는 글로 함께 알리고,
 * 클립보드 API가 없는 주소(http 등)에서도 실패를 보인다.
 */
vi.mock('../src/headless/a11y/live-region.tsx', async (importOriginal) => ({
  ...(await importOriginal<typeof LiveRegionModule>()),
  announce: vi.fn(),
}));

const CODES = ['AAAA-BBBB-CCCC', 'DDDD-EEEE-FFFF'];

function stubClipboard(clipboard: Partial<Clipboard> | undefined): void {
  Object.defineProperty(navigator, 'clipboard', { value: clipboard, configurable: true });
}

beforeEach(() => {
  vi.mocked(announce).mockClear();
});

afterEach(() => {
  cleanup();
  stubClipboard(undefined);
});

describe('RecoveryCodeList 복사', () => {
  it('복사하면 코드를 줄마다 하나씩 쓰고, 복사했다는 글을 보이고 알린다', async () => {
    // Given
    const writeText = vi.fn(() => Promise.resolve());
    stubClipboard({ writeText });
    render(<RecoveryCodeList codes={CODES} />);

    // When
    fireEvent.click(screen.getByRole('button', { name: '복사' }));

    // Then
    expect(
      await screen.findByText('복구 코드 2개를 복사했습니다. 안전한 곳에 붙여 넣어 보관해 주세요.'),
    ).toBeDefined();
    expect(writeText).toHaveBeenCalledWith('AAAA-BBBB-CCCC\nDDDD-EEEE-FFFF');
    // 색만이 아니라 색조 이름("완료")이 글로 붙는다. 알림은 알림 상자를 그린 뒤 effect가 보내므로 그것을 기다린다
    await waitFor(() => {
      expect(announce).toHaveBeenLastCalledWith(
        '완료: 복구 코드 2개를 복사했습니다. 안전한 곳에 붙여 넣어 보관해 주세요.',
        'polite',
      );
    });
  });

  it('다시 누르면 같은 결과도 다시 알린다', async () => {
    // Given
    stubClipboard({ writeText: () => Promise.resolve() });
    render(<RecoveryCodeList codes={CODES} />);
    const button = screen.getByRole('button', { name: '복사' });
    fireEvent.click(button);
    await screen.findByText(/복사했습니다/);

    // When
    fireEvent.click(button);

    // Then
    await vi.waitFor(() => {
      expect(announce).toHaveBeenCalledTimes(2);
    });
    expect(screen.getAllByText(/복사했습니다/)).toHaveLength(1);
  });

  it('클립보드 쓰기가 거부되면 실패와 직접 선택해 복사하는 법을 보이고 바로 알린다', async () => {
    // Given
    stubClipboard({
      writeText: () => Promise.reject(new DOMException('denied', 'NotAllowedError')),
    });
    render(<RecoveryCodeList codes={CODES} />);

    // When
    fireEvent.click(screen.getByRole('button', { name: '복사' }));

    // Then
    const message =
      '복사하지 못했습니다. 위의 코드를 직접 선택해 복사하거나, 따로 옮겨 적거나 인쇄해 주세요.';
    expect(await screen.findByText(message)).toBeDefined();
    await waitFor(() => {
      expect(announce).toHaveBeenLastCalledWith(`오류: ${message}`, 'assertive');
    });
  });

  it('클립보드 API가 없는 주소(보안 컨텍스트가 아님)에서도 실패를 보인다', async () => {
    // Given
    stubClipboard(undefined);
    render(<RecoveryCodeList codes={CODES} />);

    // When
    fireEvent.click(screen.getByRole('button', { name: '복사' }));

    // Then
    expect(await screen.findByText(/복사하지 못했습니다/)).toBeDefined();
  });
});
