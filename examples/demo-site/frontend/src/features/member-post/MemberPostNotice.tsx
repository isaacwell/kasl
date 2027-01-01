import { api, apiKey, apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { memberClassNames as styles } from '@isaacwell/kasl/member/site';
import type { MemberSectionProps } from '@isaacwell/kasl/site';
import { ToneIcon } from '@isaacwell/kasl/ui';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { i18n } from '../../i18n.ts';
import { MEMBER_POST_NOTICE_URL, type MemberPostNoticeSetting } from './api.ts';

/**
 * 내 정보의 "동호회 게시판 알림" 구역의 안쪽(`index.ts`의 `memberSections`). 제목과 저장한 결과를 알리는 자리는 내 정보 화면이 그린다.
 * 체크박스를 바꾸면 바로 저장하고, 저장하지 못하면 되돌린 뒤 이유를 체크박스 아래에 적는다.
 */
export function MemberPostNotice({ notify }: MemberSectionProps) {
  const t = useT(i18n);
  const queryClient = useQueryClient();
  const id = useId();
  // 누른 값. 저장하는 동안 바로 보인다
  const [chosen, setChosen] = useState<boolean | null>(null);
  const [failed, setFailed] = useState(false);
  const setting = useQuery(apiQuery<MemberPostNoticeSetting>(MEMBER_POST_NOTICE_URL));

  if (setting.isPending) return null;
  if (isLoadFailed(setting)) {
    return (
      <>
        <p role="alert" className={styles.alert}>
          <ToneIcon tone="danger" />
          {t('site.member-post.notice.loadFailed')}
        </p>
        <p className={styles.actions}>
          <button
            type="button"
            className={styles.secondaryButton}
            onClick={() => void setting.refetch()}
          >
            {t('site.member-post.notice.retry')}
          </button>
        </p>
      </>
    );
  }
  const save = (notice: boolean) => {
    setChosen(notice);
    setFailed(false);
    api.put<MemberPostNoticeSetting>(MEMBER_POST_NOTICE_URL, { notice }).then(
      (saved) => {
        queryClient.setQueryData(apiKey(MEMBER_POST_NOTICE_URL), saved);
        setChosen(null);
        notify(
          t(saved.notice ? 'site.member-post.notice.savedOn' : 'site.member-post.notice.savedOff'),
        );
      },
      () => {
        setChosen(null);
        setFailed(true);
      },
    );
  };
  return (
    <>
      <div className={styles.checkRow}>
        <input
          id={id}
          type="checkbox"
          className={styles.checkbox}
          aria-describedby={`${id}-help`}
          checked={chosen ?? setting.data.notice}
          onChange={(event) => {
            save(event.target.checked);
          }}
        />
        <label htmlFor={id} className={styles.checkLabel}>
          {t('site.member-post.notice.label')}
        </label>
      </div>
      <p id={`${id}-help`} className={styles.help}>
        {t('site.member-post.notice.help')}
      </p>
      <p role="alert" className={failed ? styles.alert : undefined}>
        {failed && <ToneIcon tone="danger" />}
        {failed && t('site.member-post.notice.failed')}
      </p>
    </>
  );
}
