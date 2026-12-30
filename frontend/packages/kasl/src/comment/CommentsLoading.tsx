import { useId, useRef } from 'react';
import { ToneIcon } from '../ui/Alert.tsx';
import { useCommentShellT } from './messages/shell.ts';
import type { CommentClassNames } from './parts.tsx';
import { useReservedHeight } from './reserved-height.ts';

interface Props {
  classNames: CommentClassNames;
  /** 코드를 받지 못했다 */
  failed?: boolean;
}

/**
 * 댓글의 코드를 받는 동안의 자리. 댓글을 받는 동안의 자리(`Comments`)와 같은 모양과 높이라 이어서 바뀌어도 화면이 움직이지 않는다.
 * 받지 못했으면 새로 고치게 한다: 배포로 옛 파일이 없어졌으면 다시 받아도 같으므로 문서를 새로 받아야 한다
 */
export function CommentsLoading({ classNames, failed = false }: Props) {
  const t = useCommentShellT();
  const titleId = useId();
  const ref = useRef<HTMLElement>(null);
  const reserved = useReservedHeight(ref);
  return (
    <section
      ref={ref}
      aria-labelledby={titleId}
      aria-busy={failed ? undefined : true}
      className={classNames.root}
      style={reserved}
      data-kasl-comments={failed ? 'failed' : 'loading'}
    >
      <h2 id={titleId} className={classNames.title}>
        {t('kasl.comment.title')}
      </h2>
      {failed ? (
        <>
          <p role="alert" className={classNames.alert}>
            <ToneIcon tone="danger" />
            {t('kasl.comment.loadFailed')}
          </p>
          <p>
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={() => {
                window.location.reload();
              }}
            >
              {t('kasl.route.failed.reload')}
            </button>
          </p>
        </>
      ) : (
        <p className={classNames.lead}>{t('kasl.comment.loading')}</p>
      )}
    </section>
  );
}
