package vn.midomax.helpdesk;

import java.time.LocalDateTime;

/**
 * Ảnh chụp ticket TRƯỚC khi sửa. Phải chụp ngay sau khi nạp ticket, trước mọi lệnh set: Hibernate
 * (open-in-view) trả về cùng một đối tượng trong cả request, nên đọc lại sau khi sửa chỉ thấy giá trị mới.
 */
public record TicketBeforeUpdate(String status, String assignee, LocalDateTime estimatedCompletionTime) {

    public static TicketBeforeUpdate of(Ticket ticket) {
        return new TicketBeforeUpdate(ticket.getStatus(), ticket.getAssignee(), ticket.getEstimatedCompletionTime());
    }
}
