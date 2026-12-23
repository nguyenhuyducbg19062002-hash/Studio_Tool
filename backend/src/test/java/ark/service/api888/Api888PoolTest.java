package ark.service.api888;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.config.Config;
import ark.integration.api888.Api888Exception;

/** Chia luồng 888API cho nhiều tài khoản: chia đều, ghim, hết tiền thì chia lại, thêm tài khoản thì việc đang chờ chạy ngay. */
class Api888PoolTest {
    @TempDir
    Path dir;

    private Api888Accounts accounts(int n) {
        Api888Accounts a = new Api888Accounts(dir.resolve("a.json"), null);
        for (int i = 1; i <= n; i++) a.add("TK" + i, "sk-key-number-" + i);
        return a;
    }

    @Test
    void splitsTotalEvenlyAndHonoursPins() {
        Api888Accounts a = accounts(10);
        Map<String, Integer> q = Api888Pool.split(a.all(), 20);
        assertTrue(q.values().stream().allMatch(v -> v == 2), "20 luồng / 10 tài khoản = 2 mỗi tài khoản");

        Api888Accounts b = new Api888Accounts(dir.resolve("b.json"), null);
        for (int i = 1; i <= 3; i++) b.add(null, "sk-b-" + i);
        assertEquals(List.of(7, 7, 6), List.copyOf(Api888Pool.split(b.all(), 20).values()));

        b.update("1", null, null, 10); // ghim 10 → 2 tài khoản còn lại chia 10
        assertEquals(List.of(10, 5, 5), List.copyOf(Api888Pool.split(b.all(), 20).values()));

        assertTrue(Api888Pool.split(b.all(), 0).values().stream().skip(1).allMatch(v -> v == Api888Accounts.AUTO_PER_ACCOUNT));
    }

    @Test
    void accountOutOfMoneyGivesItsThreadsToOthers() {
        Api888Accounts a = accounts(3);
        a.setTotalThreads(9);
        a.setState("2", Api888Accounts.State.NO_MONEY, "hết tiền");
        Map<String, Integer> q = Api888Pool.split(a.all(), a.totalThreads());
        assertEquals(0, q.get("2"));
        assertEquals(9, q.get("1") + q.get("3"));
    }

    @Test
    void leasesSpreadOverAccountsAndQuotaFailureMovesWork() throws Exception {
        Api888Accounts a = accounts(2);
        a.setTotalThreads(2);
        Api888Pool pool = new Api888Pool(a, new Config());
        Api888Pool.Lease l1 = pool.acquire(Api888Pool.Kind.IMAGE, null, null);
        Api888Pool.Lease l2 = pool.acquire(Api888Pool.Kind.IMAGE, null, null);
        assertNotEquals(l1.accountId(), l2.accountId(), "mỗi tài khoản 1 luồng → 2 ảnh ở 2 tài khoản");

        // hết chỗ: ảnh thứ 3 chờ; thêm tài khoản mới (tổng luồng chia lại) → chạy ngay
        CompletableFuture<Api888Pool.Lease> third = CompletableFuture.supplyAsync(() -> {
            try {
                return pool.acquire(Api888Pool.Kind.IMAGE, null, null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(300);
        assertTrue(!third.isDone());
        a.add("TK mới", "sk-new");
        a.setTotalThreads(3);
        pool.changed();
        assertEquals("3", third.get(5, TimeUnit.SECONDS).accountId());

        // tài khoản 1 hết tiền lúc gửi → nghỉ, việc mới không lấy tài khoản 1 nữa
        assertTrue(pool.failed(l1, new Api888Exception(402, "insufficient_quota", "quota is not enough", null)));
        l1.release();
        assertEquals(Api888Accounts.State.NO_MONEY, a.get(l1.accountId()).state);
        Api888Pool.Lease l4 = pool.acquire(Api888Pool.Kind.IMAGE, null, null);
        assertNotEquals(l1.accountId(), l4.accountId());
    }

    @Test
    void noActiveAccountIsAQuotaError() {
        Api888Accounts a = accounts(1);
        a.setState("1", Api888Accounts.State.NO_MONEY, "x");
        Api888Pool pool = new Api888Pool(a, new Config());
        Api888Exception e = assertThrows(Api888Exception.class, () -> pool.acquire(Api888Pool.Kind.VIDEO, null, null));
        assertTrue(e.quota(), "không còn tài khoản → coi như hết tiền (dự án tạm dừng)");
    }

    @Test
    void importLinesAcceptKeyOrNameAndKey() {
        var l = Api888Accounts.parse("sk-aaa\nTài khoản B | sk-bbb\nC\tsk-ccc\n# ghi chú\n");
        assertEquals(3, l.size());
        assertEquals("sk-aaa", l.get(0).key());
        assertEquals("Tài khoản B", l.get(1).name());
        assertEquals("sk-ccc", l.get(2).key());
    }
}
