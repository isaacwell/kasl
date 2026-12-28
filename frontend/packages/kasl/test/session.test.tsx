// @vitest-environment jsdom
import {
  act,
  cleanup,
  fireEvent,
  render,
  renderHook,
  screen,
  within,
} from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SessionCountdown, SessionTimeoutWarning } from '../src/admin/SessionTimeoutWarning.tsx';
import { focusByCode } from '../src/headless/a11y/focus.tsx';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';
import { useSessionTimeout } from '../src/site/session.ts';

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

function setup(keepAlive = vi.fn(() => Promise.resolve())) {
  const onLogin = vi.fn();
  const onExpire = vi.fn();
  render(
    <>
      <LiveRegion />
      <button type="button">work</button>
      <button type="button">other</button>
      <SessionTimeoutWarning keepAlive={keepAlive} onLogin={onLogin} onExpire={onExpire} />
    </>,
  );
  return { keepAlive, onLogin, onExpire, work: screen.getByRole('button', { name: 'work' }) };
}

describe('SessionTimeoutWarning: 단계', () => {
  it('13분에 aria-live로 예고만 한다 (화면과 초점은 그대로)', async () => {
    const { work } = setup();
    focusByCode(work);

    await advance(13 * MINUTE - 1);
    expect(polite()).toBe('');
    await advance(1);

    expect(polite()).toBe('입력이 없어 2분 뒤 자동으로 로그아웃됩니다.');
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(work);
  });

  it('14분에 경고 대화상자를 띄우고 초점을 [계속 작업]으로 옮긴다', async () => {
    const { keepAlive } = setup();

    await advance(14 * MINUTE);

    const dialog = screen.getByRole('alertdialog', { name: '곧 로그아웃됩니다' });
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('1분 뒤 자동으로 로그아웃됩니다');
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '계속 작업' }));
    // 경고창으로 옮긴 초점은 코드가 옮긴 것이라 세션을 늘리지 않는다
    expect(keepAlive).not.toHaveBeenCalled();
  });

  it('남은 시간을 매초 알리지 않는다: 예고 뒤 경고 전까지 알림이 더 없다', async () => {
    setup();
    await advance(13 * MINUTE);
    const region = document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="status"]`)!;
    const message = region.firstChild;

    await advance(9000);

    expect(region.firstChild).toBe(message);
  });

  it('[계속 작업]을 한 번 누르면 서버에 알리고 경고가 닫히며 시계가 처음부터 다시 돈다', async () => {
    const { keepAlive, work } = setup();
    focusByCode(work);
    await advance(14 * MINUTE);

    fireEvent.click(screen.getByRole('button', { name: '계속 작업' }));
    await advance(0);

    expect(keepAlive).toHaveBeenCalledOnce();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(polite()).toBe('로그인 시간을 연장했습니다.');
    expect(document.activeElement).toBe(work);

    // 다음 경고는 연장한 때부터 14분 뒤다(누른 직후의 활동 신호가 간격 끝에 한 번 더 가면 최대 1분 늦어진다)
    await advance(14 * MINUTE - 1);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await advance(MINUTE + 1);
    expect(screen.getByRole('alertdialog')).toBeDefined();
  });

  it('연장에 실패하면 경고를 닫지 않고 다시 누르라고 알린다', async () => {
    setup(vi.fn(() => Promise.reject(new Error('offline'))));
    await advance(14 * MINUTE);

    fireEvent.click(screen.getByRole('button', { name: '계속 작업' }));
    await advance(0);

    expect(screen.getByRole('alertdialog')).toBeDefined();
    expect(within(screen.getByRole('alertdialog')).getByRole('alert').textContent).toContain(
      '연장하지 못했습니다',
    );
  });

  it('경고는 Esc로 닫히지 않는다', async () => {
    setup();
    await advance(14 * MINUTE);

    fireEvent.keyDown(screen.getByRole('alertdialog'), { key: 'Escape' });

    expect(screen.getByRole('alertdialog')).toBeDefined();
  });

  it('15분에 만료를 알리고, 버튼을 눌렀을 때만 로그인 화면으로 간다', async () => {
    const { onExpire, onLogin, keepAlive } = setup();

    await advance(15 * MINUTE);

    expect(screen.getByRole('alertdialog', { name: '로그아웃되었습니다' })).toBeDefined();
    expect(onExpire).toHaveBeenCalledOnce();
    expect(onLogin).not.toHaveBeenCalled();
    expect(keepAlive).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: '로그인 화면으로' }));
    expect(onLogin).toHaveBeenCalledOnce();
  });
});

describe('SessionTimeoutWarning: 활동 신호', () => {
  it('키보드 입력이 있으면 서버에 알리고 시계를 되돌린다', async () => {
    const { keepAlive, work } = setup();
    await advance(5 * MINUTE);

    fireEvent.keyDown(work, { key: 'a' });
    await advance(0);
    expect(keepAlive).toHaveBeenCalledOnce();

    await advance(13 * MINUTE - 1);
    expect(polite()).toBe('');
    await advance(1);
    expect(polite()).toContain('2분 뒤');
  });

  it('신호는 최대 1분에 한 번이고, 그 사이의 활동은 간격이 끝날 때 한 번 더 보낸다', async () => {
    const { keepAlive, work } = setup();
    await advance(2 * MINUTE);

    fireEvent.keyDown(work, { key: 'a' });
    await advance(10_000);
    fireEvent.click(work);
    await advance(20_000);
    fireEvent.scroll(document);
    expect(keepAlive).toHaveBeenCalledTimes(1);

    await advance(30_000);
    expect(keepAlive).toHaveBeenCalledTimes(2);
    await advance(5 * MINUTE);
    expect(keepAlive).toHaveBeenCalledTimes(2);
  });

  it('시계는 서버에 마지막으로 알린 시각부터 잰다 (화면만 시간을 늘리지 않는다)', async () => {
    const keepAlive = vi.fn(() => Promise.reject(new Error('offline')));
    const { work } = setup(keepAlive);
    await advance(10 * MINUTE);

    fireEvent.keyDown(work, { key: 'a' });
    await advance(0);
    expect(keepAlive).toHaveBeenCalledOnce();

    // 서버가 연장하지 않았으므로 처음 기준 14분에 경고가 뜬다
    await advance(4 * MINUTE);
    expect(screen.getByRole('alertdialog')).toBeDefined();
  });

  it('사용자가 옮긴 초점은 활동이고, 코드가 옮긴 초점은 활동이 아니다', async () => {
    const { keepAlive, work } = setup();
    await advance(5 * MINUTE);

    focusByCode(work);
    await advance(0);
    expect(keepAlive).not.toHaveBeenCalled();

    // 화면 낭독기로 읽어 내려가며 다른 요소에 초점이 닿은 경우 (키 입력 이벤트 없이 focusin만 온다)
    screen.getByRole('button', { name: 'other' }).focus();
    await advance(0);
    expect(keepAlive).toHaveBeenCalledOnce();
  });

  it('화면이 값을 넣은 입력란의 선택 변경은 활동이 아니고, 초점이 있는 입력란이나 문서의 선택 변경은 활동이다', async () => {
    const { keepAlive } = setup();
    const field = document.createElement('input');
    document.body.append(field);
    await advance(5 * MINUTE);

    // 서버의 값으로 칸을 채우면 브라우저가 그 입력란에서 selectionchange를 낸다(초점은 없다)
    fireEvent(field, new Event('selectionchange', { bubbles: true }));
    await advance(0);
    expect(keepAlive).not.toHaveBeenCalled();

    // 사용자가 그 칸에서 커서를 옮긴 경우(초점을 옮긴 활동의 신호가 모두 나간 뒤)
    field.focus();
    await advance(2 * MINUTE);
    keepAlive.mockClear();
    fireEvent(field, new Event('selectionchange', { bubbles: true }));
    await advance(0);
    expect(keepAlive).toHaveBeenCalledOnce();

    // 화면 낭독기로 읽어 내려가며 문서의 선택이 바뀐 경우
    await advance(MINUTE);
    fireEvent(document, new Event('selectionchange'));
    await advance(0);
    expect(keepAlive).toHaveBeenCalledTimes(2);
  });

  it('마우스 이동만으로는 활동으로 보지 않는다', async () => {
    const { keepAlive, work } = setup();
    await advance(5 * MINUTE);

    fireEvent.mouseMove(work);
    fireEvent.mouseOver(work);
    await advance(0);

    expect(keepAlive).not.toHaveBeenCalled();
  });

  it('경고가 뜬 뒤에는 일반 입력으로 연장되지 않는다 ([계속 작업]만)', async () => {
    const { keepAlive } = setup();
    await advance(14 * MINUTE);

    fireEvent.keyDown(screen.getByRole('button', { name: '계속 작업' }), { key: 'Tab' });
    await advance(0);

    expect(keepAlive).not.toHaveBeenCalled();
    expect(screen.getByRole('alertdialog')).toBeDefined();
  });
});

describe('머리글의 자동 로그아웃 남은 시간', () => {
  function setupWithCountdown(keepAlive = vi.fn(() => Promise.resolve())) {
    render(
      <>
        <LiveRegion />
        <header>
          <SessionCountdown />
        </header>
        <button type="button">work</button>
        <SessionTimeoutWarning keepAlive={keepAlive} onLogin={vi.fn()} />
      </>,
    );
    const countdown = () => document.querySelector('[data-kasl-session-countdown]');
    return { keepAlive, countdown, work: screen.getByRole('button', { name: 'work' }) };
  }

  it('남은 분을 보이고 시간이 지나면 줄어든다. 알림 영역이 아니라서 화면 낭독기가 계속 읽지 않는다', async () => {
    const { countdown } = setupWithCountdown();
    await advance(0);

    expect(countdown()?.textContent).toContain('자동 로그아웃까지 15분');
    await advance(5 * MINUTE);
    expect(countdown()?.textContent).toContain('자동 로그아웃까지 10분');
    expect(countdown()?.closest('[aria-live], [role="status"], [role="alert"]')).toBeNull();
    expect(polite()).toBe('');
  });

  it('입력이 있으면 다시 센다', async () => {
    const { keepAlive, countdown, work } = setupWithCountdown();
    await advance(5 * MINUTE);
    expect(countdown()?.textContent).toContain('10분');

    fireEvent.keyDown(work, { key: 'a' });
    await advance(0);

    expect(keepAlive).toHaveBeenCalledOnce();
    expect(countdown()?.textContent).toContain('15분');
  });

  it('[연장]은 [계속 작업]과 같다: 서버에 알리고 처음부터 다시 센다', async () => {
    const { keepAlive, countdown } = setupWithCountdown();
    await advance(5 * MINUTE);

    fireEvent.click(screen.getByRole('button', { name: '연장' }));
    await advance(0);

    expect(keepAlive).toHaveBeenCalled();
    expect(polite()).toBe('로그인 시간을 연장했습니다.');
    expect(countdown()?.textContent).toContain('15분');
  });

  it('[연장]에 실패하면 알림 영역으로 알린다', async () => {
    setupWithCountdown(vi.fn(() => Promise.reject(new Error('offline'))));
    await advance(5 * MINUTE);

    fireEvent.click(screen.getByRole('button', { name: '연장' }));
    await advance(0);

    const alert = document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`);
    expect(alert?.textContent).toContain('연장하지 못했습니다');
  });

  it('만료되면 남은 시간을 감춘다', async () => {
    const { countdown } = setupWithCountdown();
    await advance(15 * MINUTE);

    expect(countdown()).toBeNull();
  });
});

describe('useSessionTimeout: 다시 로그인', () => {
  it('만료된 뒤 화면을 새로 열지 않고 다시 로그인하면 새 세션을 처음부터 센다', async () => {
    const { result, rerender } = renderHook(
      ({ enabled }: { enabled: boolean }) =>
        useSessionTimeout({
          idleTimeout: 15 * MINUTE,
          keepAlive: () => Promise.resolve(),
          enabled,
        }),
      { initialProps: { enabled: true } },
    );
    await advance(15 * MINUTE);
    expect(result.current.stage).toBe('expired');

    rerender({ enabled: false });
    rerender({ enabled: true });
    expect(result.current.stage).toBe('active');
    await advance(15 * MINUTE);
    expect(result.current.stage).toBe('expired');
  });
});
