package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Trang xem biên bản giao nhận / thu hồi của mọi tài sản, theo từng người. Quyền: module ASSETS. */
@Controller
@RequestMapping("/assets/handover-records")
public class AssetHandoverRecordController {

    @Autowired
    private AssetHandoverRecordService recordService;

    @GetMapping
    public String list(@RequestParam(value = "q", required = false) String q,
                       @RequestParam(value = "type", defaultValue = "ALL") String type,
                       @RequestParam(value = "status", defaultValue = "ALL") String status,
                       @RequestParam(value = "page", defaultValue = "1") int page,
                       Model model) {
        AssetHandoverRecordService.Result result = recordService.search(q, type, status, page);
        model.addAttribute("result", result);
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("type", type);
        model.addAttribute("status", status);
        return "asset-handover-records";
    }
}
