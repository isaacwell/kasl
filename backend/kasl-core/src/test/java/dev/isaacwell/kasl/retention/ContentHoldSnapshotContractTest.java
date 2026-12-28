package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.trash.Trash;
import org.springframework.beans.factory.annotation.Autowired;

/** 콘텐츠 종류의 사본(코어가 넣는다)이 계약을 지키는지: 제목과 행 전체, 그 글에 연결된 파일. 관리자가 쓰는 글이라 회원 보류가 함께 뜨지 않는다. */
@KaslIntegrationTest(classes = TestApplication.class)
class ContentHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private TestArticles articles;

    @Autowired
    private TestFiles files;

    @Autowired
    private Trash trash;

    @Override
    protected String targetType() {
        return TestContentFeatures.ARTICLE;
    }

    @Override
    protected long createTarget(String marker) {
        TestArticles.cleanUp();
        long id = articles.create(marker);
        files.uploadAndLink(Owner.of(TestContentFeatures.ARTICLE, id), "attachment");
        return id;
    }

    @Override
    protected boolean editTarget(long id, String marker) {
        articles.with(id, article -> article.changeBody("<p>" + marker + "</p>", 1));
        return true;
    }

    @Override
    protected boolean deleteTarget(long id) {
        articles.with(id, trash::moveToTrash);
        return true;
    }
}
