package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class TravelNote implements Serializable {
    public String id;
    public String title;
    public String author;
    public String avatarTag;
    public String city;
    public String spotId;
    public String category;
    public String cover;
    public String localImageUri;
    public int likes;
    public int commentsCount;
    public String date;
    public List<String> tags;
    public String content;
    public boolean isLiked;

    public String getCoverUri() {
        if (localImageUri != null && !localImageUri.isEmpty()) return localImageUri;
        return "file:///android_asset/scenes/" + (cover != null ? cover : "jiuzhaigou.webp");
    }
}
