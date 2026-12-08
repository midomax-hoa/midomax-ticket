package vn.midomax.helpdesk;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Dạng trả về chung của mọi API gợi ý tìm kiếm (ô tìm có data-typeahead, xem server-typeahead-suggestions.js):
 * {@code {items:[{id,title,subtitle,badge,url}], more:boolean}} — tối đa {@link #LIMIT} kết quả.
 * Truy vấn DB nên lấy LIMIT + 1 dòng ({@link #page()}) để biết còn kết quả nữa hay không.
 */
public final class SearchSuggestionResponse {

    public static final int LIMIT = 10;
    /** Từ khoá dài hơn mức này bị cắt — chặn chuỗi bất thường đi thẳng vào câu LIKE. */
    public static final int MAX_QUERY_LENGTH = 100;

    private SearchSuggestionResponse() {
    }

    /** Một dòng gợi ý; url null = trang tự xử lý khi chọn (mở modal, điền ô...). */
    public record Item(Object id, String title, String subtitle, String badge, String url) {
    }

    /** Trang đầu LIMIT + 1 dòng cho truy vấn DB. */
    public static Pageable page() {
        return PageRequest.of(0, LIMIT + 1);
    }

    /** Từ khoá đã cắt khoảng trắng và giới hạn độ dài; rỗng nếu null. */
    public static String clean(String q) {
        String s = q == null ? "" : q.trim().replaceAll("\\s+", " ");
        return s.length() > MAX_QUERY_LENGTH ? s.substring(0, MAX_QUERY_LENGTH) : s;
    }

    /** So khớp không phân biệt hoa thường và dấu tiếng Việt ("nguyen" khớp "Nguyễn"). */
    public static String fold(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    /** true nếu một trong các trường chứa từ khoá (đã bỏ dấu). */
    public static boolean matches(String query, String... fields) {
        String q = fold(clean(query));
        if (q.isEmpty()) return false;
        for (String f : fields) {
            if (f != null && fold(f).contains(q)) return true;
        }
        return false;
    }

    /** Đóng gói kết quả: cắt còn LIMIT dòng, more = có dòng thứ LIMIT + 1. */
    public static <T> Map<String, Object> of(List<T> rows, Function<T, Item> mapper) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", rows.stream().limit(LIMIT).map(mapper).collect(Collectors.toList()));
        res.put("more", rows.size() > LIMIT);
        return res;
    }

    /** Lọc danh sách đã nạp sẵn (đã áp quyền xem) rồi đóng gói — dùng khi dữ liệu nhỏ hoặc phải lọc theo quyền ở Java. */
    public static <T> Map<String, Object> filter(List<T> source, Predicate<T> match, Function<T, Item> mapper) {
        return of(source.stream().filter(match).limit(LIMIT + 1L).collect(Collectors.toList()), mapper);
    }

    /** Kết quả rỗng (từ khoá trống). */
    public static Map<String, Object> empty() {
        return of(List.of(), x -> null);
    }
}
