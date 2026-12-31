// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { type ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import {
  REPORT_FORMAL_URL,
  REPORT_TRANSFERS_URL,
  ReportDialog,
  type ReportTransfers,
} from '../src/moderation/index.ts';
import { LeaveDialogProvider } from '../src/site/LeaveDialog.tsx';
import { chooseOption, optionsOf } from './select-helpers.ts';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

/** 국외로 이전하지 않는 사이트의 안내 */
const NO_TRANSFERS: ReportTransfers = { rights: null, formal: null };

function fakeClient(
  post: (url: string) => Promise<unknown>,
  transfers: () => Promise<ReportTransfers> = () => Promise.resolve(NO_TRANSFERS),
  reasons?: string[],
): ApiClient {
  const never = () => Promise.reject(new Error('부르지 않는 요청'));
  return {
    request: never,
    get: ((url: string) =>
      url === `${REPORT_TRANSFERS_URL}?locale=ko`
        ? transfers()
        : reasons !== undefined && url === '/api/public/reports/options?targetType=member-post'
          ? Promise.resolve({ reasons })
          : never()) as ApiClient['get'],
    post: post as ApiClient['post'],
    put: never,
    patch: never,
    delete: never,
    download: never,
    use: () => () => undefined,
  };
}

function renderDialog(client: ApiClient, onReported?: () => void, signedIn = false) {
  const onClose = vi.fn();
  // 떠나기 전 확인이 라우터를 쓴다
  const router = createMemoryRouter([
    {
      path: '/',
      element: (
        <LeaveDialogProvider>
          <ReportDialog
            open
            title="이 글 신고하기"
            targetType="member-post"
            targetId={7}
            client={client}
            signedIn={signedIn}
            onClose={onClose}
            {...(onReported === undefined ? {} : { onReported })}
            otherReasonGuide={<p>사이트 전체에 관한 문제는 문의로 알려 주세요.</p>}
          />
        </LeaveDialogProvider>
      ),
    },
  ]);
  render(<RouterProvider router={router} />);
  return onClose;
}

const refused = (field: string, message: string) =>
  Promise.reject(
    new ApiError('validation', 400, { code: 'validation', errors: [{ field, message }] }),
  );

describe('신고 폼에 없는 칸으로 온 서버의 까닭', () => {
  it('신고할 수 없는 글이면 서버의 문구를 폼 끝에 그대로 보인다', async () => {
    const client = fakeClient(() => refused('targetId', '신고할 수 없는 게시물입니다.'));
    renderDialog(client);
    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    const why = await screen.findByText('신고할 수 없는 게시물입니다.');
    expect(why.closest('[role="alert"]')).not.toBeNull();
  });

  it('정식 신고의 기한이 지났으면 그렇다고 알린다', async () => {
    const expired = '정식 신고를 제출할 수 있는 시간이 지났습니다. 신고 접수는 그대로 유지됩니다.';
    const client = fakeClient((url) =>
      url === REPORT_FORMAL_URL
        ? refused('token', expired)
        : Promise.resolve({
            receivedAt: '2026-11-28T00:00:00Z',
            formalToken: 't',
            reviewProvision: true,
          }),
    );
    renderDialog(client);
    chooseOption(screen.getByLabelText(/^신고 사유/), 'ILLEGAL_FILMING');
    const kinds = screen.getAllByRole('checkbox');
    fireEvent.click(kinds[0] as HTMLElement);
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    fireEvent.change(await screen.findByLabelText(/^성명/), { target: { value: '홍길동' } });
    fireEvent.change(screen.getByLabelText(/^휴대폰 번호/), { target: { value: '010-0000-1234' } });
    fireEvent.change(screen.getByLabelText(/^이메일/), { target: { value: 'a@example.org' } });
    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: '정식 신고서 제출' }));
    const why = await screen.findByText(expired);
    expect(why.closest('[role="alert"]')).not.toBeNull();
  });
});

