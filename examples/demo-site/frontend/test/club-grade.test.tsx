// @vitest-environment jsdom
import { ActionStatus, PageHeader, useActionStatus } from '@isaacwell/kasl/admin';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import clubGradeAdmin from '../src/features/club-grade/admin/index.ts';
import {
  actionStatus,
  createBackend,
  json,
  me,
  mountAdmin,
  problem,
  registerFeatures,
  resetPage,
  siteMenu,
} from './fixtures.tsx';

const section = clubGradeAdmin.memberDetailSections?.[0];
if (section === undefined) throw new Error('회원 상세의 구역이 없습니다');
const ClubGradeSection = section.component;

/** 회원 상세가 구역에 주는 것(회원 번호, 상태 줄)만 갖춘 화면 */
function Host() {
  const status = useActionStatus();
  return (
    <>
      <PageHeader title="회원" />
      <ClubGradeSection memberId={7} status={status} />
      <ActionStatus state={status.state} />
    </>
  );
}

const MENU = siteMenu('club-grade', '동호회 등급', ['VIEW', 'UPDATE']);
registerFeatures([{ routes: [{ path: '/host', page: Host, title: '회원' }] }], [MENU]);

const GET = 'GET /api/admin/club-grades/7';
const PUT = 'PUT /api/admin/club-grades/7';
const grade = (value: string | null, version: number) => ({ memberId: 7, grade: value, version });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});
afterEach(resetPage);

const field = () => screen.findByRole('combobox', { name: /등급/ });
const choose = async (name: string) => {
  fireEvent.click(await field());
  fireEvent.click(screen.getByRole('option', { name }));
};

describe('회원 상세의 동호회 등급', () => {
  it('화면이 읽은 버전과 함께 등급을 저장하고 결과를 알린다', async () => {
    const backend = createBackend({
      [GET]: () => json(200, grade(null, 0)),
      [PUT]: () => json(200, grade('REGULAR', 1)),
    });
    await mountAdmin('/host');
    expect((await field()).textContent).toContain('정하지 않음');
    await choose('정회원');
    fireEvent.click(screen.getByRole('button', { name: '등급 저장' }));

    await actionStatus(/에 저장했습니다/);
    expect(backend.bodyOf(PUT)).toEqual({ grade: 'REGULAR', version: 0 });
    expect((await field()).textContent).toContain('정회원');
  });

  it('다른 관리자가 먼저 정했으면 그 등급을 다시 불러와 보이고 이유를 알린다', async () => {
    let current = grade('REGULAR', 1);
    createBackend({
      [GET]: () => json(200, current),
      [PUT]: () => {
        current = grade('STAFF', 2);
        return problem(409, 'conflict');
      },
    });
    await mountAdmin('/host');
    await choose('준회원');
    fireEvent.click(screen.getByRole('button', { name: '등급 저장' }));

    await waitFor(() => {
      expect(
        document.querySelector('p[data-kasl-action-status="failed"]:not([role])')?.textContent,
      ).toContain('저장하지 못했습니다');
    });
    expect((await field()).textContent).toContain('운영진');
  });

  it('변경할 권한이 없는 관리자에게는 등급을 글로만 보인다', async () => {
    const viewOnly = siteMenu('club-grade', '동호회 등급', ['VIEW']);
    createBackend({
      'GET /api/admin/auth/me': () => json(200, me({ superAdmin: false, menus: [viewOnly] })),
      [GET]: () => json(200, grade('STAFF', 3)),
    });
    await mountAdmin('/host');

    expect(await screen.findByText('운영진')).toBeDefined();
    expect(screen.queryByRole('combobox')).toBeNull();
  });
});
