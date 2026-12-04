package com.roamcity.ai.algo;

import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic WGS-84 Haversine + Nearest-Neighbor Greedy + 2-opt TSP route planner.
 * Direct Java port of backend/app/algo/route_planner.py for instant offline execution.
 */
public class RoutePlanner2Opt {
    private static final double EARTH_RADIUS_KM = 6371.0;

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static double routeDistance(List<Spot> ordered) {
        double total = 0;
        for (int i = 1; i < ordered.size(); i++) {
            Spot a = ordered.get(i - 1);
            Spot b = ordered.get(i);
            total += haversineKm(a.lat, a.lng, b.lat, b.lng);
        }
        return total;
    }

    private static List<Spot> greedyOrder(List<Spot> spots, String startSpotId) {
        if (spots.size() <= 1) return new ArrayList<>(spots);
        List<Spot> remaining = new ArrayList<>(spots);
        int startIdx = 0;
        if (startSpotId != null && !startSpotId.isEmpty()) {
            for (int i = 0; i < remaining.size(); i++) {
                if (startSpotId.equals(remaining.get(i).id)) {
                    startIdx = i;
                    break;
                }
            }
        } else {
            double bestScore = -1;
            for (int i = 0; i < remaining.size(); i++) {
                if (remaining.get(i).rating > bestScore) {
                    bestScore = remaining.get(i).rating;
                    startIdx = i;
                }
            }
        }
        List<Spot> path = new ArrayList<>();
        path.add(remaining.remove(startIdx));
        while (!remaining.isEmpty()) {
            Spot cur = path.get(path.size() - 1);
            int bestIdx = 0;
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < remaining.size(); i++) {
                double d = haversineKm(cur.lat, cur.lng, remaining.get(i).lat, remaining.get(i).lng);
                if (d < bestDist) {
                    bestDist = d;
                    bestIdx = i;
                }
            }
            path.add(remaining.remove(bestIdx));
        }
        return path;
    }

    private static List<Spot> twoOpt(List<Spot> path) {
        if (path.size() < 4) return new ArrayList<>(path);
        List<Spot> best = new ArrayList<>(path);
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int i = 1; i < best.size() - 2; i++) {
                for (int j = i + 1; j < best.size(); j++) {
                    Spot a = best.get(i - 1), b = best.get(i);
                    Spot c = best.get(j - 1), d = j < best.size() ? best.get(j) : null;
                    double curLen = haversineKm(a.lat, a.lng, b.lat, b.lng)
                            + (d != null ? haversineKm(c.lat, c.lng, d.lat, d.lng) : 0);
                    double newLen = haversineKm(a.lat, a.lng, c.lat, c.lng)
                            + (d != null ? haversineKm(b.lat, b.lng, d.lat, d.lng) : 0);
                    if (newLen + 1e-6 < curLen) {
                        for (int l = i, r = j - 1; l < r; l++, r--) {
                            Spot tmp = best.get(l);
                            best.set(l, best.get(r));
                            best.set(r, tmp);
                        }
                        improved = true;
                    }
                }
            }
        }
        return best;
    }

    public static ItineraryPlan buildItinerary(List<Spot> selected, int days, Integer budget, double maxHoursPerDay, String startSpotId) {
        ItineraryPlan plan = new ItineraryPlan();
        plan.days_requested = Math.max(1, days);
        plan.budget = budget;
        if (selected == null || selected.isEmpty()) return plan;

        // Filter by budget greedily while preserving startSpotId if present
        List<Spot> candidates = new ArrayList<>(selected);
        List<Spot> chosen = new ArrayList<>();
        if (budget != null) {
            int spent = 0;
            Set<String> seen = new HashSet<>();
            if (startSpotId != null) {
                for (Spot s : candidates) {
                    if (s.id.equals(startSpotId) && s.price <= budget) {
                        chosen.add(s);
                        spent += s.price;
                        seen.add(s.id);
                        break;
                    }
                }
            }
            for (Spot s : candidates) {
                if (seen.contains(s.id)) continue;
                if (spent + s.price <= budget) {
                    chosen.add(s);
                    spent += s.price;
                    seen.add(s.id);
                }
            }
        } else {
            chosen.addAll(candidates);
        }

        if (chosen.isEmpty()) return plan;

        List<Spot> greedy = greedyOrder(chosen, startSpotId);
        List<Spot> opt = twoOpt(greedy);
        double greedyKm = routeDistance(greedy);
        double optKm = routeDistance(opt);
        plan.greedy_distance_km = Math.round(greedyKm * 100.0) / 100.0;
        plan.optimized_distance_km = Math.round(optKm * 100.0) / 100.0;
        plan.distance_saved_km = Math.round(Math.max(0, greedyKm - optKm) * 100.0) / 100.0;

        int totalCost = 0;
        for (Spot s : opt) totalCost += s.price;
        plan.total_ticket_cost = totalCost;

        // Partition ordered stops across requested days
        int idx = 0;
        for (int d = 1; d <= plan.days_requested && idx < opt.size(); d++) {
            ItineraryPlan.DayPlan dp = new ItineraryPlan.DayPlan();
            dp.day = "D" + d;
            double hrs = 0;
            int remainingStops = opt.size() - idx;
            int remainingDays = plan.days_requested - d + 1;
            int minForToday = Math.max(1, (int) Math.ceil(remainingStops / (double) remainingDays));

            while (idx < opt.size()) {
                Spot s = opt.get(idx);
                if (!dp.stops.isEmpty() && dp.stops.size() >= minForToday && hrs + s.duration_hours > maxHoursPerDay) {
                    break;
                }
                ItineraryPlan.PlanStop stop = new ItineraryPlan.PlanStop();
                stop.spot_id = s.id;
                stop.name = s.name;
                stop.city = s.city;
                stop.category = s.category;
                stop.price = s.price;
                stop.duration_hours = s.duration_hours;
                stop.lat = s.lat;
                stop.lng = s.lng;
                stop.scene = s.scene_webp != null ? s.scene_webp : s.scene;
                if (idx == 0) {
                    stop.distance_from_prev_km = 0;
                } else {
                    Spot prev = opt.get(idx - 1);
                    stop.distance_from_prev_km = Math.round(haversineKm(prev.lat, prev.lng, s.lat, s.lng) * 10.0) / 10.0;
                }
                dp.stops.add(stop);
                hrs += s.duration_hours;
                idx++;
                if (dp.stops.size() >= minForToday && hrs >= maxHoursPerDay * 0.85 && remainingDays > 1) {
                    break;
                }
            }
            dp.total_hours = Math.round(hrs * 10.0) / 10.0;
            plan.days.add(dp);
        }
        // Append any overflow stops into the last day
        while (idx < opt.size() && !plan.days.isEmpty()) {
            ItineraryPlan.DayPlan last = plan.days.get(plan.days.size() - 1);
            Spot s = opt.get(idx);
            Spot prev = opt.get(idx - 1);
            ItineraryPlan.PlanStop stop = new ItineraryPlan.PlanStop();
            stop.spot_id = s.id;
            stop.name = s.name;
            stop.city = s.city;
            stop.category = s.category;
            stop.price = s.price;
            stop.duration_hours = s.duration_hours;
            stop.lat = s.lat;
            stop.lng = s.lng;
            stop.scene = s.scene_webp != null ? s.scene_webp : s.scene;
            stop.distance_from_prev_km = Math.round(haversineKm(prev.lat, prev.lng, s.lat, s.lng) * 10.0) / 10.0;
            last.stops.add(stop);
            last.total_hours = Math.round((last.total_hours + s.duration_hours) * 10.0) / 10.0;
            idx++;
        }
        return plan;
    }

    public static class SolveStep {
        public List<Spot> order;
        public double totalKm;
        public int swapI;
        public int swapJ;
        public String caption;
    }

    public static class SolveHistory {
        public List<SolveStep> steps = new ArrayList<>();
        public double initialKm;
        public double finalKm;
        public double savedKm;
    }

    /**
     * Generates step-by-step 2-opt uncrossing snapshots starting from a non-optimal loop
     * (by sorting stops by latitude/name first) so the animation visibly untangles crossed legs.
     */
    public static SolveHistory solveWithHistory(List<Spot> input) {
        SolveHistory hist = new SolveHistory();
        if (input == null || input.isEmpty()) return hist;
        List<Spot> cur = new ArrayList<>(input);
        if (cur.size() >= 4) {
            cur.sort((a, b) -> Double.compare(a.lat, b.lat));
        }

        double initKm = routeDistance(cur);
        hist.initialKm = Math.round(initKm * 10.0) / 10.0;

        SolveStep s0 = new SolveStep();
        s0.order = new ArrayList<>(cur);
        s0.totalKm = hist.initialKm;
        s0.swapI = -1;
        s0.swapJ = -1;
        s0.caption = String.format(Locale.CHINA, "初始游览顺序：总行程 %.1f km", hist.initialKm);
        hist.steps.add(s0);

        if (cur.size() >= 4) {
            boolean improved = true;
            int round = 1;
            while (improved && hist.steps.size() < 28) {
                improved = false;
                for (int i = 1; i < cur.size() - 2; i++) {
                    for (int j = i + 2; j <= cur.size(); j++) {
                        Spot a = cur.get(i - 1), b = cur.get(i);
                        Spot c = cur.get(j - 1), d = j < cur.size() ? cur.get(j) : null;
                        double curLen = haversineKm(a.lat, a.lng, b.lat, b.lng)
                                + (d != null ? haversineKm(c.lat, c.lng, d.lat, d.lng) : 0);
                        double newLen = haversineKm(a.lat, a.lng, c.lat, c.lng)
                                + (d != null ? haversineKm(b.lat, b.lng, d.lat, d.lng) : 0);
                        if (newLen + 1e-4 < curLen) {
                            for (int l = i, r = j - 1; l < r; l++, r--) {
                                Spot tmp = cur.get(l);
                                cur.set(l, cur.get(r));
                                cur.set(r, tmp);
                            }
                            double dist = Math.round(routeDistance(cur) * 10.0) / 10.0;
                            SolveStep step = new SolveStep();
                            step.order = new ArrayList<>(cur);
                            step.totalKm = dist;
                            step.swapI = i;
                            step.swapJ = j - 1;
                            step.caption = String.format(Locale.CHINA,
                                    "第 %d 步优化：调整 [%s ↔ %s] 顺序，少走 %.1f km → 当前 %.1f km",
                                    round++, b.getShortName(), c.getShortName(), (curLen - newLen), dist);
                            hist.steps.add(step);
                            improved = true;
                            break;
                        }
                    }
                    if (improved) break;
                }
            }
        }
        hist.finalKm = hist.steps.get(hist.steps.size() - 1).totalKm;
        hist.savedKm = Math.round(Math.max(0, hist.initialKm - hist.finalKm) * 10.0) / 10.0;
        return hist;
    }

    public static String estimateTransit(double km) {
        if (km <= 1) return "市内直达";
        if (km >= 900) return String.format(Locale.CHINA, "✈️ 飞机约 %.1fh", km / 750.0 + 1.1);
        if (km >= 180) return String.format(Locale.CHINA, "🚄 高铁约 %.1fh", km / 240.0 + 0.5);
        return String.format(Locale.CHINA, "🚗 自驾/接驳约 %.1fh", km / 65.0);
    }
}
