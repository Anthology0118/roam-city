package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class ShopOrder implements Serializable {
    public String orderNo;
    public String receiver;
    public String phone;
    public String address;
    public String itemsSummary;
    public String coverImage;
    public int totalAmount;
    public int discountAmount;
    public String status; // "待发货", "待收货", "已完成"
    public String payMethod;
    public String trackingNo;
    public String createdAt;
    public List<CartItem> items;

    public String getCoverUri() {
        return "file:///android_asset/scenes/" + (coverImage != null ? coverImage : "gugong.webp");
    }
}
