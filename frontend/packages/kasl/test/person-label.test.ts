import { expect, it } from 'vitest';
import { adminPersonLabel } from '../src/admin/person-label.ts';

it('관리자의 이름 옆에 로그인 이름을 적고, 둘이 같으면 한 번만 적는다', () => {
  expect(adminPersonLabel('김하늘', 'haneul')).toBe('김하늘 (haneul)');
  expect(adminPersonLabel('dev-owner', 'dev-owner')).toBe('dev-owner');
});
