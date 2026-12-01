package com.roamcity.ai.algo;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ExpenseItem;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TravelNote;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Computes a 6-axis travel persona profile from user interactions:
 * [0] 自然山川, [1] 历史文博, [2] 美食探店, [3] 高原探险, [4] 摄影美学, [5] 性价比控
 */
public class TravelPersonaEngine {
    public static final String[] LABELS = {
            "自然山川", "历史文博", "美食探店", "高原探险", "摄影美学", "性价比控"
    };

    public static class PersonaResult {
        public float[] scores = new float[6]; // 0..100
        public String title;
        public String subtitle;
        public String badge;
    }

    public static PersonaResult analyze(RoamRepository repo) {
        PersonaResult res = new PersonaResult();
        double[] raw = {48, 46, 42, 35, 50, 45};

        Map<String, Spot> byId = new HashMap<>();
        for (Spot s : repo.getAllSpots()) byId.put(s.id, s);

        Set<String> favs = repo.getFavoriteIdsLive().getValue();
        Set<String> marks = repo.getFootprintSpotIds();

        applySpots(byId, favs, raw, 7.5);
        applySpots(byId, marks, raw, 9.0);

        for (TravelNote n : repo.getAllNotes()) {
            if (n.isLiked) {
                raw[4] += 5.0;
                if ("美食探店".equals(n.category)) raw[2] += 12.0;
                if ("摄影打卡".equals(n.category)) raw[4] += 10.0;
                if ("避坑指南".equals(n.category)) raw[5] += 10.0;
                if ("深度攻略".equals(n.category)) raw[1] += 8.0;
            }
        }

        double totalExp = 0;
        double foodExp = 0;
        for (ExpenseItem e : repo.getExpenses()) {
            totalExp += e.amount;
            if ("餐饮".equals(e.category)) foodExp += e.amount;
        }
        if (foodExp > 150) raw[2] += 14.0;
        if (totalExp > 0 && totalExp < 1800) raw[5] += 12.0;
        if (!repo.getShopOrders().isEmpty()) {
            raw[1] += 6.0;
            raw[2] += 6.0;
        }

        int topIdx = 0;
        for (int i = 0; i < 6; i++) {
            res.scores[i] = (float) Math.max(25.0, Math.min(98.0, raw[i]));
            if (res.scores[i] > res.scores[topIdx]) topIdx = i;
        }

        switch (topIdx) {
            case 0:
                res.title = "青绿山水行吟客";
                res.badge = "山川湖海派";
                res.subtitle = "偏爱高山峡谷与四季自然奇观，已为你优先推荐高海拔摄影地标";
                break;
            case 1:
                res.title = "文明中轴考据家";
                res.badge = "文博寻迹派";
                res.subtitle = "钟情古建石窟与博物典藏，偏好深度历史讲解与馆藏文创";
                break;
            case 2:
                res.title = "烟火风物赏味家";
                res.badge = "城市烟火派";
                res.subtitle = "以在地美食丈量城市温度，热衷地道市集探店与地方特产";
                break;
            case 3:
                res.title = "极地雪线探险家";
                res.badge = "硬核户外派";
                res.subtitle = "向往 3000m+ 云端秘境与跨省长线自驾，注重专业防寒装备";
                break;
            case 4:
                res.title = "光影机位捕手";
                res.badge = "视觉美学派";
                res.subtitle = "对日出晨雾、古镇夜色敏感，善于发掘小众黄金构图视角";
                break;
            default:
                res.title = "精算漫游策略师";
                res.badge = "极简智行派";
                res.subtitle = "擅长以 2-opt 最优路径与免费 5A 地标组合高性价比深度游";
                break;
        }
        return res;
    }

    private static void applySpots(Map<String, Spot> byId, Set<String> ids, double[] raw, double weight) {
        if (ids == null) return;
        for (String id : ids) {
            Spot s = byId.get(id);
            if (s == null) continue;
            if (s.category != null) {
                if (s.category.contains("自然")) raw[0] += weight;
                else if (s.category.contains("历史") || s.category.contains("古")) raw[1] += weight;
                else if (s.category.contains("海") || s.category.contains("园")) raw[4] += weight * 0.8;
            }
            if (GearRecommender.estimateElevation(s.lat, s.lng, s.name) >= 2400) {
                raw[3] += weight * 1.1;
            }
            if (s.price == 0) raw[5] += weight * 0.9;
            if (s.rating >= 4.8) raw[4] += weight * 0.4;
        }
    }

    public static double scoreSpot(Spot s, PersonaResult p) {
        if (s == null || p == null) return 0;
        double score = s.rating * 15.0;
        if (s.category != null) {
            if (s.category.contains("自然")) score += p.scores[0] * 0.6;
            if (s.category.contains("历史") || s.category.contains("古")) score += p.scores[1] * 0.6;
            if (s.category.contains("海") || s.category.contains("都市")) score += p.scores[4] * 0.5;
        }
        if (GearRecommender.estimateElevation(s.lat, s.lng, s.name) >= 2400) {
            score += p.scores[3] * 0.55;
        }
        if (s.price == 0) {
            score += p.scores[5] * 0.5;
        }
        return score;
    }
}
