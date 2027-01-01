import { useEffect } from 'react';
import { useSearchParams } from 'react-router';

/**
 * 구매자가 결제창이나 결제 수단의 등록 창을 닫고 돌아왔는지. 서버가 결제된 금액이 없는 것을 확인한 뒤에만 주소에 표시한다
 * (`PaymentPages.WINDOW_CLOSED`).
 *
 * 화면에 표시한 뒤에는 주소에서 제거한다: 새로 고침하거나 주소를 저장해 다시 열면 그 사이에 결제했을 수 있다. 라우터로 이동하면 초점이
 * 제목으로 다시 이동하므로 주소만 변경한다.
 */
export function useWindowClosed(shown: boolean): boolean {
  const closed = useSearchParams()[0].get('window') === 'closed';
  useEffect(() => {
    if (!closed || !shown) return;
    const url = new URL(window.location.href);
    url.searchParams.delete('window');
    window.history.replaceState(window.history.state, '', url);
  }, [closed, shown]);
  return closed;
}
