package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class Product implements Serializable {
    public String id;
    public String title;
    public String subtitle;
    public String category;
    public int price;
    public int originalPrice;
    public int sales;
    public double rating;
    public String origin;
    public String spotId;
    public String image;
    public boolean isFlashSale;
    public List<String> tags;
    public List<String> specs;
    public String desc;

    public String getAssetImageUri() {
        return "file:///android_asset/scenes/" + (image != null ? image : "gugong.webp");
    }
}
