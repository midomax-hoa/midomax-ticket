package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test thuần cho dạng trả về chung của API gợi ý tìm kiếm (tối đa 10 kết quả). */
class SearchSuggestionResponseTest {

    @Test
    void matchesIgnoresCaseAndVietnameseAccents() {
        assertThat(SearchSuggestionResponse.matches("nguyen van", "Nguyễn Văn An")).isTrue();
        assertThat(SearchSuggestionResponse.matches("DUONG", "Đường truyền")).isTrue();
        assertThat(SearchSuggestionResponse.matches("may in", null, "Máy in tầng 2")).isTrue();
        assertThat(SearchSuggestionResponse.matches("laptop", "Máy in")).isFalse();
        assertThat(SearchSuggestionResponse.matches("   ", "bất kỳ")).isFalse();
    }

    @Test
    void cleanTrimsCollapsesSpacesAndCapsLength() {
        assertThat(SearchSuggestionResponse.clean("  máy   in  ")).isEqualTo("máy in");
        assertThat(SearchSuggestionResponse.clean(null)).isEmpty();
        assertThat(SearchSuggestionResponse.clean("x".repeat(500))).hasSize(SearchSuggestionResponse.MAX_QUERY_LENGTH);
    }

    @Test
    @SuppressWarnings("unchecked")
    void resultIsCappedAtTenAndReportsMore() {
        List<Integer> eleven = IntStream.rangeClosed(1, 11).boxed().collect(Collectors.toList());
        Map<String, Object> res = SearchSuggestionResponse.of(eleven,
                i -> new SearchSuggestionResponse.Item(i, "Mục " + i, null, null, null));
        assertThat((List<SearchSuggestionResponse.Item>) res.get("items")).hasSize(SearchSuggestionResponse.LIMIT);
        assertThat(res.get("more")).isEqualTo(true);

        Map<String, Object> few = SearchSuggestionResponse.filter(List.of("Máy in", "Laptop", "máy in màu"),
                s -> SearchSuggestionResponse.matches("may in", s), s -> new SearchSuggestionResponse.Item(s, s, null, null, null));
        assertThat((List<SearchSuggestionResponse.Item>) few.get("items")).extracting(SearchSuggestionResponse.Item::title)
                .containsExactly("Máy in", "máy in màu");
        assertThat(few.get("more")).isEqualTo(false);
        assertThat((List<?>) SearchSuggestionResponse.empty().get("items")).isEmpty();
    }
}
