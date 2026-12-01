package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;

public class DestinationRegion implements Serializable {
    public String region;
    public String provinces;
    public String bestSeason;
    public String climate;
    public List<String> foods;
    public String cover;
    public String desc;
    public List<String> keywords;

    public String getCoverUri() {
        return "file:///android_asset/scenes/" + (cover != null ? cover : "guilin.webp");
    }
}
