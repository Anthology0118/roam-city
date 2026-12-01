package com.roamcity.ai.data.model;

import java.io.Serializable;

public class CartItem implements Serializable {
    public long rowId;
    public String productId;
    public String title;
    public String spec;
    public String image;
    public int price;
    public int count;
    public boolean selected = true;

    public String getImageUri() {
        return "file:///android_asset/scenes/" + (image != null ? image : "gugong.webp");
    }
}
