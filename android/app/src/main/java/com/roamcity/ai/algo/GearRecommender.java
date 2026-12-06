package com.roamcity.ai.algo;

import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.Spot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Matches a planned itinerary (elevation, climate, historic/nature focus, spot IDs)
 * against the cultural & outdoor product catalog for one-tap bundle checkout.
 */
public class GearRecommender {
    public static class GearBundle {
        public String headline;
        public String reason;
        public int maxElevationMeters;
        public List<Product> products = new ArrayList<>();
    }

    public static int estimateElevation(double lat, double lng, String name) {
        if (lng < 94 && lat < 33) return 3650;
        if (lng < 103 && lat < 36) return 2850;
        if (lng < 105 && lat >= 36) return 1550;
        if (name != null && (name.contains("山") || name.contains("谷") || name.contains("峰"))) return 1350;
        return 220;
    }

    public static GearBundle recommendForPlan(ItineraryPlan plan, List<Product> allProducts) {
        GearBundle bundle = new GearBundle();
        if (allProducts == null || allProducts.isEmpty()) return bundle;

        int maxElev = 220;
        boolean hasHistory = false;
        boolean hasNature = false;
        Set<String> stopIds = new HashSet<>();
        Set<String> stopCities = new HashSet<>();

        if (plan != null && plan.days != null) {
            for (ItineraryPlan.DayPlan dp : plan.days) {
                if (dp.stops == null) continue;
                for (ItineraryPlan.PlanStop st : dp.stops) {
                    stopIds.add(st.spot_id);
                    if (st.city != null) stopCities.add(st.city);
                    int el = estimateElevation(st.lat, st.lng, st.name);
                    if (el > maxElev) maxElev = el;
                    if (st.category != null) {
                        if (st.category.contains("历史") || st.category.contains("博物") || st.category.contains("古")) {
                            hasHistory = true;
                        } else {
                            hasNature = true;
                        }
                    }
                }
            }
        }
        bundle.maxElevationMeters = maxElev;

        List<Product> picked = new ArrayList<>();
        Set<String> pickedIds = new HashSet<>();

        // 1. Direct spot-linked cultural creations or souvenirs
        for (Product p : allProducts) {
            if (p.spotId != null && stopIds.contains(p.spotId) && pickedIds.add(p.id)) {
                picked.add(p);
                if (picked.size() >= 2) break;
            }
        }

        // 2. High-altitude / mountain outdoor gear when elevation >= 1300m
        if (maxElev >= 1300 || hasNature) {
            for (Product p : allProducts) {
                if (picked.size() >= 4) break;
                boolean isGear = "户外装备".equals(p.category)
                        || (p.title != null && (p.title.contains("冲锋衣") || p.title.contains("登山")
                        || p.title.contains("保温") || p.title.contains("防晒") || p.title.contains("便携")));
                if (isGear && pickedIds.add(p.id)) {
                    picked.add(p);
                }
            }
        }

        // 3. Regional specialty / museum souvenirs
        for (Product p : allProducts) {
            if (picked.size() >= 5) break;
            boolean matchOrigin = false;
            if (p.origin != null) {
                for (String c : stopCities) {
                    if (cityMatchesOrigin(c, p.origin)) {
                        matchOrigin = true;
                        break;
                    }
                }
            }
            if ((matchOrigin || (hasHistory && ("博物馆文创".equals(p.category) || "非遗手作".equals(p.category)))) && pickedIds.add(p.id)) {
                picked.add(p);
            }
        }

        // 4. Fill up to 4 items so the bundle is never sparse
        for (Product p : allProducts) {
            if (picked.size() >= 4) break;
            if (pickedIds.add(p.id)) picked.add(p);
        }

        bundle.products = picked;
        if (maxElev >= 2600) {
            bundle.headline = "高原秘境防寒与补给专属包（最高海拔约 " + maxElev + "m）";
            bundle.reason = "系统识别行程经过高海拔低温区，已自动匹配防风保暖装备 + 当地风物手信";
        } else if (hasHistory) {
            bundle.headline = "文博漫游轻行囊 + 馆藏联名文创包";
            bundle.reason = "结合古迹漫步时长与目的地文创 IP，已精选防晒便携用品与限定文创周边";
        } else {
            bundle.headline = "智能行程一站式出行装备清单";
            bundle.reason = "已依据路线海拔、跨度及途经城市匹配高性价比出行装备与伴手礼";
        }
        return bundle;
    }

    public static Product findBestProductForSpot(Spot spot, List<Product> allProducts) {
        if (spot == null || allProducts == null || allProducts.isEmpty()) return null;
        for (Product p : allProducts) {
            if (spot.id.equals(p.spotId)) return p;
        }
        for (Product p : allProducts) {
            if (p.origin != null && spot.city != null && cityMatchesOrigin(spot.city, p.origin)) {
                return p;
            }
        }
        return allProducts.get(0);
    }

    private static boolean cityMatchesOrigin(String city, String origin) {
        if (city == null || origin == null || city.isEmpty() || origin.isEmpty()) return false;
        if (origin.contains(city) || city.contains(origin)) return true;
        String tail = city.length() >= 4 ? city.substring(city.length() - 2) : city;
        return tail.length() >= 2 && origin.contains(tail);
    }
}
