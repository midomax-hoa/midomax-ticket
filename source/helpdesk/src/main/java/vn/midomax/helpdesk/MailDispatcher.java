package vn.midomax.helpdesk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Gửi mail ở nền để request không phải chờ Microsoft Graph. Hai làn, mỗi làn MỘT thread:
 * mail lẻ — ticket, bảng công gửi riêng một người (giữ đúng thứ tự các mail của một ticket) —
 * và mail bảng công hàng loạt (chạy lâu, không được làm chậm mail lẻ). Executor cố ý không là bean để không
 * thay đổi executor mặc định của Spring Boot.
 */
@Component
public class MailDispatcher implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);
    private static final int TICKET_QUEUE_CAPACITY = 1000;
    /** Docker giết container sau 10 giây nên chỉ chờ tối đa chừng này. */
    private static final long SHUTDOWN_WAIT_MS = 8000;

    private final ThreadPoolExecutor ticketLane;
    private final ThreadPoolExecutor bulkLane = lane("mail-bulk", new LinkedBlockingQueue<>());
    private final CountDownLatch stopping = new CountDownLatch(1);
    private volatile boolean running;

    @Autowired
    public MailDispatcher() {
        this(TICKET_QUEUE_CAPACITY);
    }

    MailDispatcher(int ticketQueueCapacity) {
        ticketLane = lane("mail-ticket", new ArrayBlockingQueue<>(ticketQueueCapacity));
    }

    private static ThreadPoolExecutor lane(String name, BlockingQueue<Runnable> queue) {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, queue, task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Không bao giờ ném lỗi vào request: hàng đầy hoặc đang tắt máy thì chỉ ghi log. */
    public boolean submitTicketMail(String description, Runnable mail) {
        return submit(ticketLane, description, mail);
    }

    /** @return false nếu không nhận được (đang tắt máy) */
    public boolean submitBulk(String description, Runnable run) {
        return submit(bulkLane, description, run);
    }

    private boolean submit(ThreadPoolExecutor lane, String description, Runnable task) {
        try {
            lane.execute(() -> {
                try {
                    task.run();
                } catch (Throwable e) {
                    log.error("[MAIL] Tác vụ nền lỗi ({}): {}", description, e.getMessage(), e);
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            log.error("[MAIL] Không nhận được mail (hàng đợi đầy hoặc máy chủ đang tắt): {}", description);
            return false;
        }
    }

    public boolean isStopping() {
        return stopping.getCount() == 0;
    }

    /** Nghỉ giữa hai mail hàng loạt. @return false nếu máy chủ đang tắt, phải dừng đợt gửi */
    public boolean pauseBulk(long millis) {
        try {
            return !stopping.await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Cho test: chờ xong mọi mail ticket đã xếp hàng trước lời gọi này. */
    void awaitTicketMails() {
        await(ticketLane);
    }

    /** Cho test: chờ xong mọi đợt gửi hàng loạt đã xếp hàng trước lời gọi này. */
    void awaitBulkMails() {
        await(bulkLane);
    }

    private static void await(ThreadPoolExecutor lane) {
        try {
            lane.submit(() -> { }).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Hàng đợi mail chưa xử lý xong", e);
        }
    }

    @Override
    public void start() {
        running = true;
    }

    /**
     * Ngừng nhận việc. Đợt bảng công dừng ở giữa hai mail (dòng chưa gửi được đánh dấu lỗi
     * lúc khởi động lại); mail ticket đã xếp hàng được gửi nốt trong tối đa vài giây.
     */
    @Override
    public void stop() {
        running = false;
        long deadline = System.currentTimeMillis() + SHUTDOWN_WAIT_MS;
        bulkLane.shutdown();
        List<Runnable> dropped = new ArrayList<>();
        bulkLane.getQueue().drainTo(dropped); // xoá trước khi đánh thức worker, kẻo nó lấy luôn đợt kế tiếp
        stopping.countDown();
        if (!dropped.isEmpty()) log.warn("[MAIL] Tắt máy: bỏ {} mail (hoặc đợt mail) hàng loạt đang chờ, chưa gửi", dropped.size());
        ticketLane.shutdown();
        try {
            if (!ticketLane.awaitTermination(SHUTDOWN_WAIT_MS, TimeUnit.MILLISECONDS)) {
                log.error("[MAIL] Tắt máy khi còn {} mail ticket chưa gửi", ticketLane.getQueue().size());
                ticketLane.shutdownNow();
            }
            // Mail bảng công đang gửi dở: chờ nốt trong phần thời gian còn lại để kịp ghi trạng thái
            bulkLane.awaitTermination(Math.max(0, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Phase thấp hơn web server nên chỉ dừng SAU khi web server đã xử lý xong các request. */
    @Override
    public int getPhase() {
        return 0;
    }
}
