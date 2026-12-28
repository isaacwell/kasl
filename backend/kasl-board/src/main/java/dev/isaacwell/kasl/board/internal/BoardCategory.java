package dev.isaacwell.kasl.board.internal;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.annotations.BatchSize;
import org.jspecify.annotations.Nullable;

/**
 * 게시판의 분류 하나. 게시판에 딸린 값이라 수정 시각이나 버전을 따로 두지 않는다(게시판의 버전이 함께 오른다).
 */
@Entity
@Table(schema = "kasl", name = "board_category")
public class BoardCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_id", nullable = false, updatable = false)
    private Board board;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int sortOrder;

    /** 기본 언어가 아닌 언어의 이름(언어 표기 → 이름). 없는 언어는 기본 언어의 이름으로 보인다. */
    @ElementCollection
    @CollectionTable(schema = "kasl", name = "board_category_name", joinColumns = @JoinColumn(name = "category_id"))
    @MapKeyColumn(name = "locale")
    @Column(name = "name", nullable = false)
    @BatchSize(size = 50)
    private Map<String, String> names = new HashMap<>();

    /** JPA용. */
    @SuppressWarnings("NullAway.Init")
    protected BoardCategory() {
        this.name = "";
    }

    /**
     * @param board
     *            이 분류가 속한 게시판
     * @param name
     *            분류 이름
     * @param sortOrder
     *            게시판 안에서의 순서
     */
    public BoardCategory(Board board, String name, int sortOrder) {
        this.board = board;
        this.name = name;
        this.sortOrder = sortOrder;
    }

    /**
     * DB가 매긴 id. 아직 저장하지 않았으면 {@code null}.
     */
    public @Nullable Long getId() {
        return id;
    }

    public Board getBoard() {
        return board;
    }

    public String getName() {
        return name;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    /**
     * 이름과 순서를 바꾼다.
     */
    public void change(String newName, int newSortOrder) {
        this.name = newName;
        this.sortOrder = newSortOrder;
    }

    /**
     * 기본 언어가 아닌 언어의 이름(언어 표기 → 이름). 돌려준 지도는 고칠 수 없다.
     */
    public Map<String, String> getNames() {
        return Collections.unmodifiableMap(names);
    }

    /**
     * 그 언어의 이름. 없으면 {@code null}이다(기본 언어의 이름으로 보인다).
     */
    public @Nullable String nameIn(String locale) {
        return names.get(locale);
    }

    /**
     * 다른 언어의 이름을 통째로 맞춘다. 새 지도에 없는 언어는 지운다.
     */
    public void replaceNames(Map<String, String> next) {
        names.keySet()
                .retainAll(next.keySet());
        for (Map.Entry<String, String> entry : next.entrySet()) {
            if (!entry.getValue()
                    .equals(names.get(entry.getKey()))) {
                names.put(entry.getKey(), entry.getValue());
            }
        }
    }
}
