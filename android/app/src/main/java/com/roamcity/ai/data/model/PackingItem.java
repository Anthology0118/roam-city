package com.roamcity.ai.data.model;

import java.io.Serializable;

public class PackingItem implements Serializable {
    public long id;
    public String name;
    public String category;
    public boolean checked;
    public String relatedProductId; // Optional link to Mall Product
}
