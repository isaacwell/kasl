import { type FeedProps as HeadlessFeedProps, Feed as HeadlessFeed } from '../headless/Feed.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { Button } from './Button.tsx';

export interface FeedProps extends Omit<HeadlessFeedProps, 'classNames'> {
  className?: string;
}

/*
 * 모양 (토큰만 쓴다): 글마다 카드(장식 테두리 `line`)이고 초점을 받으면 `base.css`의 초점 표시가 카드 전체에 그려진다.
 * 글의 높이를 고정하지 않는다(1.4.12).
 */
const CLASSES = {
  root: 'flex flex-col gap-3',
  article: 'border-line rounded-card text-text flex flex-col gap-1 border p-4',
  title: 'm-0 text-lg font-bold',
  description: 'text-text-muted m-0',
};

/**
 * 피드 (APG Feed). 동작은 headless `Feed`(PageUp·PageDown, `aria-busy`, 위치), 모양은 토큰이다.
 * 새 소식처럼 글이 이어 붙는 목록에 쓴다. 쪽 번호로 나누는 목록은 피드가 아니라 목록과 `Pagination`이다.
 *
 * 더 불러올 글이 있으면 피드 뒤에 [더 보기] 버튼을 둔다. 스크롤·초점만으로 불러오면 피드 뒤의 내용에 닿기 어렵다.
 * 불러오는 동안 버튼은 쓸 수 없다고 읽히고(`aria-disabled`, 초점은 그대로) "불러오는 중"이 보인다.
 */
export function Feed({ className = '', hasMore = false, loading = false, ...props }: FeedProps) {
  const t = useKaslT();
  const { onLoadMore } = props;
  return (
    <div className={`flex flex-col gap-3 ${className}`.trim()}>
      <HeadlessFeed {...props} hasMore={hasMore} loading={loading} classNames={CLASSES} />
      {hasMore && onLoadMore !== undefined && (
        <div className="flex flex-wrap items-center gap-3">
          <Button
            aria-disabled={loading ? true : undefined}
            onClick={() => {
              if (!loading) onLoadMore();
            }}
          >
            {t('kasl.feed.more')}
          </Button>
          {loading && <span className="text-text-muted">{t('kasl.state.loading')}</span>}
        </div>
      )}
    </div>
  );
}
