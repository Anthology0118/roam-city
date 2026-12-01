package com.roamcity.ai.data.model;

import java.io.Serializable;

public class TripRecord implements Serializable {
    public String id;
    public String title;
    public String createdAt;
    public ItineraryPlan plan;
}
