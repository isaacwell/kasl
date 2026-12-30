const STORAGE_KEY = 'kasl-scroll';

/**
 * 방문 기록 항목별 스크롤 위치. 이름은 `location.key`에 주소를 붙인 것이다(`scrollKey`).
 * 라우터의 스크롤 복원은 주소가 바뀐 직후에 동작해 데이터를 다시 불러오는 뒤로 가기에서 맨 위로 간다.
 * 그래서 위치는 여기에 적어 두고, 복원은 감싸개가 본문이 그려진 뒤에 한다.
 * 새로 고침 뒤에도 되살리도록 탭이 살아 있는 동안 `sessionStorage`에 둔다.
 */
export interface ScrollMemory {
  save: (key: string, y: number) => void;
  read: (key: string) => number | undefined;
  /** 페이지를 떠날 때 저장소에 적는다 */
  persist: () => void;
}

/**
 * 방문 기록 항목의 이름. 문서를 새로 열면(주소 직접 입력, 다른 문서에서 온 링크) 라우터의 key가 늘 `default`라, key만으로는
 * 앞 문서에서 보던 위치가 다른 화면에 되살아난다. 주소까지 함께 본다.
 */
export function scrollKey(location: { key: string; pathname: string; search: string }): string {
  return `${location.key} ${location.pathname}${location.search}`;
}

/**
 * 이 문서를 연 방법이 앞에서 보던 위치를 되살릴 방법인지: 새로 고침과 뒤로·앞으로 가기만이다. 주소를 다시 입력하거나 링크로 새로 열면
 * 맨 위에서 시작한다. 여는 방법을 알 수 없는 브라우저에서는 되살린다.
 */
export function restoresScroll(): boolean {
  const [entry] = performance.getEntriesByType('navigation') as PerformanceNavigationTiming[];
  return entry === undefined || entry.type === 'reload' || entry.type === 'back_forward';
}

export function createScrollMemory(): ScrollMemory {
  let positions: Record<string, number> | undefined;

  function load(): Record<string, number> {
    if (positions === undefined) {
      try {
        positions = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? '{}') as Record<
          string,
          number
        >;
      } catch {
        // 저장소를 쓸 수 없으면(사생활 보호 모드 등) 이번 화면 안에서만 기억한다
        positions = {};
      }
    }
    return positions;
  }

  return {
    save(key, y) {
      load()[key] = y;
    },
    read(key) {
      return load()[key];
    },
    persist() {
      try {
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(load()));
      } catch {
        // 저장하지 못해도 화면 동작에는 영향이 없다
      }
    },
  };
}
