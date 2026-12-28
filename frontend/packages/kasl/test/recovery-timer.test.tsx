// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { RecoveryTimer, type RecoveryClock, clockOf } from '../src/admin/auth/RecoveryPage.tsx';
import { ApiError } from '../src/api/errors.ts';
import type { RecoveryExtension } from '../src/api/types.ts';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';

/*
 * 관리자 복구의 제한 세션 시간 (KWCAG 6.2.1·WCAG 2.2.1): 남은 시간의 글, 2분 전 예고, 1분 전 경고 대화상자와
 * [시간 연장]. 인증 코드의 `CodeStep`과 같은 단계다. 서버의 연장 규칙(10번, 165분, 감사 기록)은 백엔드 테스트가 본다.
 */

const MINUTE = 60_000;

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  document.body.replaceChildren();
});

const polite = () =>
  document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="status"]`)!.textContent;

async function advance(ms: number): Promise<void> {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });
}

function extension(minutes: number, left: number): RecoveryExtension {
  return {
    expiresAt: new Date(Date.now() + minutes * MINUTE).toISOString(),
    expiresInSeconds: minutes * 60,
    extensionsLeft: left,
  };
}

/** 복구 화면처럼 연장한 시계를 들고 있는 틀 */
function Harness({
  initial,
  onExtend,
  onExpired,
}: {
  initial: RecoveryClock;
  onExtend: () => Promise<RecoveryExtension>;
  onExpired: () => void;
}) {
  const [clock, setClock] = useState(initial);
  return (
    <RecoveryTimer clock={clock} onExtend={onExtend} onExtended={setClock} onExpired={onExpired} />
  );
}

function setup(
  onExtend = vi.fn(() => Promise.resolve(extension(15, 9))),
  initial: RecoveryClock = clockOf(extension(15, 10)),
) {
  const onExpired = vi.fn();
  render(
    <>
      <LiveRegion />
      <Harness initial={initial} onExtend={onExtend} onExpired={onExpired} />
    </>,
  );
  return { onExtend, onExpired };
}

const timeText = () => document.querySelector('[data-kasl-recovery-time]')!.textContent;

describe('복구 제한 세션: 시간 제한 안내', () => {
  it('처음부터 끝나는 시각, 남은 시간과 연장할 수 있다는 것을 글로 보인다', () => {
    setup();

    expect(timeText()).toContain('약 15분 남음');
    expect(timeText()).toContain('[시간 연장]을 눌러 지금부터 15분 동안 이어 갈 수 있습니다');
    expect(timeText()).toContain('남은 연장 10번');
    expect(screen.getByRole('button', { name: '시간 연장' })).toBeTruthy();
  });

  it('13분(끝나기 2분 전)에 알림 영역으로 예고만 한다(대화상자는 아직 없다)', async () => {
    setup();

    await advance(13 * MINUTE - 1);
    expect(polite()).toBe('');
    await advance(1);

    expect(polite()).toBe(
      '패스키를 등록할 수 있는 시간이 2분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
    );
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('14분(끝나기 1분 전)에 경고 대화상자를 띄우고 초점을 [시간 연장]으로 옮긴다', async () => {
    setup();

    await advance(14 * MINUTE);

    const dialog = screen.getByRole('alertdialog', { name: '복구 시간이 곧 끝납니다' });
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('남은 연장 10번');
    expect(document.activeElement?.textContent).toBe('시간 연장');
  });

  it('[닫기]로 닫으면 연장하지 않고 그 시각에는 다시 띄우지 않는다', async () => {
    const { onExtend } = setup();
    await advance(14 * MINUTE);

    fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: '닫기' }));
    await advance(10_000);

    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(onExtend).not.toHaveBeenCalled();
  });

  it('경고는 Esc로도 닫힌다', async () => {
    setup();
    await advance(14 * MINUTE);

    fireEvent.keyDown(screen.getByRole('alertdialog'), { key: 'Escape' });

    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('경고의 [시간 연장]은 서버에서 늘리고 새 시각을 알린 뒤 대화상자를 닫는다', async () => {
    const { onExtend } = setup();
    await advance(14 * MINUTE);

    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '시간 연장' }),
    );
    await advance(0);

    expect(onExtend).toHaveBeenCalledOnce();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(polite()).toContain('시간을 연장했습니다.');
    expect(timeText()).toContain('남은 연장 9번');
  });

  it('늘린 시각을 따라 다시 예고하고 경고한다', async () => {
    setup();
    await advance(14 * MINUTE);
    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '시간 연장' }),
    );
    await advance(0);

    await advance(13 * MINUTE);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await advance(MINUTE);

    expect(screen.getByRole('alertdialog')).toBeTruthy();
  });

  it('더 연장할 수 없다는 서버의 답(409)이면 알리고 [시간 연장]을 쓸 수 없게 한다', async () => {
    const onExtend = vi.fn(() =>
      Promise.reject(new ApiError('conflict', 409, { code: 'recovery-extension-limit' })),
    );
    setup(onExtend);

    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    expect(screen.getByText(/복구 시간을 더 연장할 수 없습니다/).getAttribute('role')).toBe(
      'alert',
    );
    expect(screen.getByRole('button', { name: '시간 연장' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
    expect(timeText()).toContain('더 연장할 수 없습니다');
  });

  it('연장을 다 쓴 경고는 지금 등록하라고 하고 초점은 [닫기]로 간다', async () => {
    setup(undefined, clockOf(extension(15, 0)));

    await advance(14 * MINUTE);

    const dialog = screen.getByRole('alertdialog');
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('지금 등록해 주세요');
    expect(within(dialog).queryByRole('button', { name: '시간 연장' })).toBeNull();
    expect(document.activeElement?.textContent).toBe('닫기');
  });

  it('끝나면 한 번 알린다(onExpired)', async () => {
    const { onExpired } = setup();

    await advance(15 * MINUTE);

    expect(onExpired).toHaveBeenCalled();
  });

  it('제한 세션이 이미 끝났다는 서버의 답(401)이면 끝난 것으로 본다', async () => {
    const onExtend = vi.fn(() =>
      Promise.reject(new ApiError('unauthorized', 401, { code: 'recovery-session-expired' })),
    );
    const { onExpired } = setup(onExtend);

    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    expect(onExpired).toHaveBeenCalled();
  });
});
