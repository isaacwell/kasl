// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ActionStatus, useActionStatus } from '../src/admin/ActionStatus.tsx';
import { useAuth } from '../src/admin/auth/AuthProvider.tsx';
import type { LaunchChecklistView, LaunchStepView } from '../src/api/types.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 사이트 공개 준비의 따라가기: 준비 목록의 [하러 가기]로 들어간 화면 위의 막대, 저장 뒤 다시 읽기(`onWrite`),
 * 그 단계를 마치면 막대와 저장 버튼 곁의 상태 줄이 "다음 할 일"로 잇는 것.
 */

const LAUNCH = 'GET /api/admin/dashboard/launch-checklist';
const SAVE = 'PUT /api/admin/launch-test';

const step = (overrides: Partial<LaunchStepView>): LaunchStepView => ({
  code: 'site-name',
  order: 200,
  label: '사이트 이름',
  reason: '페이지 제목과 검색 결과에 사용되는 이름입니다.',
  duty: 'RECOMMENDED',
  basis: null,
  state: 'OPEN',
  stateNote: null,
  link: 'site-settings-basic',
  linkId: null,
  deferrable: true,
  deferred: null,
  ...overrides,
});

const checklist = (steps: LaunchStepView[], next: string | null): LaunchChecklistView => ({
  total: steps.length,
  done: steps.filter((each) => each.state === 'DONE').length,
  deferred: steps.filter((each) => each.deferred !== null && each.state !== 'DONE').length,
  steps,
  next,
});

const CONTACTS = step({
  code: 'policy-contacts',
  order: 400,
  label: '개인정보 처리방침에 기재하는 정보',
  duty: 'REQUIRED',
  basis: '개인정보 보호법 제30조 ① 제6호',
  link: 'policy-contacts',
  deferrable: false,
});

/** 저장하는 버튼 하나와 상태 줄이 있는 테스트 화면. 저장은 관리자 API의 쓰기다 */
function SaveTestPage() {
  const { client } = useAuth();
  const status = useActionStatus();
  return (
    <>
      <PageHeading>저장 테스트</PageHeading>
      <button
        type="button"
        onClick={() => {
          status.start();
          void client.put('/api/admin/launch-test', {}).then(() => {
            status.succeed();
          });
        }}
      >
        저장
      </button>
      <ActionStatus state={status.state} />
    </>
  );
}

const TEST_APP = {
  routes: [{ path: '/launch-test', page: SaveTestPage, title: '저장 테스트', menu: 'notice' }],
};

/** 저장하면 사이트 이름 단계가 끝나는 서버 */
function backendWhereSaveFinishes() {
  let saved = false;
  return createBackend({
    [ME]: () => json(200, me()),
    [LAUNCH]: () =>
      json(
        200,
        saved
          ? checklist([step({ state: 'DONE' }), CONTACTS], 'policy-contacts')
          : checklist([step({}), CONTACTS], 'site-name'),
      ),
    [SAVE]: () => {
      saved = true;
      return json(200, {});
    },
  });
}

