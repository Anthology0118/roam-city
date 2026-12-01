package com.roamcity.ai.algo;

import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.GuideChunk;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local deterministic ReAct-style planner fallback so AI planning works 100% offline.
 */
public class LocalAiPlanner {
    public static ChatMessage planOffline(String query, List<Spot> allSpots, List<GuideChunk> allGuides) {
        ChatMessage msg = new ChatMessage();
        msg.isUser = false;
        msg.modeTag = "本地确定性引擎 (2-opt + Hybrid RAG)";

        int days = 3;
        Matcher dm = Pattern.compile("(\\d+)\\s*[天日]").matcher(query);
        if (dm.find()) {
            days = Math.max(1, Math.min(7, Integer.parseInt(dm.group(1))));
        }

        Integer budget = null;
        if (query.contains("免费") || query.contains("0元")) {
            budget = 0;
        } else {
            Matcher bm = Pattern.compile("(?:预算|控制在|不超过|最多)\\s*(\\d+)").matcher(query);
            if (bm.find()) budget = Integer.parseInt(bm.group(1));
        }

        String catFilter = null;
        if (query.contains("山水") || query.contains("自然") || query.contains("雪山")) catFilter = "自然山水";
        else if (query.contains("人文") || query.contains("历史") || query.contains("故宫") || query.contains("博物馆")) catFilter = "人文历史";
        else if (query.contains("古城") || query.contains("古镇") || query.contains("水乡")) catFilter = "古城古镇";
        else if (query.contains("海") || query.contains("岛") || query.contains("三亚")) catFilter = "海岛海滨";

        boolean excludeNorthwest = query.contains("不去西北") || query.contains("不要去西北");
        boolean excludeTibet = query.contains("不去西藏") || query.contains("不要去西藏");
        String startCity = null;
        Matcher sm = Pattern.compile("从([\\u4e00-\\u9fa5]{2,4})出发").matcher(query);
        if (sm.find()) startCity = sm.group(1);

        List<Spot> matched = new ArrayList<>();
        String startSpotId = null;

        // First collect spots matching direct city/name mentions
        for (Spot s : allSpots) {
            if (excludeNorthwest && (s.city.contains("新疆") || s.city.contains("甘肃") || s.city.contains("青海") || s.city.contains("宁夏"))) continue;
            if (excludeTibet && s.city.contains("西藏")) continue;
            if (budget != null && budget == 0 && s.price > 0) continue;

            if (startCity != null && (s.city.contains(startCity) || s.name.contains(startCity)) && startSpotId == null) {
                startSpotId = s.id;
                matched.add(s);
                continue;
            }
            if (query.contains(s.getShortName()) || query.contains(s.city.replace("省", "").replace("市", ""))) {
                matched.add(s);
            }
        }

        // Fill remaining capacity by category & rating
        int targetCount = Math.min(8, Math.max(days + 1, 4));
        List<Spot> pool = new ArrayList<>(allSpots);
        pool.sort((a, b) -> Double.compare(b.rating, a.rating));
        for (Spot s : pool) {
            if (matched.size() >= targetCount) break;
            if (matched.contains(s)) continue;
            if (excludeNorthwest && (s.city.contains("新疆") || s.city.contains("甘肃") || s.city.contains("青海") || s.city.contains("宁夏"))) continue;
            if (excludeTibet && s.city.contains("西藏")) continue;
            if (budget != null && budget == 0 && s.price > 0) continue;
            if (catFilter != null && !catFilter.equals(s.category)) continue;
            matched.add(s);
        }

        msg.traces.add("🔧 [Tool Call] search_spots(cat=" + (catFilter == null ? "全部" : catFilter)
                + ", budget=" + (budget == null ? "不限" : budget) + ") → 命中 " + matched.size() + " 处候选景点");

        double maxHours = (query.contains("不累") || query.contains("带娃") || query.contains("轻松")) ? 6.0 : 8.5;
        ItineraryPlan plan = RoutePlanner2Opt.buildItinerary(matched, days, budget, maxHours, startSpotId);
        msg.plan = plan;
        msg.traces.add(String.format(Locale.CHINA, "🧮 [Tool Output] optimize_route_2opt → 总跨度 %.1f km（比贪心减少绕行 %.1f km）",
                plan.optimized_distance_km, plan.distance_saved_km));

        List<GuideChunk> ragHits = HybridRagEngine.search(allGuides, query, "hybrid", 2);
        msg.traces.add("📚 [Tool Output] hybrid_search_guides → 命中 " + ragHits.size() + " 条避坑攻略切片");

        StringBuilder sb = new StringBuilder();
        sb.append("### ✨ 为你定制的 ").append(plan.days.size()).append(" 日确定性行程方案\n\n");
        sb.append(String.format(Locale.CHINA, "> 总路线跨度 **%.1f km**（2-opt 省路 **%.1f km**） · 门票合计 **¥%d**\n\n",
                plan.optimized_distance_km, plan.distance_saved_km, plan.total_ticket_cost));

        sb.append("| 日程 | 景点 | 门票 | 建议时长 | 跨段交通 |\n");
        sb.append("| --- | --- | --- | --- | --- |\n");
        for (ItineraryPlan.DayPlan dp : plan.days) {
            for (ItineraryPlan.PlanStop st : dp.stops) {
                sb.append("| ").append(dp.day).append(" | **").append(st.name).append("** | ")
                        .append(st.price == 0 ? "免费" : "¥" + st.price).append(" | ")
                        .append(st.duration_hours).append("h | ")
                        .append(st.distance_from_prev_km > 0 ? String.format(Locale.CHINA, "%.0fkm (%s)", st.distance_from_prev_km, RoutePlanner2Opt.estimateTransit(st.distance_from_prev_km)) : "起点")
                        .append(" |\n");
            }
        }

        if (!ragHits.isEmpty()) {
            sb.append("\n### 🛡️ 攻略库避坑贴士\n");
            for (int i = 0; i < ragHits.size(); i++) {
                GuideChunk g = ragHits.get(i);
                sb.append("- **[").append(i + 1).append("] ").append(g.guide_title).append(" · ").append(g.section_title)
                        .append("**：").append(g.content).append("\n");
            }
        }
        msg.text = sb.toString();
        return msg;
    }
}
