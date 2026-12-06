package com.roamcity.ai.data.model;

import java.io.Serializable;

public class ReviewItem implements Serializable {
    public long id;
    public long userId;
    public String targetType; // "PRODUCT" or "SPOT"
    public String targetId;
    public String orderRef;
    public String author;
    public int rating;
    public String content;
    public String tags;
    public String createdAt;
}
