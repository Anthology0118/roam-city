package com.roamcity.ai.data.model;

import java.io.Serializable;

public class SearchHistoryItem implements Serializable {
    public long id;
    public String keyword;
    public int resultCount;
    public String searchedAt;
}
