package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import vn.midomax.helpdesk.SearchSuggestionResponse.Item;

/**
 * API gợi ý tìm kiếm (tối đa 10) cho nhóm Tài sản / Sổ hóa đơn / Chi phí quỹ.
 * Đường dẫn nằm dưới /assets và /expenses nên ModuleAccessInterceptor chặn quyền như trang gốc.
 * Khớp không phân biệt hoa thường và dấu tiếng Việt (lọc ở Java trên tập dữ liệu nhỏ của từng trang).
 */
@Controller
public class AssetFinanceSuggestController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    private AssetRepository assetRepository;
    @Autowired
    private InvoiceEntryRepository invoiceRepository;
    @Autowired
    private ToolExpenseRepository expenseRepository;

    /** Tài sản: khớp chính xác mã kiểm kê / serial lên đầu, rồi mã bắt đầu bằng từ khoá, còn lại theo thứ tự mới nhất. */
    @GetMapping("/assets/api/suggest")
    @ResponseBody
    public Map<String, Object> suggestAssets(@RequestParam(value = "q", required = false) String q) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();
        String folded = SearchSuggestionResponse.fold(query);

        List<Asset> matched = assetRepository.search(null, null, null).stream()
                .filter(a -> SearchSuggestionResponse.matches(query, a.getInventoryCode(), a.getAssignedToName(),
                        a.getModel(), a.getSerialNumber(), a.getManufacturer()))
                .collect(Collectors.toCollection(ArrayList::new));
        // sort ổn định: các dòng cùng hạng giữ nguyên thứ tự từ repository
        matched.sort((a, b) -> Integer.compare(assetRank(a, folded), assetRank(b, folded)));
        return SearchSuggestionResponse.of(matched, this::assetItem);
    }

    private int assetRank(Asset a, String folded) {
        String code = SearchSuggestionResponse.fold(a.getInventoryCode());
        String serial = SearchSuggestionResponse.fold(a.getSerialNumber());
        if (code.equals(folded) || serial.equals(folded)) return 0;
        if (code.startsWith(folded)) return 1;
        return 2;
    }

    private Item assetItem(Asset a) {
        String code = blankToNull(a.getInventoryCode());
        String title = join(" · ", code != null ? code : "Chưa có mã", blankToNull(a.getModel()));
        String subtitle = join(" · ", blankToNull(a.getAssignedToName()), blankToNull(a.getSerialNumber()));
        String keyword = firstNonBlank(a.getInventoryCode(), a.getSerialNumber(), a.getModel());
        String url = "/assets?" + (keyword != null ? "keyword=" + enc(keyword) + "&" : "") + "open=" + a.getId();
        return new Item(a.getId(), title, subtitle, blankToNull(a.getStatus()), url);
    }

    /** Sổ hóa đơn: mới nhất trước; chọn → mở sổ đã lọc, nhảy tới đúng trang và nháy sáng dòng đó. */
    @GetMapping("/expenses/invoices/api/suggest")
    @ResponseBody
    public Map<String, Object> suggestInvoices(@RequestParam(value = "q", required = false) String q) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();
        // filter(...) đã sắp theo ngày giao dịch mới nhất; lọc có dấu ở Java
        List<InvoiceEntry> all = invoiceRepository.filter(null, null, null, null, null, null);
        return SearchSuggestionResponse.filter(all,
                i -> SearchSuggestionResponse.matches(query, i.getDescription(), i.getVendor(), i.getPoRef(),
                        i.getSubCategory()),
                this::invoiceItem);
    }

    private Item invoiceItem(InvoiceEntry i) {
        String amount = String.format(Locale.GERMANY, "%,d", i.getAmount()) + " đ";
        String date = i.getTransDate() != null ? i.getTransDate().format(DATE_FMT) : null;
        String subtitle = join(" · ", blankToNull(i.getVendor()), blankToNull(i.getPoRef()), amount, date);
        String title = firstNonBlank(i.getDescription(), i.getPoRef(), i.getVendor());
        String searchText = title != null ? title.trim() : null;
        String url = "/expenses/invoices?" + (searchText != null ? "search=" + enc(searchText) + "&" : "")
                + "focus=" + i.getId();
        return new Item(i.getId(), title != null ? title : "(Không có mô tả)", subtitle,
                blankToNull(i.getSubCategory()), url);
    }

    /** Khoản chi của ĐÚNG quỹ này, mới nhất trước; không có url — trang tự mở modal sửa (mode pick). */
    @GetMapping("/expenses/fund/{fundId}/api/suggest")
    @ResponseBody
    public Map<String, Object> suggestFundExpenses(@PathVariable("fundId") Long fundId,
                                                   @RequestParam(value = "q", required = false) String q) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();
        return SearchSuggestionResponse.filter(expenseRepository.findByFundIdOrderByCreatedAtDesc(fundId),
                e -> SearchSuggestionResponse.matches(query, e.getItemName(), e.getCategory(),
                        e.getInvoiceNumber(), e.getNote(), e.getCreatedBy()),
                this::expenseItem);
    }

    private Item expenseItem(ToolExpense e) {
        String amount = String.format(Locale.GERMANY, "%,d", e.getAmount()) + " đ";
        String invoice = blankToNull(e.getInvoiceNumber()) != null ? "HĐ " + e.getInvoiceNumber() : null;
        String subtitle = join(" · ", amount, invoice, blankToNull(e.getInvoiceDateStr()), blankToNull(e.getNote()));
        String badge = blankToNull(e.getCategory());
        return new Item(e.getId(), e.getItemName() != null ? e.getItemName() : "(Không tên)", subtitle, badge, null);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static String join(String sep, String... parts) {
        return java.util.Arrays.stream(parts).filter(p -> p != null && !p.isBlank())
                .collect(Collectors.joining(sep));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
