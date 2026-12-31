import { useEffect, useState } from 'react';
import { isApiError } from '../api/errors.ts';
import { formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberT } from './messages/index.ts';
import type { MemberClassNames } from './parts.tsx';
import type { MemberContentChoice, MemberWithdrawalNotice } from './types.ts';

/*
 * 탈퇴 화면에 표시하는 사이트 기능의 안내(백엔드의 `MemberContentHandler.withdrawalNotices`). 내 정보의 탈퇴와 이용이 정지된 회원의
 * 탈퇴가 함께 사용한다. 선택과 관계없이 남는 것이 있으면 "모두 삭제합니다"만으로는 실제 처리와 다르므로 선택지와 확인 문장도 바꾼다.
 */

export interface WithdrawalNotices {
  /** 불러오는 중이거나 실패했으면 빈 목록 */
  notices: readonly MemberWithdrawalNotice[];
  failed: boolean;
  retry: () => void;
}

/**
 * 안내를 불러온다. 실패해도 탈퇴는 막지 않는다: 회원은 언제든 탈퇴할 수 있어야 한다. 대신 남는 것이 있는지 확인하지 못했다고 알린다.
 *
 * @param load 안내를 불러오는 함수. 렌더링마다 같은 함수여야 한다
 * @param onError 실패를 먼저 받는다. 처리했으면 `true`(이 화면을 더 쓸 수 없는 오류 등)
 */
export function useWithdrawalNotices(
  load: () => Promise<readonly MemberWithdrawalNotice[]>,
  onError?: (error: unknown) => boolean,
): WithdrawalNotices {
  const [notices, setNotices] = useState<readonly MemberWithdrawalNotice[]>([]);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let alive = true;
    load().then(
      (loaded) => {
        if (!alive) return;
        setFailed(false);
        setNotices(loaded);
      },
      (error: unknown) => {
        if (!alive || onError?.(error) === true) return;
        // 안내 기능이 없는 이전 버전의 서버다: 남는 것을 선언한 기능도 없다
        setFailed(!isApiError(error, 'not-found'));
      },
    );
    return () => {
      alive = false;
    };
    // onError는 화면이 렌더링마다 새로 만든다. 다시 불러올 이유가 아니다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [load, attempt]);
  return {
    notices,
    failed,
    retry: () => {
      setAttempt((current) => current + 1);
    },
  };
}

const hasKept = ({ notices }: WithdrawalNotices) => notices.some((notice) => notice.kept);

/** 선택지 "모두 삭제합니다"의 문구 */
export function deleteChoiceKey(loaded: WithdrawalNotices) {
  return hasKept(loaded)
    ? ('kasl.member.me.withdraw.content.deleteExcept' as const)
    : ('kasl.member.me.withdraw.content.delete' as const);
}

/** 선택한 처리를 다시 알리는 문장 */
export function chosenKey(loaded: WithdrawalNotices, choice: MemberContentChoice | undefined) {
  if (choice !== 'DELETE') return 'kasl.member.me.withdraw.confirm.keep' as const;
  return hasKept(loaded)
    ? ('kasl.member.me.withdraw.confirm.deleteExcept' as const)
    : ('kasl.member.me.withdraw.confirm.delete' as const);
}

/** 선택 항목 아래와 확인 대화상자에 표시하는 안내 목록. 안내가 없으면 아무것도 표시하지 않는다 */
export function WithdrawalNoticeList({
  loaded,
  classNames,
  confirming = false,
}: {
  loaded: WithdrawalNotices;
  classNames: MemberClassNames;
  /** 확인하는 단계인지. [다시 확인] 버튼은 표시하지 않는다 */
  confirming?: boolean;
}) {
  const t = useMemberT();
  const locale = useLocale();
  const kept = loaded.notices.filter((notice) => notice.kept);
  const info = loaded.notices.filter((notice) => !notice.kept);
  return (
    <>
      {loaded.failed && (
        <div data-kasl-withdraw-notices-failed="">
          <p role={confirming ? undefined : 'alert'} className={classNames.help}>
            {t('kasl.member.me.withdraw.notices.failed')}
          </p>
          {!confirming && (
            <p className={classNames.actions}>
              <button type="button" className={classNames.secondaryButton} onClick={loaded.retry}>
                {t('kasl.member.me.withdraw.notices.retry')}
              </button>
            </p>
          )}
        </div>
      )}
      {kept.length > 0 && (
        <div data-kasl-withdraw-kept="" className={classNames.help}>
          <p>
            <strong>{t('kasl.member.me.withdraw.kept.title')}</strong>
          </p>
          <ul>
            {kept.map((notice) => (
              <li key={`${notice.handler} ${notice.text}`}>
                {t('kasl.member.me.withdraw.kept.item', {
                  name: notice.name,
                  count: formatNumber(notice.count, locale),
                  text: notice.text,
                })}
              </li>
            ))}
          </ul>
        </div>
      )}
      {info.map((notice) => (
        <p key={`${notice.handler} ${notice.text}`} className={classNames.help}>
          {notice.text}
        </p>
      ))}
    </>
  );
}
