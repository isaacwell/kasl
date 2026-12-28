import { useState } from 'react';
import { Feed, TextLink } from '../../src/ui/index.ts';

const ALL = Array.from({ length: 8 }, (_, index) => ({
  id: `news-${String(index + 1)}`,
  title: `소식 ${String(index + 1)}`,
  description: `${String(index + 1)}번째 소식의 요약입니다.`,
}));

/** 피드: 처음 4개를 보이고, 끝 가까이 가거나 [더 보기]를 누르면 4개를 더 불러온다 */
export function FeedDemo() {
  const [count, setCount] = useState(4);
  const [loading, setLoading] = useState(false);
  const loadMore = () => {
    setLoading(true);
    setTimeout(() => {
      setCount((value) => Math.min(value + 4, ALL.length));
      setLoading(false);
    }, 300);
  };
  return (
    <Feed
      label="새 소식"
      headingLevel={3}
      total={ALL.length}
      hasMore={count < ALL.length}
      loading={loading}
      onLoadMore={loadMore}
      items={ALL.slice(0, count).map((item) => ({
        ...item,
        content: (
          <TextLink href="#" className="self-start">
            {`${item.title} 자세히`}
          </TextLink>
        ),
      }))}
    />
  );
}
