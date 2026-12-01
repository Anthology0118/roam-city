package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class Spot implements Serializable {
    public String id;
    public String name;
    public String en_name;
    public String city;
    public String category;
    public double rating;
    public int price;
    public String days_label;
    public double duration_hours;
    public int views;
    public String scene;
    public String scene_webp;
    public String description;
    public List<String> tags;
    public double lat;
    public double lng;
    public int daily_stock;

    public String getShortName() {
        if (name == null) return "";
        int idx = name.indexOf("·");
        return idx > 0 ? name.substring(idx + 1).trim() : name;
    }

    public String getAssetSceneUri() {
        String f = (scene_webp != null && !scene_webp.isEmpty()) ? scene_webp
                : (scene != null ? scene.replace(".jpg", ".webp") : "gugong.webp");
        return "file:///android_asset/scenes/" + f;
    }
}
