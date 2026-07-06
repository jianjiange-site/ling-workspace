package com.dating.payment.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商品定义（硬编码 PRODUCT_DEFS，设计文档 §4.3）。
 * 金币商品 1~6；订阅商品 sub-weekly / sub-monthly / sub-yearly（既发付费币又升订阅档）。
 *
 * 价格单位「分」；amount(元) = priceCents / 100。
 */
@Service
public class InfoService {

    /**
     * @param title        展示标题
     * @param priceCents   价格（分）
     * @param coins        发放付费金币数
     * @param subscription 是否订阅商品
     * @param tier         订阅档位（2=WEEKLY 3=MONTHLY 4=YEARLY），非订阅为 0
     * @param durationDays 订阅时长（天），非订阅为 0
     */
    public record ProductDef(String title, int priceCents, long coins,
                             boolean subscription, int tier, int durationDays) {
    }

    private static final Map<String, ProductDef> PRODUCT_DEFS = new LinkedHashMap<>();

    static {
        // 金币档
        PRODUCT_DEFS.put("1", new ProductDef("100 金币",   99,   100,   false, 0, 0));
        PRODUCT_DEFS.put("2", new ProductDef("550 金币",   499,  550,   false, 0, 0));
        PRODUCT_DEFS.put("3", new ProductDef("1150 金币",  999,  1150,  false, 0, 0));
        PRODUCT_DEFS.put("4", new ProductDef("2400 金币",  1999, 2400,  false, 0, 0));
        PRODUCT_DEFS.put("5", new ProductDef("6250 金币",  4999, 6250,  false, 0, 0));
        PRODUCT_DEFS.put("6", new ProductDef("13000 金币", 9999, 13000, false, 0, 0));
        // 订阅档（订阅送币）
        PRODUCT_DEFS.put("sub-weekly",  new ProductDef("周卡",  999,  1000, true, 2, 7));
        PRODUCT_DEFS.put("sub-monthly", new ProductDef("月卡",  2999, 3000, true, 3, 30));
        PRODUCT_DEFS.put("sub-yearly",  new ProductDef("年卡",  7999, 8000, true, 4, 365));
    }

    /** 查商品定义；不存在返回 null。 */
    public ProductDef find(String productId) {
        return productId == null ? null : PRODUCT_DEFS.get(productId);
    }

    public boolean isSubscription(String productId) {
        ProductDef def = find(productId);
        return def != null && def.subscription();
    }
}
