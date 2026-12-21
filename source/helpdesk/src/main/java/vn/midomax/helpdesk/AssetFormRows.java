package vn.midomax.helpdesk;

import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Đọc các ô lặp theo dòng của form (vd. nhiều dòng "extraCode") đúng thứ tự, giữ cả ô trống.
 * Không dùng @RequestParam List vì Spring đổi một giá trị rỗng duy nhất thành danh sách rỗng
 * và tách giá trị có dấu phẩy thành nhiều phần tử, làm lệch dòng.
 */
final class AssetFormRows {

    private AssetFormRows() {
    }

    static List<String> values(HttpServletRequest request, String name) {
        String[] raw = request.getParameterValues(name);
        return raw == null ? null : Arrays.asList(raw);
    }

    static List<Long> longs(HttpServletRequest request, String name) {
        return map(values(request, name), Long::valueOf);
    }

    static List<Integer> ints(HttpServletRequest request, String name) {
        return map(values(request, name), Integer::valueOf);
    }

    /** Ô trống hoặc không phải số -> null, vẫn giữ vị trí để khớp dòng. */
    private static <T> List<T> map(List<String> raw, Function<String, T> parse) {
        if (raw == null) return null;
        List<T> out = new ArrayList<>(raw.size());
        for (String s : raw) {
            T v = null;
            if (s != null && !s.isBlank()) {
                try {
                    v = parse.apply(s.trim());
                } catch (NumberFormatException ignored) {
                    // để null
                }
            }
            out.add(v);
        }
        return out;
    }
}