const trailBar = () => screen.queryByRole('region', { name: '사이트 공개 준비 따라가기' });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
  localStorage.clear();
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('사이트 공개 준비 따라가기', () => {
  it('따라가지 않으면 대시보드 밖에서 준비 목록을 묻지 않고 막대도 없다', async () => {
    const backend = backendWhereSaveFinishes();
    mountApp(backend.client, '/launch-test', TEST_APP);
    await heading('저장 테스트');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await screen.findByText(/에 저장했습니다\.$/);

    expect(backend.count(LAUNCH)).toBe(0);
    expect(trailBar()).toBeNull();
  });

  it('[하러 가기]로 들어간 화면 위에 막대가 있고, 저장해 그 단계를 마치면 막대와 상태 줄이 다음 할 일로 잇는다', async () => {
    const backend = backendWhereSaveFinishes();
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(section.getByRole('link', { name: '사이트 이름 하러 가기' }));
    // 들어간 화면(사이트 설정) 위에 막대가 있다. 따라가는 단계는 탭 저장소에 있어 다른 화면으로 옮겨도 남는다
    expect(await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' })).toBeDefined();
    expect(trailBar()?.textContent).toContain('사이트 공개 준비 1/2단계');
    expect(trailBar()?.textContent).toContain('지금 하는 일: 사이트 이름');

    mountApp(backend.client, '/launch-test', TEST_APP);
    await heading('저장 테스트');
    const bar = await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });
    expect(bar.getAttribute('data-kasl-launch-trail')).toBe('following');
    const before = backend.count(LAUNCH);

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    // 쓰기가 성공하면 준비 목록을 다시 읽고, 단계를 마쳤으면 막대가 바뀌고 한 번 읽힌다
    await waitFor(() => {
      expect(trailBar()?.getAttribute('data-kasl-launch-trail')).toBe('finished');
    });
    expect(backend.count(LAUNCH)).toBeGreaterThan(before);
    expect(trailBar()?.textContent).toContain('사이트 이름을 마쳤습니다.');
    const next = within(trailBar() as HTMLElement).getByRole('link', {
      name: '다음 할 일: 개인정보 처리방침에 기재하는 정보로 가기',
    });
    expect(next.getAttribute('href')).toMatch(/\/site-settings\?tab=privacy#kasl-policy-contacts$/);
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-live] [role="status"]')?.textContent).toContain(
        '사이트 이름을 마쳤습니다. 다음 할 일: 개인정보 처리방침에 기재하는 정보로 가기',
      );
    });
    // 저장 버튼 곁의 상태 줄에도 같은 링크가 있다(읽히는 영역 밖)
    const status = document.querySelector('[data-kasl-action-status="done"]')
      ?.parentElement as HTMLElement;
    const statusLink = within(status).getByRole('link', {
      name: '다음 할 일: 개인정보 처리방침에 기재하는 정보로 가기',
    });
    expect(statusLink.closest('[role="status"]')).toBeNull();

    // 다음 할 일을 누르면 그 단계를 따라간다
    act(() => {
      fireEvent.click(statusLink);
    });
    await waitFor(() => {
      expect(trailBar()?.textContent).toContain('지금 하는 일: 개인정보 처리방침에 기재하는 정보');
    });
  });

  it('연락처를 저장해도 안내 문구 선택이 남으면 마쳤다고 하지 않고, 막대와 상태 줄이 그 자리로 잇는다', async () => {
    let saves = 0;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LAUNCH]: () =>
        json(
          200,
          checklist(
            [
              step({
                ...CONTACTS,
                state: saves > 1 ? 'DONE' : 'OPEN',
                link: saves === 1 ? 'access-response-notice' : 'policy-contacts',
              }),
            ],
            saves > 1 ? null : 'policy-contacts',
          ),
        ),
      [SAVE]: () => {
        saves += 1;
        return json(200, {});
      },
    });
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(
      section.getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' }),
    );
    await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });
    mountApp(backend.client, '/launch-test', TEST_APP);
    await heading('저장 테스트');
    await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });
    const name = '남은 일: 개인정보 열람 요구에 답변할 때 추가하는 안내 문구로 가기';
    expect(screen.queryByRole('link', { name })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(screen.getAllByRole('link', { name })).toHaveLength(2);
    });
    expect(trailBar()?.getAttribute('data-kasl-launch-trail')).toBe('following');
    expect(
      within(trailBar() as HTMLElement)
        .getByRole('link', { name })
        .getAttribute('href'),
    ).toMatch(/\/site-settings\?tab=privacy#kasl-retention-access-response$/);
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-live] [role="status"]')?.textContent).toContain(
        name,
      );
    });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(trailBar()?.textContent).toContain('개인정보 처리방침에 기재하는 정보를 마쳤습니다.');
    });
    expect(screen.queryByRole('link', { name })).toBeNull();
  });

  it('마친 뒤 링크로 들어가지 않고 다음 단계도 마치면 막대가 방금 마친 단계를 알린다', async () => {
    let saves = 0;
    const states = () => [
      step({ state: saves > 0 ? 'DONE' : 'OPEN' }),
      step({ ...CONTACTS, state: saves > 1 ? 'DONE' : 'OPEN' }),
      step({ code: 'terms-draft', order: 500, label: '이용약관 초안' }),
    ];
    const nextOf = ['site-name', 'policy-contacts', 'terms-draft'];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LAUNCH]: () => json(200, checklist(states(), nextOf[saves] ?? null)),
      [SAVE]: () => {
        saves += 1;
        return json(200, {});
      },
    });
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(section.getByRole('link', { name: '사이트 이름 하러 가기' }));
    await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });
    mountApp(backend.client, '/launch-test', TEST_APP);
    await heading('저장 테스트');
    await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(trailBar()?.textContent).toContain('사이트 이름을 마쳤습니다.');
    });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(trailBar()?.textContent).toContain('개인정보 처리방침에 기재하는 정보를 마쳤습니다.');
    });
    expect(trailBar()?.textContent).not.toContain('사이트 이름을 마쳤습니다.');
    expect(trailBar()?.textContent).toContain('다음 할 일: 이용약관 초안');
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-live] [role="status"]')?.textContent).toContain(
        '개인정보 처리방침에 기재하는 정보를 마쳤습니다. 다음 할 일: 이용약관 초안',
      );
    });
  });

  it('[이 안내 닫기]와 대시보드 열기는 따라가기를 끝낸다', async () => {
    const backend = backendWhereSaveFinishes();
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(section.getByRole('link', { name: '사이트 이름 하러 가기' }));
    const bar = await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });

    fireEvent.click(within(bar).getByRole('button', { name: '이 안내 닫기' }));
    await waitFor(() => {
      expect(trailBar()).toBeNull();
    });

    // 다시 따라가다가 [준비 목록으로](대시보드)로 돌아오면 끝난다
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    fireEvent.click(
      within(await screen.findByRole('region', { name: '사이트 공개 준비' })).getByRole('link', {
        name: '사이트 이름 하러 가기',
      }),
    );
    const again = await screen.findByRole('region', { name: '사이트 공개 준비 따라가기' });
    fireEvent.click(within(again).getByRole('link', { name: '준비 목록으로' }));
    await heading('대시보드');
    await waitFor(() => {
      expect(trailBar()).toBeNull();
    });
    mountApp(backend.client, '/launch-test', TEST_APP);
    await heading('저장 테스트');
    expect(trailBar()).toBeNull();
  });

  it('다른 탭에서 이메일을 확인하고 돌아오면 대시보드의 준비 목록도 다시 읽는다', async () => {
    const mail = { code: 'mail-check', order: 100, label: '이메일 확인', link: 'account' };
    let verified = false;
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          verified
            ? me({ email: 'first@example.org' })
            : me({ email: null, emailVerified: false, pendingEmail: 'first@example.org' }),
        ),
      [LAUNCH]: () =>
        json(
          200,
          checklist(
            [step({ ...mail, state: verified ? 'DONE' : 'OPEN' }), CONTACTS],
            verified ? 'policy-contacts' : 'mail-check',
          ),
        ),
    });
    mountApp(backend.client, '/', TEST_APP);
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    expect(section.getByRole('link', { name: '이메일 확인 하러 가기' })).toBeDefined();

    verified = true;
    fireEvent(document, new Event('visibilitychange'));

    await waitFor(() => {
      expect(section.queryByRole('link', { name: '이메일 확인 하러 가기' })).toBeNull();
    });
  });
});
