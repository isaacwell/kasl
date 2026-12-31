import { Carousel } from '../../src/ui/index.ts';

const NEWS = [
  { id: 'meeting', title: '정기 총회', body: '12월 20일 오후 2시, 본관 강당에서 열립니다.' },
  { id: 'volunteer', title: '봉사자 모집', body: '겨울 나눔 행사에 함께할 봉사자를 찾습니다.' },
  { id: 'library', title: '도서실 휴관', body: '12월 24일부터 26일까지 쉽니다.' },
];

/** 사진이 들어갈 자리 (견본이라 토큰의 바탕으로 대신한다) */
const PHOTOS = ['봄 소풍', '여름 캠프'];

/** 캐러셀: 자동으로 넘어가며, 정지·이전·다음 버튼이 슬라이드 앞에 있다. 둘째는 사진이 꽉 차는, 테두리 없는 모양이다 */
export function CarouselDemo() {
  return (
    <>
      <Carousel
        label="주요 소식"
        items={NEWS}
        getKey={(item) => item.id}
        renderItem={(item) => (
          <>
            <h3 className="m-0 text-lg font-bold">{item.title}</h3>
            <p>{item.body}</p>
          </>
        )}
      />
      <Carousel
        label="활동 사진"
        items={PHOTOS}
        getKey={(item) => item}
        autoPlay={false}
        bordered={false}
        renderItem={(item) => (
          <p className="bg-selected rounded-card m-0 flex h-32 items-center justify-center font-bold">
            {item}
          </p>
        )}
      />
    </>
  );
}
