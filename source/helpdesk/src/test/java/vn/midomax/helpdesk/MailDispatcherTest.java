package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Hai làn gửi mail nền: giữ thứ tự, lỗi không giết thread, đầy hàng không ném lỗi, tắt máy gọn. */
@ExtendWith(OutputCaptureExtension.class)
class MailDispatcherTest {

    private final List<String> done = new CopyOnWriteArrayList<>();

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void mailHongKhongLamDungCacMailSauVaGiuThuTu() {
        MailDispatcher dispatcher = new MailDispatcher();
        dispatcher.submitTicketMail("1", () -> done.add("1"));
        dispatcher.submitTicketMail("2", () -> { throw new IllegalStateException("Graph từ chối"); });
        dispatcher.submitTicketMail("3", () -> { throw new AssertionError("lỗi nặng"); });
        dispatcher.submitTicketMail("4", () -> done.add("4"));
        dispatcher.awaitTicketMails();
        assertThat(done).containsExactly("1", "4");
        dispatcher.stop();
    }

    @Test
    void hangDayThiBoMailChuKhongNemLoi() {
        MailDispatcher dispatcher = new MailDispatcher(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        dispatcher.submitTicketMail("đang gửi", () -> { started.countDown(); awaitQuietly(release); });
        awaitQuietly(started);
        dispatcher.submitTicketMail("chờ", () -> done.add("chờ"));
        dispatcher.submitTicketMail("tràn", () -> done.add("tràn"));
        release.countDown();
        dispatcher.stop();
        assertThat(done).containsExactly("chờ");
    }

    @Test
    void tatMayGuiNotMailTicketVaDungDotHangLoatGiuaHaiMail(CapturedOutput output) throws InterruptedException {
        MailDispatcher dispatcher = new MailDispatcher();
        CountDownLatch bulkSentOne = new CountDownLatch(1);
        dispatcher.submitBulk("đợt", () -> {
            done.add("bulk-1");
            bulkSentOne.countDown();
            if (dispatcher.pauseBulk(60_000)) done.add("bulk-2");
        });
        dispatcher.submitBulk("đợt sau", () -> done.add("bulk-3"));
        CountDownLatch release = new CountDownLatch(1);
        dispatcher.submitTicketMail("1", () -> { awaitQuietly(release); done.add("t1"); });
        dispatcher.submitTicketMail("2", () -> done.add("t2"));
        awaitQuietly(bulkSentOne);

        Thread stop = new Thread(dispatcher::stop);
        stop.start();
        release.countDown();
        stop.join(10_000);

        assertThat(stop.isAlive()).isFalse();
        assertThat(done).containsExactlyInAnyOrder("bulk-1", "t1", "t2");
        assertThat(output.getOut()).containsPattern("WARN.*MailDispatcher.* 1 mail");
        dispatcher.submitTicketMail("muộn", () -> done.add("muộn")); // không ném lỗi
        assertThat(dispatcher.submitBulk("muộn", () -> { })).isFalse();
    }
}
