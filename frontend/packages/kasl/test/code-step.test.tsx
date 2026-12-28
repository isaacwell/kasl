// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useLayoutEffect, useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../src/api/errors.ts';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';
import { type SignupClock, SignupDeadline } from '../src/member/signup-deadline.tsx';
import type { MemberCodeExtension } from '../src/member/types.ts';
import { CodeStep } from '../src/site/code-step.tsx';
import { expectVisibleText } from './visible-helpers.ts';

/*
 * 인증 코드 단계의 시간 제한 (KWCAG 6.2.1 응답시간 조절, 제작기법 176~178쪽): 남은 시간의 글, 2분 전 예고,
 * 1분 전 경고 대화상자와 [시간 연장]. 서버의 연장 규칙(10번, 100분)은 백엔드 테스트가 본다.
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

function extension(minutes: number, left: number): MemberCodeExtension {
  return {
    expiresAt: new Date(Date.now() + minutes * MINUTE).toISOString(),
    expiresInSeconds: minutes * 60,
    extensionsLeft: left,
  };
}

function setup(onExtend = vi.fn(() => Promise.resolve(extension(10, 9)))) {
  render(
    <>
      <LiveRegion />
      <CodeStep
        email="new@example.com"
        sentAt={Date.now()}
        classNames={{}}
        heading="2단계: 인증 코드 입력"
        submitLabel="확인"
        describeFailure={() => '실패했습니다'}
        onVerify={() => Promise.resolve()}
        onExtend={onExtend}
        onResend={() => Promise.resolve()}
      />
    </>,
  );
  return { onExtend };
}

const timeText = () => document.querySelector('[data-kasl-member-code-time]')!.textContent;

describe('인증 코드 단계: 시간 제한 안내', () => {
  it('처음부터 남은 시간과 연장할 수 있다는 것을 글로 보인다', () => {
    setup();

    expect(timeText()).toContain('약 10분 남음');
    expect(timeText()).toContain(
      '[시간 연장]을 눌러 같은 코드를 지금부터 10분 동안 사용할 수 있습니다',
    );
    expect(timeText()).toContain('남은 연장 10번');
    expect(screen.getByRole('button', { name: '시간 연장' })).toBeTruthy();
  });

  it('8분에 알림 영역으로 예고만 한다(대화상자는 아직 없다)', async () => {
    setup();

    await advance(8 * MINUTE - 1);
    expect(polite()).toBe('');
    await advance(1);

    expect(polite()).toBe(
      '인증 코드를 입력할 수 있는 시간이 2분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
    );
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('9분(만료 1분 전)에 경고 대화상자를 띄우고 초점을 [시간 연장]으로 옮긴다', async () => {
    setup();

    await advance(9 * MINUTE);

    const dialog = screen.getByRole('alertdialog', { name: '인증 코드 입력 시간이 곧 끝납니다' });
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('남은 연장 10번');
    expect(document.activeElement?.textContent).toBe('시간 연장');
  });

  it('그린 뒤 시계를 맞추기 전에 경고 시각이 지나도(기기가 바쁘거나 잠들었다 깸) 경고를 띄운다', async () => {
    const sentAt = Date.now();
    // 같은 커밋의 레이아웃 효과에서 시각만 9분 1초 뒤로 옮긴다: 단계의 시계(useEffect)가 타이머를 걸기 전에 시간이 흐른 것
    function TimePasses() {
      useLayoutEffect(() => {
        vi.setSystemTime(sentAt + 9 * MINUTE + 1000);
      }, []);
      return null;
    }
    render(
      <>
        <LiveRegion />
        <CodeStep
          email="new@example.com"
          sentAt={sentAt}
          classNames={{}}
          heading="2단계: 인증 코드 입력"
          submitLabel="확인"
          describeFailure={() => '실패했습니다'}
          onVerify={() => Promise.resolve()}
          onExtend={() => Promise.resolve(extension(10, 9))}
          onResend={() => Promise.resolve()}
        />
        <TimePasses />
      </>,
    );
    await advance(0);

    expect(
      screen.getByRole('alertdialog', { name: '인증 코드 입력 시간이 곧 끝납니다' }),
    ).toBeTruthy();
  });

  it('[닫기]로 닫으면 연장하지 않고 그 기한에는 다시 띄우지 않는다', async () => {
    const { onExtend } = setup();
    await advance(9 * MINUTE);

    fireEvent.click(screen.getByRole('button', { name: '닫기' }));
    await advance(30_000);

    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(onExtend).not.toHaveBeenCalled();
  });

  it('기한이 지나면 대화상자를 닫고 다시 받으라고 한 번 알린다', async () => {
    setup();

    await advance(10 * MINUTE);

    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(polite()).toBe(
      '인증 코드의 기한이 지났습니다. [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
    );
    expect(screen.getByRole('button', { name: '시간 연장' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
  });
});

describe('인증 코드 단계: 시간 연장', () => {
  it('경고의 [시간 연장]은 서버에서 같은 코드를 늘리고 새 기한을 알린 뒤 대화상자를 닫는다', async () => {
    const { onExtend } = setup();
    await advance(9 * MINUTE);

    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '시간 연장' }),
    );
    await advance(0);

    expect(onExtend).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(polite()).toMatch(/^시간을 연장했습니다\. 코드는 .+까지 사용할 수 있습니다\.$/);
    expect(timeText()).toContain('약 10분 남음');
    expect(timeText()).toContain('남은 연장 9번');
  });

  it('늘린 기한을 따라 다시 예고하고 경고한다', async () => {
    setup();
    await advance(5 * MINUTE);
    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    // 연장한 때부터 9분 뒤(처음부터 14분)에 경고가 뜬다. 처음 기한(10분)에는 끝나지 않는다
    await advance(5 * MINUTE);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(timeText()).not.toContain('기한이 지났습니다');
    await advance(4 * MINUTE);
    expect(screen.getByRole('alertdialog')).toBeTruthy();
  });

  it('더 연장할 수 없다는 서버의 답(409)이면 그 글을 알리고 [시간 연장]을 쓸 수 없게 하며 [코드 다시 받기]를 권한다', async () => {
    const onExtend = vi.fn(() =>
      Promise.reject(
        new ApiError('conflict', 409, {
          code: 'code-extension-limit',
          detail: '이 인증 코드는 더 연장할 수 없습니다(코드 하나에 10번까지).',
        }),
      ),
    );
    setup(onExtend);

    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    expect(
      screen
        .getByText('이 인증 코드는 더 연장할 수 없습니다(코드 하나에 10번까지).')
        .getAttribute('role'),
    ).toBe('alert');
    expect(screen.getByRole('button', { name: '시간 연장' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
    expect(timeText()).toContain('[코드 다시 받기]를 눌러 새 코드를 받아 주세요');
  });

  it('연장을 다 쓴 코드의 경고는 연장 대신 [코드 다시 받기]를 권하고 초점은 [닫기]로 간다', async () => {
    setup(vi.fn(() => Promise.resolve(extension(10, 0))));
    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    await advance(9 * MINUTE);

    const dialog = screen.getByRole('alertdialog');
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('[코드 다시 받기]');
    expect(document.activeElement?.textContent).toBe('닫기');
  });
});

describe('가입 정보 입력 단계의 남은 시간과 연장', () => {
  /** 부모(가입 화면)처럼 기한을 들고 있는 틀 */
  function setupSignup(
    onExtend = vi.fn(() => Promise.resolve(extension(30, 9))),
    onRestart = vi.fn(),
    extensionsLeft = 10,
  ) {
    function Holder() {
      const [clock, setClock] = useState<SignupClock>({
        expiresAt: Date.now() + 30 * MINUTE,
        extensionsLeft,
      });
      return (
        <SignupDeadline
          clock={clock}
          classNames={{}}
          onExtend={onExtend}
          onExtended={setClock}
          onRestart={onRestart}
        />
      );
    }
    const { container } = render(
      <>
        <LiveRegion />
        <Holder />
      </>,
    );
    const time = () => container.querySelector('[data-kasl-signup-time]')?.textContent ?? '';
    return { container, onExtend, onRestart, time };
  }

  it('처음부터 끝 시각과 남은 분, [시간 연장]으로 30분 늘릴 수 있다는 것을 글로 보인다', () => {
    const { time } = setupSignup();

    expect(time()).toContain('약 30분 남음');
    expect(time()).toContain(
      '[시간 연장]을 눌러 지금부터 30분 더 사용할 수 있습니다(남은 연장 10번)',
    );
    expect(screen.getByRole('button', { name: '시간 연장' })).toBeTruthy();
  });

  it('2분 전에 알림 영역으로 예고하고, 1분 전에 경고 대화상자를 띄워 초점을 [시간 연장]으로 옮긴다', async () => {
    setupSignup();

    await advance(28 * MINUTE);
    expect(polite()).toBe('가입을 마칠 시간이 2분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.');
    expect(screen.queryByRole('alertdialog')).toBeNull();

    await advance(MINUTE);
    const dialog = screen.getByRole('alertdialog', { name: '가입을 마칠 시간이 곧 끝납니다' });
    expect(
      document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent,
    ).toContain('남은 연장 10번');
    expect(document.activeElement?.textContent).toBe('시간 연장');
  });

  it('[시간 연장]을 누르면 서버에서 늘리고 새 기한을 알리며 경고를 닫는다', async () => {
    const { onExtend, time } = setupSignup();
    await advance(29 * MINUTE);

    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '시간 연장' }),
    );
    await advance(0);

    expect(onExtend).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(polite()).toMatch(/^시간을 연장했습니다\. .*까지 가입을 마쳐 주세요\.$/);
    expect(time()).toContain('남은 연장 9번');
    expect(time()).toContain('약 30분 남음');
  });

  it('더 늘릴 수 없다는 거절(409 code-extension-limit)이면 알리고 [시간 연장]을 누를 수 없게 둔다', async () => {
    const onExtend = vi.fn(() =>
      Promise.reject(
        new ApiError('conflict', 409, {
          code: 'code-extension-limit',
          detail: '더 연장할 수 없습니다.',
        }),
      ),
    );
    const { container, time } = setupSignup(onExtend);

    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));
    await advance(0);

    expect(container.querySelector('p[role="alert"]')?.textContent).toMatch(
      /^더 연장할 수 없습니다\. .*까지 가입을 마쳐 주세요\.$/,
    );
    expect(screen.getByRole('button', { name: '시간 연장' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
    expect(time()).toContain('더 연장할 수 없습니다.');
  });

  it('지나면 한 번 알리고 이메일 인증으로 돌아가는 버튼을 보인다', async () => {
    const { container, onRestart } = setupSignup();

    await advance(30 * MINUTE);

    const expired = container.querySelector('[data-kasl-signup-deadline="expired"]') as HTMLElement;
    expect(expired.textContent).toContain('가입을 마칠 시간이 지났습니다.');
    fireEvent.click(within(expired).getByRole('button', { name: '이메일 인증 다시 하기' }));
    expect(onRestart).toHaveBeenCalledTimes(1);
  });
});

