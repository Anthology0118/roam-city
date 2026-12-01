package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ChatMessage implements Serializable {
    public boolean isUser;
    public String text;
    public List<String> traces = new ArrayList<>();
    public ItineraryPlan plan;
    public String modeTag;
}
