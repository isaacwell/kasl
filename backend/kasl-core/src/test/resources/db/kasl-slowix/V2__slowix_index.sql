-- 트랜잭션 밖에서 실행된다
CREATE INDEX CONCURRENTLY slowix_item_wait_ix ON kasl.slowix_item (kasl.slowix_wait(id));
