package com.dating.match.recommend;

import com.dating.match.dto.RecoUser;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 按比例 merge（D0/D1 共用，PRD §4.2.5）。
 * BH 优先用足，缺口全部 DH 顶替；交错插入：每 round(1/bh_ratio) 张 DH 间塞 1 张 BH。
 */
@Component
public class FeedMerger {

    /**
     * @return merge 结果（≤ feedSize；仅当 DH 池也不足时才短于 feedSize）
     */
    public List<RecoUser> merge(List<RecoUser> bhQueue, List<RecoUser> dhQueue,
                                double bhRatio, int feedSize) {
        int targetBh = (int) Math.round(feedSize * clamp(bhRatio, 0, 1));
        int targetDh = feedSize - targetBh;

        int actualBh = Math.min(targetBh, bhQueue.size());
        int shortBh  = targetBh - actualBh;
        int actualDh = Math.min(targetDh + shortBh, dhQueue.size());

        int step = actualBh == 0 ? Integer.MAX_VALUE
                : Math.max(2, (int) Math.round(1.0 / Math.max(1e-6, bhRatio)));

        List<RecoUser> result = new ArrayList<>(actualBh + actualDh);
        int bi = 0, di = 0;
        while (bi < actualBh || di < actualDh) {
            boolean bhSlot = (result.size() % step == step - 1) || di >= actualDh;
            if (bhSlot && bi < actualBh) {
                result.add(bhQueue.get(bi++));
            } else if (di < actualDh) {
                result.add(dhQueue.get(di++));
            } else {
                result.add(bhQueue.get(bi++));   // DH 用完，剩余 BH 排到底
            }
        }
        return result;
    }

    /** bh_short_ratio 监控口径：short / target_bh（持续 > 30% 报警，PRD §4.2.5） */
    public double bhShortRatio(int bhQueueSize, double bhRatio, int feedSize) {
        int targetBh = (int) Math.round(feedSize * clamp(bhRatio, 0, 1));
        if (targetBh == 0) return 0;
        return (double) Math.max(0, targetBh - bhQueueSize) / targetBh;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
