package ark.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ark.integration.api888.Api888Exception;

/** fail_to_fetch_task khi xem tiến độ = 888API chưa lấy được trạng thái → xem lại cùng task, không gửi task mới. */
class Api888FetchFailTest {

    @Test
    void recognisesFetchFail() {
        Api888Exception e = new Api888Exception(400, "fail_to_fetch_task", "fail_to_fetch_task – 生成服务未提供具体失败原因", null);
        assertTrue(ClipRunnerApi888.isFetchFail(e));
    }

    @Test
    void otherErrorsAreNotFetchFail() {
        assertFalse(ClipRunnerApi888.isFetchFail(new Api888Exception(400, "invalid_ratio", "bad ratio", null)));
        assertFalse(ClipRunnerApi888.isFetchFail(new Api888Exception(404, null, "not found", null)));
    }
}