describe('종류가 받는 신고 사유', () => {
  const receipt = () => Promise.resolve({});
  const GUIDE = '사이트 전체에 관한 문제는 문의로 알려 주세요.';

  it('받지 않는 사유를 제외하고, 그 문제를 알릴 곳을 안내한다', async () => {
    renderDialog(fakeClient(receipt, undefined, ['RIGHTS_INFRINGEMENT', 'ILLEGAL_FILMING']));

    expect(await screen.findByText(GUIDE)).toBeDefined();
    expect(
      optionsOf(screen.getByLabelText(/^신고 사유/)).map((option) => option.textContent),
    ).toHaveLength(2);
  });

  it('사유를 읽지 못하면 모든 사유를 표시하고 신고를 막지 않는다', async () => {
    renderDialog(fakeClient(receipt));
    await act(async () => {
      await Promise.resolve();
    });

    expect(optionsOf(screen.getByLabelText(/^신고 사유/))).toHaveLength(6);
    expect(screen.queryByText(GUIDE)).toBeNull();
  });
});

describe('자세한 내용의 글자 수', () => {
  it('넘친 글을 자르지 않고 알리며, 줄이기 전에는 신고를 보내지 않는다', () => {
    const post = vi.fn(() => Promise.resolve({}));
    renderDialog(fakeClient(post));
    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    const detail = screen.getByLabelText(/^자세한 내용/);
    fireEvent.change(detail, { target: { value: '가'.repeat(1001) } });
    expect((detail as HTMLTextAreaElement).value).toHaveLength(1001);
    expect(screen.getByText('1000자를 1자 넘었습니다. 1자를 줄여 주세요.')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(post).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(detail);
  });
});

describe('정식 신고서의 위원회 안내', () => {
  const PROVIDED = /이 신고서의 정보가 위원회에 전달될 수 있습니다/;
  const NOT_SENT = /이 신고서의 정보는 방송미디어통신심의위원회에 보내지 않습니다/;

  it.each([
    { name: '심의를 요청할 수 있는', reviewProvision: true, shown: PROVIDED, absent: NOT_SENT },
    { name: '심의를 요청하지 않는', reviewProvision: false, shown: NOT_SENT, absent: PROVIDED },
  ])(
    '$name 사이트의 동의 문구를 보이고, 직접 심의를 신청하는 안내는 어디서나 보인다',
    async ({ reviewProvision, shown, absent }) => {
      const client = fakeClient(() =>
        Promise.resolve({
          receivedAt: '2026-11-28T00:00:00Z',
          formalToken: 't',
          reviewProvision,
        }),
      );
      renderDialog(client);
      chooseOption(screen.getByLabelText(/^신고 사유/), 'ILLEGAL_FILMING');
      fireEvent.click(screen.getAllByRole('checkbox')[0] as HTMLElement);
      fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

      expect(await screen.findByText(shown)).toBeDefined();
      expect(screen.queryByText(absent)).toBeNull();
      expect(screen.getByText(/심의를 직접 신청하실 수도 있습니다/)).toBeDefined();
      expect(
        screen.getByRole('link', { name: /^디지털성범죄정보 심의신청 안내/ }).getAttribute('href'),
      ).toBe('https://report.kocsc.or.kr/guide/digitalSexualAssault');
    },
  );
});

describe('연락처를 받는 신고 화면의 국외 이전 안내', () => {
  const transfer = (sentItems: string): NonNullable<ReportTransfers['rights']> => ({
    consentRequired: false,
    items: [
      {
        recipient: 'Example Cloud',
        contact: 'privacy@example.com',
        country: '일본',
        sentItems,
        whenHow: '양식을 보내는 때',
        purpose: '서버 운영',
        retention: '삭제할 때까지',
      },
    ],
    refusal: '이메일 주소를 입력하지 않고 신고하실 수 있습니다.',
  });
  const TRANSFERS: ReportTransfers = {
    rights: transfer('결과를 받을 이메일 주소'),
    formal: transfer('이 신고서에 입력한 성명'),
  };
  const receipt = () =>
    Promise.resolve({
      receivedAt: '2026-11-28T00:00:00Z',
      formalToken: 't',
      reviewProvision: true,
    });
  const notice = () => document.querySelector<HTMLElement>('[data-kasl-form-transfer]');
  const failed = () => document.querySelector<HTMLElement>('[data-kasl-report-transfer-failed]');
  const chooseReason = (reason: string) => {
    chooseOption(screen.getByLabelText(/^신고 사유/), reason);
  };

  it('비회원이 이메일을 적는 권리침해 신고에서 누가 무엇을 누구에게 보내는지 알리고, 동의를 더 받지 않는다', async () => {
    renderDialog(fakeClient(receipt, () => Promise.resolve(TRANSFERS)));
    chooseReason('SPAM');
    expect(notice()).toBeNull();

    chooseReason('RIGHTS_INFRINGEMENT');
    await screen.findByText('결과를 받을 이메일 주소');
    const text = notice()?.textContent ?? '';
    expect(text).toContain('신고하신 분이 입력한 정보를 아래의 해외 업체에 보냅니다');
    expect(text).toContain('Example Cloud (privacy@example.com)');
    expect(text).toContain('이메일 주소를 입력하지 않고 신고하실 수 있습니다');
    // 체크박스는 이메일의 수집·이용 동의 하나뿐이다
    expect(screen.getAllByRole('checkbox')).toHaveLength(1);
    expect(within(notice() as HTMLElement).queryByRole('checkbox')).toBeNull();
  });

  it('이메일을 묻지 않는 회원의 권리침해 신고에는 보이지 않는다', async () => {
    const transfers = vi.fn(() => Promise.resolve(TRANSFERS));
    renderDialog(fakeClient(receipt, transfers), undefined, true);
    chooseReason('RIGHTS_INFRINGEMENT');
    await act(async () => {
      await Promise.resolve();
    });
    expect(transfers).toHaveBeenCalledTimes(1);
    expect(notice()).toBeNull();
    expect(failed()).toBeNull();
  });

  it('정식 신고서에는 그 신고서에 적는 정보의 안내를 보인다', async () => {
    renderDialog(fakeClient(receipt, () => Promise.resolve(TRANSFERS)));
    chooseReason('ILLEGAL_FILMING');
    fireEvent.click(screen.getAllByRole('checkbox')[0] as HTMLElement);
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    await screen.findByLabelText(/^성명/);
    expect(notice()?.textContent).toContain('이 신고서에 입력한 성명');
    expect(screen.getAllByRole('checkbox')).toHaveLength(1);
  });

  it('안내를 읽지 못하면 처리방침으로 안내하고 신고는 그대로 받는다', async () => {
    const client = fakeClient(receipt, () => Promise.reject(new Error('끊김')));
    renderDialog(client);
    chooseReason('RIGHTS_INFRINGEMENT');
    const link = await screen.findByRole('link', { name: /^개인정보 처리방침 보기/ });
    expect(link.getAttribute('href')).toBe('/privacy');
    expect(failed()?.textContent).toContain('안내를 불러오지 못했습니다');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(await screen.findByText(/^신고를 접수했습니다/)).toBeDefined();
  });

  it('국외로 이전하지 않는 사이트에는 아무것도 보이지 않는다', async () => {
    const transfers = vi.fn(() => Promise.resolve(NO_TRANSFERS));
    renderDialog(fakeClient(receipt, transfers));
    chooseReason('RIGHTS_INFRINGEMENT');
    await act(async () => {
      await Promise.resolve();
    });
    expect(transfers).toHaveBeenCalledTimes(1);
    expect(notice()).toBeNull();
    expect(failed()).toBeNull();
  });
});

describe('신고 대화상자를 닫을 때', () => {
  const RECEIPT = {
    receivedAt: '2026-11-28T00:00:00Z',
    formalToken: null,
    formalExpiresAt: null,
    reviewProvision: false,
  };
  const click = (name: string) => {
    fireEvent.click(screen.getByRole('button', { name }));
  };
  const pressEscape = () => {
    fireEvent.keyDown(screen.getByRole('dialog', { name: '이 글 신고하기' }), { key: 'Escape' });
  };
  const report = async (reason: string, client: ApiClient) => {
    const onClose = renderDialog(client);
    chooseOption(screen.getByLabelText(/^신고 사유/), reason);
    if (reason === 'ILLEGAL_FILMING') {
      fireEvent.click(screen.getAllByRole('checkbox')[0] as HTMLElement);
    }
    click('신고하기');
    await screen.findByText(/^신고를 접수했습니다/);
    return onClose;
  };

  const leaving = () => screen.queryByRole('alertdialog');
  const answer = (name: string) => {
    fireEvent.click(within(leaving() as HTMLElement).getByRole('button', { name }));
  };

  it('적은 것이 없으면 묻지 않고, 있으면 묻는다. 바깥을 눌러도 닫히지 않는다', () => {
    const onClose = renderDialog(fakeClient(() => Promise.resolve(RECEIPT)));
    pressEscape();
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(leaving()).toBeNull();

    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    fireEvent.click(document.querySelector('[data-kasl-backdrop]') as HTMLElement);
    expect(leaving()).toBeNull();
    click('취소');
    expect(leaving()?.textContent).toContain('아직 신고하지 않았습니다');
    answer('계속 작성');
    expect(leaving()).toBeNull();
    expect(onClose).toHaveBeenCalledTimes(1);
    pressEscape();
    answer('닫기');
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('묻는 대화상자는 [계속 작성]에 초점이 가고, Esc는 그 대화상자만 닫아 초점을 원래 자리로 돌린다', () => {
    const onClose = renderDialog(fakeClient(() => Promise.resolve(RECEIPT)));
    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    const cancel = screen.getByRole('button', { name: '취소' });
    cancel.focus();
    fireEvent.click(cancel);
    const stay = within(leaving() as HTMLElement).getByRole('button', { name: '계속 작성' });
    expect(document.activeElement).toBe(stay);

    fireEvent.keyDown(stay, { key: 'Escape' });
    expect(leaving()).toBeNull();
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog', { name: '이 글 신고하기' })).toBeDefined();
    expect(document.activeElement).toBe(cancel);
  });

  it('접수한 뒤에는 묻지 않고 닫는다', async () => {
    const onClose = await report(
      'SPAM',
      fakeClient(() => Promise.resolve(RECEIPT)),
    );
    click('닫기');
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(leaving()).toBeNull();
  });

  it('정식 신고서는 다시 낼 수 없으므로 Esc에는 늘 묻고, [남기지 않고 닫기]는 적은 것이 있을 때만 묻는다', async () => {
    const onClose = await report(
      'ILLEGAL_FILMING',
      fakeClient(() => Promise.resolve({ ...RECEIPT, formalToken: 't' })),
    );
    pressEscape();
    expect(leaving()?.textContent).toContain('앞서 하신 신고는 그대로 접수되어 있습니다');
    answer('계속 작성');
    fireEvent.change(screen.getByLabelText(/^성명/), { target: { value: '홍길동' } });
    click('남기지 않고 닫기');
    expect(leaving()).not.toBeNull();
    answer('계속 작성');
    expect(onClose).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/^성명/), { target: { value: '' } });
    click('남기지 않고 닫기');
    expect(leaving()).toBeNull();
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('보내는 동안에는 닫히지 않는다', () => {
    const onClose = renderDialog(fakeClient(() => new Promise(() => undefined)));
    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    click('신고하기');
    pressEscape();
    click('취소');
    expect(onClose).not.toHaveBeenCalled();
  });
});

describe('접수를 알리는 콜백', () => {
  const send = () => {
    chooseOption(screen.getByLabelText(/^신고 사유/), 'ILLEGAL_FILMING');
    fireEvent.click(screen.getAllByRole('checkbox')[0] as HTMLElement);
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
  };

  it('접수하면 한 번 부르고, 글이 가려졌다고 단정하지 않는다. 정식 신고서가 접수되면 다시 부른다', async () => {
    const onReported = vi.fn();
    const client = fakeClient((url) =>
      Promise.resolve(
        url === REPORT_FORMAL_URL
          ? { noticeDueOn: '2026-12-12' }
          : { receivedAt: '2026-11-28T00:00:00Z', formalToken: 't', reviewProvision: false },
      ),
    );
    renderDialog(client, onReported);
    send();
    const received = await screen.findByText(/^신고를 접수했습니다/);
    expect(received.textContent).toContain('신고하신 글을 숨김 처리해 둘 수 있습니다');
    expect(onReported).toHaveBeenCalledTimes(1);

    fireEvent.change(screen.getByLabelText(/^성명/), { target: { value: '홍길동' } });
    fireEvent.change(screen.getByLabelText(/^휴대폰 번호/), { target: { value: '010-0000-1234' } });
    fireEvent.change(screen.getByLabelText(/^이메일/), { target: { value: 'a@example.org' } });
    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: '정식 신고서 제출' }));
    await screen.findByText(/^정식 신고서를 받았습니다/);
    expect(onReported).toHaveBeenCalledTimes(2);
  });

  it('접수하지 못하면 부르지 않는다', async () => {
    const onReported = vi.fn();
    renderDialog(
      fakeClient(() => refused('targetId', '신고할 수 없는 게시물입니다.')),
      onReported,
    );
    send();
    await screen.findByText('신고할 수 없는 게시물입니다.');
    expect(onReported).not.toHaveBeenCalled();
  });
});
