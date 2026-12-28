import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import type { HiddenNotice } from './api.ts';
import { personalLabel } from './CommentForm.tsx';
import { useCommentT } from './messages/index.ts';
import type { CommentClassNames } from './parts.tsx';

/**
 * 개인정보 노출로 가린 댓글의 작성자에게만 보이는 안내: 왜 가렸는지(종류·건수, 값은 보이지 않는다), 지금은 작성자만 본다는 것,
 * 고치면 관리자가 확인한 뒤 다시 보인다는 것. 고친 뒤에는 확인을 기다린다고 알린다.
 */
export function ExposureHiddenNote({
  notice,
  classNames,
}: {
  notice: HiddenNotice;
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  // 자리마다 따로 온 같은 종류는 건수를 더해 한 줄로 보인다
  const counts = new Map<string, number>();
  for (const finding of notice.found) {
    counts.set(finding.kind, (counts.get(finding.kind) ?? 0) + finding.count);
  }
  return (
    <div className={classNames.notice} data-kasl-comment-exposure-hidden="">
      <ToneIcon tone="warning" />
      <div className={NOTICE_BODY_CLASS}>
        <p>{t('kasl.comment.exposureHidden.body')}</p>
        {counts.size > 0 && (
          <ul className={classNames.list}>
            {[...counts.entries()].map(([kind, count]) => (
              <li key={kind}>
                {t('kasl.comment.exposureHidden.finding', { kind: personalLabel(kind, t), count })}
              </li>
            ))}
          </ul>
        )}
        <p>
          {t(
            notice.authorEditedAt === null
              ? 'kasl.comment.exposureHidden.fix'
              : 'kasl.comment.exposureHidden.edited',
          )}
        </p>
      </div>
    </div>
  );
}
