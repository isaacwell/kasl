import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useMemo, useState } from 'react';
import { type ApiClient } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { MEMBER_COMMENT_SETTINGS_URL, createCommentApi } from './api.ts';
import { useCommentT } from './messages/index.ts';
import type { CommentClassNames } from './parts.tsx';
import { ToneIcon } from '../ui/Alert.tsx';

/**
 * 내 정보의 "댓글 알림": 내 글의 새 댓글과 내 댓글의 답글을 메일로 알릴지 한 번에 정한다. 글이나 댓글 하나의 알림은 그 화면에서 끈다. 체크박스를 바꾸면 바로 저장하고 결과를 알린다.
 * 회원 모듈의 내 정보 화면이 모듈 구역(`memberSections`)으로 그린다. 결과는 체크 아래에 글로도 남긴다(저장하지 못해 체크가
 * 되돌아갈 때 까닭이 보이게).
 */
export function CommentNoticeSettings({
  classNames = {},
  client,
}: {
  classNames?: CommentClassNames;
  client?: ApiClient;
}) {
  const t = useCommentT();
  const api = useMemo(() => createCommentApi(client), [client]);
  const queryClient = useQueryClient();
  const id = useId();
  const [chosen, setChosen] = useState<boolean | null>(null);
  const [result, setResult] = useState<{ text: string; failed: boolean } | null>(null);
  const settings = useQuery({
    queryKey: apiKey(MEMBER_COMMENT_SETTINGS_URL),
    queryFn: () => api.noticeSettings(),
    retry: false,
  });
  if (settings.data === undefined) return null;
  return (
    <section
      aria-labelledby={`${id}-title`}
      className={classNames.section}
      data-kasl-comment-settings=""
    >
      <h2 id={`${id}-title`} className={classNames.sectionTitle}>
        {t('kasl.comment.settings.title')}
      </h2>
      <div className={classNames.checkRow}>
        <input
          id={id}
          type="checkbox"
          className={classNames.checkbox}
          aria-describedby={`${id}-help`}
          checked={chosen ?? settings.data.notice}
          onChange={(event) => {
            const wanted = event.target.checked;
            // 누른 대로 바로 보이고, 저장하지 못하면 되돌린다
            setChosen(wanted);
            setResult(null);
            api
              .updateNoticeSettings(wanted)
              .then((saved) => {
                queryClient.setQueryData(apiKey(MEMBER_COMMENT_SETTINGS_URL), saved);
                const done = t('kasl.comment.settings.saved');
                setResult({ text: done, failed: false });
                announce(done);
              })
              .catch(() => {
                setChosen(!wanted);
                // 실패는 아래 알림 문단(role="alert")이 읽는다
                setResult({ text: t('kasl.comment.error.unknown'), failed: true });
              });
          }}
        />
        <label htmlFor={id} className={classNames.checkLabel}>
          {t('kasl.comment.settings.notice')}
        </label>
      </div>
      <p id={`${id}-help`} className={classNames.help}>
        {t('kasl.comment.settings.notice.help')}
      </p>
      {result !== null && !result.failed && (
        <p className={classNames.status} data-kasl-comment-result="">
          <ToneIcon tone="success" />
          {result.text}
        </p>
      )}
      <p role="alert" className={result?.failed === true ? classNames.alert : undefined}>
        {result?.failed === true ? <ToneIcon tone="danger" /> : null}
        {result?.failed === true ? result.text : ''}
      </p>
    </section>
  );
}