describe('인증 코드 단계: 이미 보낸 코드를 이어 쓸 때', () => {
  function setupReused(sentAt: number) {
    return (
      <CodeStep
        email="new@example.com"
        sentAt={sentAt}
        initialClock={{ expiresInSeconds: 4 * 60, extensionsLeft: 3 }}
        classNames={{}}
        heading="이메일 인증"
        submitLabel="인증하고 등록"
        changeEmailLabel="작성 화면으로 돌아가기"
        onChangeEmail={() => undefined}
        describeFailure={() => '실패했습니다'}
        onVerify={() => Promise.resolve()}
        onExtend={() => Promise.resolve(extension(10, 2))}
        onResend={() => Promise.resolve()}
      />
    );
  }

  it('서버가 알려 준 남은 시간과 연장 수로 시작하고 그 기한을 따라 경고한다', async () => {
    render(setupReused(Date.now()));

    expect(timeText()).toContain('약 4분 남음');
    expect(timeText()).toContain('남은 연장 3번');
    await advance(3 * MINUTE);
    expect(screen.getByRole('alertdialog')).toBeTruthy();
  });

  it('새 코드를 받으면(sentAt이 바뀌면) 처음 기한과 연장 수로 돌아간다', async () => {
    const { rerender } = render(setupReused(Date.now()));
    await advance(MINUTE);
    rerender(setupReused(Date.now()));
    await advance(0);

    expect(timeText()).toContain('약 10분 남음');
    expect(timeText()).toContain('남은 연장 10번');
  });

  it('주소를 바꾸러 돌아가는 버튼의 글을 바꿀 수 있다', () => {
    render(setupReused(Date.now()));

    expect(screen.getByRole('button', { name: '작성 화면으로 돌아가기' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: '이메일 주소 변경' })).toBeNull();
  });
});

