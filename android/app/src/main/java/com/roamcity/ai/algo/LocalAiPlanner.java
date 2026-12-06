package com.roamcity.ai.algo;

import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.GuideChunk;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local deterministic ReAct-style planner fallback so AI planning works 100% offline.
 */
public class LocalAiPlanner {
    private static int scoreSpotRelevance(Spot s, String query, List<String> queryTokens) {
        if (query == null || query.trim().isEmpty()) return 0;
        String q = query.toLowerCase(Locale.ROOT);
        int score = 0;

        String shortName = s.getShortName().toLowerCase(Locale.ROOT);
        String fullName = (s.name != null ? s.name : "").toLowerCase(Locale.ROOT);
        String cityClean = (s.city != null ? s.city : "").replace("省", "").replace("市", "").toLowerCase(Locale.ROOT);
        String tagsJoined = s.tags != null ? String.join(" ", s.tags).toLowerCase(Locale.ROOT) : "";
        String desc = (s.description != null ? s.description : "").toLowerCase(Locale.ROOT);

        if (!shortName.isEmpty() && q.contains(shortName)) score += 20;
        if (!fullName.isEmpty() && q.contains(fullName)) score += 16;

        // City / province matching regardless of "湖北武汉" compound prefix
        for (String tok : queryTokens) {
            if (tok.length() < 2) continue;
            if (shortName.contains(tok) || fullName.contains(tok)) score += 10;
            if (!cityClean.isEmpty() && (cityClean.contains(tok) || tok.contains(cityClean))) score += 8;
            if (tagsJoined.contains(tok)) score += 5;
            if (desc.contains(tok)) score += 2;
        }
        return score;
    }

    private static List<String> extractQueryTokens(String query) {
        List<String> tokens = new ArrayList<>();
        if (query == null) return tokens;
        Matcher m = Pattern.compile("[\\u4e00-\\u9fff]{2,}").matcher(query);
        Set<String> seen = new HashSet<>();
        while (m.find()) {
            String seg = m.group();
            if (seen.add(seg)) tokens.add(seg);
            for (int len : new int[]{4, 3, 2}) {
                for (int i = 0; i <= seg.length() - len; i++) {
                    String sub = seg.substring(i, i + len);
                    if (seen.add(sub)) tokens.add(sub);
                }
            }
        }
        return tokens;
    }

    public static List<Spot> findTopRelevantSpots(String query, List<Spot> allSpots, int limit) {
        List<String> tokens = extractQueryTokens(query);
        Map<String, Integer> scores = new HashMap<>();
        List<Spot> scored = new ArrayList<>();
        for (Spot s : allSpots) {
            int sc = scoreSpotRelevance(s, query, tokens);
            if (sc > 0) {
                scores.put(s.id, sc);
                scored.add(s);
            }
        }
        scored.sort((a, b) -> {
            int cmp = Integer.compare(scores.getOrDefault(b.id, 0), scores.getOrDefault(a.id, 0));
            return cmp != 0 ? cmp : Double.compare(b.rating, a.rating);
        });
        return scored.size() > limit ? new ArrayList<>(scored.subList(0, limit)) : scored;
    }

    public static ChatMessage planOffline(String query, List<Spot> allSpots, List<GuideChunk> allGuides) {
        ChatMessage msg = new ChatMessage();
        msg.isUser = false;
        msg.modeTag = "智能行程助手";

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

        List<String> queryTokens = extractQueryTokens(query);
        List<Spot> filtered = new ArrayList<>();
        Map<String, Integer> relevance = new HashMap<>();
        String startSpotId = null;

        for (Spot s : allSpots) {
            if (excludeNorthwest && (s.city.contains("新疆") || s.city.contains("甘肃") || s.city.contains("青海") || s.city.contains("宁夏"))) continue;
            if (excludeTibet && s.city.contains("西藏")) continue;
            if (budget != null && budget == 0 && s.price > 0) continue;

            if (startCity != null && (s.city.contains(startCity) || s.name.contains(startCity)) && startSpotId == null) {
                startSpotId = s.id;
            }
            int rel = scoreSpotRelevance(s, query, queryTokens);
            relevance.put(s.id, rel);
            filtered.add(s);
        }

        filtered.sort((a, b) -> {
            int cmp = Integer.compare(relevance.getOrDefault(b.id, 0), relevance.getOrDefault(a.id, 0));
            if (cmp != 0) return cmp;
            return Double.compare(b.rating, a.rating);
        });

        int targetCount = Math.min(8, Math.max(days + 1, 4));
        List<Spot> matched = new ArrayList<>();
        if (startSpotId != null) {
            for (Spot s : filtered) {
                if (s.id.equals(startSpotId)) {
                    matched.add(s);
                    break;
                }
            }
        }
        // Take directly matched spots first (rel >= 8)
        for (Spot s : filtered) {
            if (matched.size() >= targetCount) break;
            if (matched.contains(s)) continue;
            if (relevance.getOrDefault(s.id, 0) >= 6) {
                matched.add(s);
            }
        }
        // Fill remaining slots honoring category filter & rating
        for (Spot s : filtered) {
            if (matched.size() >= targetCount) break;
            if (matched.contains(s)) continue;
            if (catFilter != null && !catFilter.equals(s.category)) continue;
            matched.add(s);
        }
        for (Spot s : filtered) {
            if (matched.size() >= targetCount) break;
            if (!matched.contains(s)) matched.add(s);
        }

        msg.traces.add("🔍 已按条件筛选精选景点（类型：" + (catFilter == null ? "全部" : catFilter)
                + "，预算：" + (budget == null ? "不限" : "¥" + budget) + "），找到 " + matched.size() + " 处候选");

        double maxHours = (query.contains("不累") || query.contains("带娃") || query.contains("轻松")) ? 6.0 : 8.5;
        ItineraryPlan plan = RoutePlanner2Opt.buildItinerary(matched, days, budget, maxHours, startSpotId);
        msg.plan = plan;
        msg.traces.add(String.format(Locale.CHINA, "🧭 已完成顺路排线：总行程 %.1f km（为您少走 %.1f km 冤枉路）",
                plan.optimized_distance_km, plan.distance_saved_km));

        List<GuideChunk> ragHits = HybridRagEngine.search(allGuides, query, "hybrid", 2);
        msg.traces.add("📚 已匹配 " + ragHits.size() + " 条实用出行避坑贴士");

        StringBuilder sb = new StringBuilder();
        sb.append("### ✨ 为你定制的 ").append(plan.days.size()).append(" 日顺路行程方案\n\n");
        sb.append(String.format(Locale.CHINA, "> 总行程约 **%.1f km**（已为您省路 **%.1f km**） · 门票预计 **¥%d**\n\n",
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
            sb.append("\n### 🛡️ 出行避坑贴士\n");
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
