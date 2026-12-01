package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

public class GuideChunk implements Serializable {
    public String id;
    public String guide_id;
    public String guide_title;
    public String category;
    public String section_title;
    public String content;
    public Map<String, Object> metadata;

    // Runtime search scores
    public double bm25Score;
    public double vectorScore;
    public double rrfScore;
}
