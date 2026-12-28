package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.core.NearestNames;
import java.lang.reflect.RecordComponent;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.core.ResolvableType;

/**
 * 설정 record가 아는 이름을 환경 변수의 모양({@code KASL_FILES_DIR})으로 모으고, 거기에 없는 {@code KASL_} 환경 변수를 찾는다.
 *
 * <p>
 * 환경 변수의 이름은 설정 이름으로 되돌릴 수 없으므로({@code _}가 점인지 줄표인지 알 수 없다) 거꾸로 아는 이름을 모두 바꿔 비교한다. Spring이 받아들이는 두 모양을 함께 본다: 줄표를 뺀
 * 것({@code KASL_MEDIA_BASEURL})과 줄표를 밑줄로 바꾼 것({@code KASL_MEDIA_BASE_URL}). 한 이름에 두 모양을 섞은 것은 Spring도 읽지 않는다.
 */
final class EnvironmentSettingNames {

    private static final String PREFIX = "KASL_";

    private final Set<String> names = new HashSet<>();

    /** 아래에 오는 이름을 다 받아들이는 앞부분(이름을 사이트가 정하는 맵, 공급자마다의 설정). */
    private final Set<String> openPrefixes = new HashSet<>();

    /** 뒤에 번호가 오는 이름(목록). */
    private final Set<String> indexed = new HashSet<>();

    /** 설정 record 하나의 이름을 모두 더한다. */
    void add(String prefix, ResolvableType type) {
        add(compact(prefix), underscored(prefix), type);
    }

    /** 아래의 이름을 검사하지 않을 접두어를 더한다. */
    void addOpenPrefix(String prefix) {
        openPrefixes.add(compact(prefix) + "_");
        openPrefixes.add(underscored(prefix) + "_");
    }

    private void add(String compact, String underscored, ResolvableType type) {
        Class<?> raw = type.resolve(Object.class);
        if (raw.isRecord()) {
            for (RecordComponent component : raw.getRecordComponents()) {
                String name = component.getName();
                add(compact + "_" + name.toUpperCase(Locale.ROOT), underscored + "_" + name.replaceAll("([A-Z])", "_$1")
                        .toUpperCase(Locale.ROOT), ResolvableType.forType(component.getGenericType(), type));
            }
            return;
        }
        if (Map.class.isAssignableFrom(raw)) {
            openPrefixes.add(compact + "_");
            openPrefixes.add(underscored + "_");
            return;
        }
        names.add(compact);
        names.add(underscored);
        if (raw.isArray() || Collection.class.isAssignableFrom(raw)) {
            indexed.add(compact);
            indexed.add(underscored);
        }
    }

    /**
     * 아는 이름이 아닌 {@code KASL_} 환경 변수. 값은 보지 않는다.
     *
     * @param variables
     *            환경 변수의 이름
     * @return 이름 순
     */
    List<String> unknown(Collection<String> variables) {
        Set<String> unknown = new TreeSet<>();
        for (String variable : variables) {
            String name = variable.toUpperCase(Locale.ROOT);
            if (name.startsWith(PREFIX) && !isKnown(name)) {
                unknown.add(variable);
            }
        }
        return List.copyOf(unknown);
    }

    /** 아는 이름 가운데 가장 가까운 것. */
    List<String> nearest(String variable) {
        return NearestNames.find(variable.toUpperCase(Locale.ROOT), names, 1);
    }

    private boolean isKnown(String name) {
        return names.contains(name) || openPrefixes.stream()
                .anyMatch(name::startsWith)
                || indexed.stream()
                        .anyMatch(list -> name.startsWith(list + "_") && name.length() > list.length() + 1
                                && Character.isDigit(name.charAt(list.length() + 1)));
    }

    private static String compact(String name) {
        return name.replace("-", "")
                .replace('.', '_')
                .toUpperCase(Locale.ROOT);
    }

    private static String underscored(String name) {
        return name.replace('-', '_')
                .replace('.', '_')
                .toUpperCase(Locale.ROOT);
    }
}
