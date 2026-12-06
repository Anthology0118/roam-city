package com.roamcity.ai.data.model;

import java.io.Serializable;

public class CouponItem implements Serializable {
    public String id;
    public String title;
    public int threshold;
    public int discount;
    public String expireDate;
    public String desc;
    public String status = "AVAILABLE"; // "AVAILABLE" or "USED"
    public String claimedAt;
    public String usedOrderNo;
    public String usedAt;
}
