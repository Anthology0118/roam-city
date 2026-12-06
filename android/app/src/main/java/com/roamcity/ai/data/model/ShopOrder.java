package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class ShopOrder implements Serializable {
    public String orderNo;
    public long userId = 1L;
    public String receiver;
    public String phone;
    public String address;
    public String itemsSummary;
    public String coverImage;
    public int totalAmount;
    public int discountAmount;
    public String status; // "待发货", "待收货", "待自提", "已完成", "已取消"
    public String payMethod;
    public String trackingNo;
    public String createdAt;
    public String deliveryMode = "EXPRESS"; // "EXPRESS" or "PICKUP"
    public String pickupPointId;
    public String pickupPointName;
    public String pickupAddress;
    public String pickupCode;
    public String pickupSlot;
    public String verifiedAt;
    public List<CartItem> items;

    public boolean isPickup() {
        return "PICKUP".equals(deliveryMode);
    }

    public String getCoverUri() {
        return "file:///android_asset/scenes/" + (coverImage != null ? coverImage : "gugong.webp");
    }
}