describe('남은 분은 반올림한다', () => {
  it('방금 받은 코드의 기한이 기기의 시계보다 조금 뒤여도 10분을 11분이라고 하지 않는다', () => {
    render(
      <CodeStep
        email="new@example.com"
        sentAt={Date.now() + 700}
        classNames={{}}
        heading="인증 코드 입력"
        submitLabel="확인"
        describeFailure={() => '실패했습니다'}
        onVerify={() => Promise.resolve()}
        onExtend={() => Promise.resolve(extension(10, 9))}
        onResend={() => Promise.resolve()}
      />,
    );
    expect(timeText()).toContain('약 10분 남음');
  });
});

describe('인증 코드 단계: 앞 단계를 거쳐 다시 받은 코드', () => {
  it('resent면 "새 코드를 보냈다"를 화면에 보이고 한 번 읽어 준다', async () => {
    render(
      <>
        <LiveRegion />
        <CodeStep
          email="new@example.com"
          sentAt={Date.now()}
          classNames={{}}
          heading="새 이메일의 인증 코드 입력"
          submitLabel="확인"
          describeFailure={() => '실패했습니다'}
          onVerify={() => Promise.resolve()}
          onExtend={() => Promise.resolve(extension(10, 9))}
          onRestart={() => undefined}
          resent
        />
      </>,
    );
    const text =
      'new@example.com 주소로 새 코드를 보냈습니다. 앞서 받은 코드는 사용할 수 없습니다.';
    await advance(500);

    expectVisibleText(text);
    expect(polite()).toContain(text);
  });
});
