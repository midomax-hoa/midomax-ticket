package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Biên bản giao nhận / thu hồi của một máy — trang Công cụ dụng cụ gọi khi bấm vào người dùng của máy.
 * Nằm dưới /assets nên chỉ người có phân hệ Công cụ dụng cụ gọi được (ModuleAccessInterceptor).
 */
@RestController
@RequestMapping("/assets/handover-records")
public class AssetHandoverRecordController {

    @Autowired
    private AssetHandoverRecordService recordService;

    @GetMapping("/asset/{assetId}")
    public List<AssetHandoverRecordService.Row> ofAsset(@PathVariable("assetId") Long assetId) {
        return recordService.ofAsset(assetId);
    }
}
