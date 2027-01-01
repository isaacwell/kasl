// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Button, type MemberDetailSection, useUnsavedInput } from '../src/admin/index.ts';
import type { AdminMe } from '../src/api/types.ts';
import { createMemberAdmin } from '../src/member/admin/index.ts';
import { createSiteAdminApp, defineFeatureAdmin } from '../src/site/admin/index.ts';
import { defineFeature, defineSite } from '../src/site/index.ts';
import type { SiteModule } from '../src/site/index.ts';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { memberDetail } from './member-detail-fixtures.ts';
import { unmountAll } from './mounted.ts';

/*
 * 사이트의 기능이 관리자 회원 상세에 더하는 구역 (`defineFeatureAdmin({ memberDetailSections })`): 권한, 메뉴 등록, 결과를 알리는 줄, 초점, 오류.
 * 서버의 거절과 열람 기록은 데모의 `ClubGradeTest`가 본다.
 */

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

type Menu = AdminMe['menus'][number];

const menu = (key: string, personalData: boolean): Menu => ({
  key,
  label: key,
  group: 'ENGAGEMENT',
  zone: 'SITE',
  order: 10,
  personalData,
  actions: ['VIEW'],
});

const section = (overrides: Partial<MemberDetailSection> = {}): MemberDetailSection => ({
  id: 'grade',
  title: '동호회 등급',
  menu: 'grade',
  component: ({ memberId, status }) => (
    <Button
      onClick={() => {
        status.finish('등급을 저장했습니다.');
      }}
    >
      {`회원 ${memberId} 저장`}
    </Button>
  ),
  ...overrides,
});

const open = async (
  sections: readonly MemberDetailSection[],
  viewer: Pick<AdminMe, 'menus' | 'permissions' | 'superAdmin'>,
) => {
  const backend = createBackend({
    [ME]: () =>
      json(
        200,
        me({ ...viewer, menus: [menu('members', true), ...viewer.menus], superAdminFeatures: [] }),
      ),
    'GET /api/admin/members/2': () => json(200, memberDetail()),
    'GET /api/member/auth/signup-options': () =>
      json(200, {
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '2',
        keepLoginDays: 30,
        extensions: [],
      }),
  });
  const member = createMemberAdmin();
  mountApp(backend.client, '/members/2', {
    ...member,
    extensions: { memberDetailSections: sections },
  });
  await heading('회원: 이대기');
};

const viewer = {
  superAdmin: false,
  menus: [menu('grade', true)],
  permissions: ['members:VIEW', 'grade:VIEW'],
} satisfies Pick<AdminMe, 'menus' | 'permissions' | 'superAdmin'>;

const region = () => within(screen.getByRole('region', { name: '동호회 등급' }));

describe('회원 상세의 사이트 구역', () => {
  it('제목을 h2로 그리고 회원 번호를 넘기며, 알린 결과를 구역 안의 상태 줄에 보인다', async () => {
    await open([section()], viewer);

    expect(region().getByRole('heading', { level: 2, name: '동호회 등급' })).toBeDefined();
    fireEvent.click(region().getByRole('button', { name: '회원 2 저장' }));
    expect(region().getByRole('status').textContent).toContain('등급을 저장했습니다.');
  });

  it('구역의 메뉴를 조회할 권한이 없는 관리자에게는 그리지 않는다', async () => {
    await open([section()], { ...viewer, menus: [], permissions: ['members:VIEW'] });

    expect(screen.queryByRole('region', { name: '동호회 등급' })).toBeNull();
  });

  it('메뉴가 개인정보를 다루는 메뉴가 아니거나 등록되지 않았으면 내용을 그리지 않고 이유를 알린다', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    await open([section()], { ...viewer, menus: [menu('grade', false)] });

    expect(region().getByText(/개인정보를 다루는 메뉴로 등록되어 있지 않아/)).toBeDefined();
    expect(region().queryByRole('button')).toBeNull();
    expect(error).toHaveBeenCalledWith(expect.stringContaining('withPersonalData()'));

    await open([section()], { superAdmin: true, menus: [], permissions: ['members:VIEW'] });
    expect(region().getByText(/개인정보를 다루는 메뉴로 등록되어 있지 않아/)).toBeDefined();
  });

  it('누른 버튼이 결과와 함께 사라지면 초점을 구역의 제목으로 옮긴다', async () => {
    const Once: MemberDetailSection['component'] = ({ status }) =>
      status.state.kind === 'done' ? (
        <p>처리함</p>
      ) : (
        <Button
          onClick={() => {
            status.finish('처리했습니다.');
          }}
        >
          처리
        </Button>
      );
    await open([section({ component: Once })], viewer);
    const button = region().getByRole('button', { name: '처리' });
    act(() => {
      button.focus();
    });
    fireEvent.click(button);

    expect(document.activeElement).toBe(region().getByRole('heading', { level: 2 }));
  });

  it('구역 하나가 오류를 내도 회원 상세의 나머지는 그대로 보인다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const Broken = (): never => {
      throw new Error('broken');
    };
    await open([section({ component: Broken })], viewer);

    expect(region().getByText(/이 항목을 표시하지 못했습니다/)).toBeDefined();
    expect(screen.getByText('lee.wait@example.com')).toBeDefined();
  });

  it('구역에 저장하지 않은 입력이 있으면 회원 상세가 창을 닫기 전에 확인한다', async () => {
    const Dirty = () => {
      useUnsavedInput(true);
      return null;
    };
    await open([section({ component: Dirty })], viewer);
    const leaving = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(leaving);

    expect(leaving.defaultPrevented).toBe(true);
  });
});

describe('createSiteAdminApp의 memberDetailSections', () => {
  const create = (ids: readonly string[], modules: readonly SiteModule[]) =>
    createSiteAdminApp(
      defineSite({ name: 'x', modules, features: [defineFeature({ id: 'grade', routes: [] })] }),
      {
        config: { i18n: { locales: ['ko'] } } as unknown as Parameters<
          typeof createSiteAdminApp
        >[1]['config'],
        features: {
          grade: defineFeatureAdmin({
            routes: [],
            memberDetailSections: ids.map((id) => section({ id })),
          }),
        },
        modules: { member: () => Promise.resolve(createMemberAdmin()) },
      },
    );
  const member = { id: 'member' } as unknown as SiteModule;

  it('회원 모듈이 없거나 이름이 겹치거나 형식이 틀리면 앱을 만들지 않는다', async () => {
    await expect(create(['grade'], [])).rejects.toThrow(/member\(\)를 넣거나/);
    await expect(create(['grade', 'grade'], [member])).rejects.toThrow(/두 곳에 있습니다/);
    await expect(create(['Grade'], [member])).rejects.toThrow(/쓸 수 없습니다/);
    await expect(create(['grade'], [member])).resolves.toBeDefined();
  });
});
