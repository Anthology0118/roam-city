package com.roamcity.ai.data.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ItineraryPlan implements Serializable {
    public int days_requested;
    public Integer budget;
    public int total_ticket_cost;
    public double greedy_distance_km;
    public double optimized_distance_km;
    public double distance_saved_km;
    public List<DayPlan> days = new ArrayList<>();

    public static class DayPlan implements Serializable {
        public String day;
        public double total_hours;
        public List<PlanStop> stops = new ArrayList<>();
    }

    public static class PlanStop implements Serializable {
        public String spot_id;
        public String name;
        public String city;
        public String category;
        public int price;
        public double duration_hours;
        public double lat;
        public double lng;
        public String scene;
        public double distance_from_prev_km;
    }
}
