package com.dating.payment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Twitter Snowflake 变体。
 * 结构：符号位(1) | 时间戳毫秒差(41) | 数据中心(5) | 机器(5) | 序列号(12)
 */
@Component
public class SnowflakeIdGenerator {

    private static final long EPOCH       = 1700000000000L; // 2023-11-15 基准
    private static final long DC_BITS     = 5L;
    private static final long WORKER_BITS = 5L;
    private static final long SEQ_BITS    = 12L;

    private static final long MAX_DC     = ~(-1L << DC_BITS);
    private static final long MAX_WORKER = ~(-1L << WORKER_BITS);
    private static final long MAX_SEQ    = ~(-1L << SEQ_BITS);

    private static final long WORKER_SHIFT = SEQ_BITS;
    private static final long DC_SHIFT     = SEQ_BITS + WORKER_BITS;
    private static final long TS_SHIFT     = SEQ_BITS + WORKER_BITS + DC_BITS;

    private final long datacenterId;
    private final long workerId;
    private long sequence   = 0L;
    private long lastMillis = -1L;

    public SnowflakeIdGenerator(
            @Value("${app.snowflake.datacenter-id:0}") long datacenterId,
            @Value("${app.snowflake.worker-id:0}") long workerId) {
        if (datacenterId > MAX_DC || datacenterId < 0) throw new IllegalArgumentException("datacenterId out of range");
        if (workerId > MAX_WORKER || workerId < 0)     throw new IllegalArgumentException("workerId out of range");
        this.datacenterId = datacenterId;
        this.workerId     = workerId;
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        if (now == lastMillis) {
            sequence = (sequence + 1) & MAX_SEQ;
            if (sequence == 0) now = tilNextMillis(lastMillis);
        } else {
            sequence = 0L;
        }
        lastMillis = now;
        return ((now - EPOCH) << TS_SHIFT)
                | (datacenterId << DC_SHIFT)
                | (workerId << WORKER_SHIFT)
                | sequence;
    }

    private long tilNextMillis(long last) {
        long ts = System.currentTimeMillis();
        while (ts <= last) ts = System.currentTimeMillis();
        return ts;
    }
}
