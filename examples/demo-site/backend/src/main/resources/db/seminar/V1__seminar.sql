-- 세미나 참가 신청의 자리. 신청한 사람의 정보는 코어의 폼 접수에 있고 여기에는 정원을 세는 값만 둔다.
-- submission_id: 폼의 접수 번호. 접수는 보유 기간이 지나면 코어가 파기하므로 외래 키를 걸지 않는다.
CREATE TABLE site.seminar_seat (
    submission_id bigint PRIMARY KEY,
    attend_on date NOT NULL,
    people integer NOT NULL,
    CONSTRAINT seminar_seat_people_ck CHECK (people > 0)
);

CREATE INDEX seminar_seat_attend_ix ON site.seminar_seat (attend_on);
