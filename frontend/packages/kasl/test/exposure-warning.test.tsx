// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  ExposureHiddenNotice,
  ExposureWarning,
  type ExposureWarningState,
} from '../src/site-ui/ExposureWarning.tsx';

/*
 * 공개 화면의 개인정보 노출 경고. 공개 화면은 등급을 보이지 않으므로 같은 자리·종류는 한 줄로 합친다.
 */

afterEach(cleanup);

function state(findings: ExposureWarningState['findings']): ExposureWarningState {
  return {
    findings,
    options: (base = {}) => base,
    confirm: () => undefined,
    warned: () => false,
    clear: () => undefined,
  };
}

describe('ExposureWarning', () => {
  it('같은 자리·종류를 등급만 달리 찾았으면 건수를 더해 한 줄로 보인다', () => {
    render(
      <ExposureWarning
        state={state([
          { field: 'body', kind: 'ACCOUNT_NUMBER', grade: 'CERTAIN', count: 1, list: false },
          { field: 'body', kind: 'ACCOUNT_NUMBER', grade: 'SUSPECT', count: 2, list: true },
          { field: 'title', kind: 'ACCOUNT_NUMBER', grade: 'CERTAIN', count: 1, list: false },
        ])}
      />,
    );

    const items = screen.getAllByRole('listitem').map((item) => item.textContent);
    expect(items).toEqual(['본문: 계좌번호 3건(명단으로 보임)', '제목: 계좌번호 1건']);
  });
});

describe('ExposureHiddenNotice', () => {
  const found = [
    {
      field: 'body',
      kind: 'RESIDENT_NUMBER' as const,
      grade: 'CERTAIN' as const,
      count: 1,
      list: false,
    },
  ];

  it('가린 이유(자리·종류·건수)와 고치면 관리자가 확인한 뒤 다시 보인다는 것을 알린다', () => {
    const { container } = render(<ExposureHiddenNotice found={found} authorEdited={false} />);

    expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      '본문: 주민등록번호 1건',
    ]);
    expect(container.textContent).toContain('지금은 작성자만 볼 수 있습니다.');
    expect(container.textContent).toContain('수정한 글은 관리자가 확인한 뒤 다시 표시됩니다.');
  });

  it('작성자가 고친 뒤에는 관리자가 확인하고 있다고 알린다', () => {
    const { container } = render(<ExposureHiddenNotice found={found} authorEdited />);

    expect(container.textContent).toContain('수정한 글을 관리자가 확인하고 있습니다.');
  });
});
