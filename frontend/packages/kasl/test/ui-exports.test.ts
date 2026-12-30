// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import * as admin from '../src/admin/index.ts';
import * as ui from '../src/ui/index.ts';

describe('기본 UI의 공개 이름', () => {
  it('상태 표시(StatusBadge)는 공개 화면에서도 가져올 수 있고 관리자 화면의 것과 같은 부품이다', () => {
    expect(ui.StatusBadge).toBe(admin.StatusBadge);
  });
});
