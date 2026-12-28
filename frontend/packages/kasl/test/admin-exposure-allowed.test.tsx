// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ME, createBackend, heading, json, me, mountApp, openDialog } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/* 개인정보 노출 점검의 "허용 값" 추가 대화상자. 목록과 처리는 화면 E2E(`e2e/exposure.spec.ts`)가 본다 */

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('허용 값 추가', () => {
  it('비운 채로 누르면 값과 설명을 한 번에 알리고 초점은 첫 칸으로 간다. 채우면 그 칸의 오류만 지운다', async () => {
    const ADD = 'POST /api/admin/exposure/allowed-values';
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          me({
            permissions: ['exposure:VIEW', 'exposure:UPDATE'],
            menus: [
              {
                key: 'exposure',
                label: '개인정보 노출 점검',
                group: 'PRIVACY',
                zone: 'SITE',
                order: 10,
                personalData: false,
                actions: ['VIEW', 'UPDATE'],
              },
            ],
          }),
        ),
      'GET /api/admin/exposure': () =>
        json(200, {
          types: [],
          lastFullScanAt: null,
          hideMaxDays: 30,
          hideDeadlineAlertDays: 7,
          hideDeadlineSoonCount: 0,
          hiddenCount: 0,
          authorEditedCount: 0,
          hideOverdueCount: 0,
        }),
      'GET /api/admin/exposure/findings?page=1&size=20&status=OPEN': () =>
        json(200, { items: [], page: 1, size: 20, totalItems: 0, totalPages: 1 }),
      'GET /api/admin/exposure/allowed-values': () => json(200, []),
      [ADD]: () => json(201, { id: 1, value: '02-000-0000', description: '대표번호' }),
    });
    mountApp(backend.client, '/exposure');
    await heading('개인정보 노출 점검');

    await screen.findByRole('button', { name: '허용 값 추가' });
    const form = openDialog('허용 값 추가');
    fireEvent.click(form.getByRole('button', { name: '허용 값 추가' }));
    const value = screen.getByRole('textbox', { name: /^값/ });
    const note = screen.getByRole('textbox', { name: /^설명/ });
    expect(screen.getByText('허용할 값을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText('무엇인지 설명을 입력해 주세요.')).toBeDefined();
    expect(value.getAttribute('aria-invalid')).toBe('true');
    expect(note.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(value);
    expect(backend.count(ADD)).toBe(0);

    fireEvent.change(value, { target: { value: '02-000-0000' } });
    expect(value.getAttribute('aria-invalid')).not.toBe('true');
    expect(note.getAttribute('aria-invalid')).toBe('true');
    fireEvent.change(note, { target: { value: '대표번호' } });
    fireEvent.click(form.getByRole('button', { name: '허용 값 추가' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(backend.count(ADD)).toBe(1);
  });
});
