package com.roamcity.ai.algo;

import com.roamcity.ai.data.model.GuideChunk;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Pure Java Hybrid RAG Engine (BM25 + 384-d Char N-gram Vector Cosine + RRF Fusion).
 * Matches backend/app/rag/retriever.py for identical offline & online ablation results.
 */
public class HybridRagEngine {
    private static final int DIMS = 384;
    private static final Pattern SEG_PATTERN = Pattern.compile("[\\u4e00-\\u9fffa-z0-9]+");

    private static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null) return tokens;
        Matcher m = SEG_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String seg = m.group();
            boolean isAscii = seg.chars().allMatch(c -> c < 128);
            if (isAscii) {
                tokens.add(seg);
            } else {
                for (int i = 0; i < seg.length(); i++) {
                    tokens.add(seg.substring(i, i + 1));
                    if (i + 2 <= seg.length()) tokens.add(seg.substring(i, i + 2));
                }
            }
        }
        return tokens;
    }

    private static float[] computeEmbedding(String text) {
        float[] vec = new float[DIMS];
        if (text == null) return vec;
        Matcher m = SEG_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        CRC32 crc = new CRC32();
        while (m.find()) {
            String seg = m.group();
            boolean isAscii = seg.chars().allMatch(c -> c < 128);
            if (isAscii) {
                List<String> toks = new ArrayList<>();
                toks.add(seg);
                for (int i = 0; i <= seg.length() - 3; i++) toks.add(seg.substring(i, i + 3));
                for (String tok : toks) {
                    crc.reset();
                    crc.update(tok.getBytes(StandardCharsets.UTF_8));
                    long h = crc.getValue();
                    int bucket = (int) (h % DIMS);
                    float sign = ((h >> 16) & 1L) == 0 ? 1.0f : -1.0f;
                    vec[bucket] += sign * 1.4f;
                }
            } else {
                int[] ns = {1, 2, 3};
                float[] ws = {0.35f, 1.2f, 1.6f};
                for (int k = 0; k < ns.length; k++) {
                    int n = ns[k];
                    float w = ws[k];
                    for (int i = 0; i <= seg.length() - n; i++) {
                        String gram = n + ":" + seg.substring(i, i + n);
                        crc.reset();
                        crc.update(gram.getBytes(StandardCharsets.UTF_8));
                        long h = crc.getValue();
                        int bucket = (int) (h % DIMS);
                        float sign = ((h >> 16) & 1L) == 0 ? 1.0f : -1.0f;
                        vec[bucket] += sign * w;
                    }
                }
            }
        }
        double normSq = 0;
        for (float v : vec) normSq += v * v;
        float norm = (float) (normSq > 0 ? Math.sqrt(normSq) : 1.0);
        for (int i = 0; i < DIMS; i++) vec[i] /= norm;
        return vec;
    }

    private static double cosine(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < DIMS; i++) sum += a[i] * b[i];
        return sum;
    }

    public static List<GuideChunk> search(List<GuideChunk> corpus, String query, String mode, int topK) {
        if (corpus == null || corpus.isEmpty() || query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> qTokens = tokenize(query);
        float[] qVec = computeEmbedding(query);
        int n = corpus.size();

        List<List<String>> docsTokens = new ArrayList<>(n);
        Map<String, Integer> df = new HashMap<>();
        double totalLen = 0;

        for (GuideChunk c : corpus) {
            String full = c.guide_title + " " + c.section_title + " " + c.content;
            List<String> dt = tokenize(full);
            docsTokens.add(dt);
            totalLen += dt.size();
            Set<String> uniq = new HashSet<>(dt);
            for (String t : uniq) {
                df.put(t, df.getOrDefault(t, 0) + 1);
            }
        }
        double avgdl = totalLen / Math.max(1, n);
        double k1 = 1.5, b = 0.75;

        List<GuideChunk> scored = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            GuideChunk src = corpus.get(i);
            GuideChunk copy = new GuideChunk();
            copy.id = src.id;
            copy.guide_id = src.guide_id;
            copy.guide_title = src.guide_title;
            copy.category = src.category;
            copy.section_title = src.section_title;
            copy.content = src.content;

            List<String> dt = docsTokens.get(i);
            Map<String, Integer> tf = new HashMap<>();
            for (String t : dt) tf.put(t, tf.getOrDefault(t, 0) + 1);

            double bm25 = 0;
            for (String qt : qTokens) {
                int freq = tf.getOrDefault(qt, 0);
                if (freq == 0) continue;
                int docFreq = df.getOrDefault(qt, 0);
                double idf = Math.log(1.0 + (n - docFreq + 0.5) / (docFreq + 0.5));
                bm25 += idf * (freq * (k1 + 1)) / (freq + k1 * (1 - b + b * dt.size() / Math.max(1.0, avgdl)));
            }
            String full = src.guide_title + " " + src.section_title + " " + src.content;
            double vecSim = cosine(qVec, computeEmbedding(full));

            copy.bm25Score = Math.round(bm25 * 10000.0) / 10000.0;
            copy.vectorScore = Math.round(vecSim * 10000.0) / 10000.0;
            scored.add(copy);
        }

        List<GuideChunk> byBm25 = new ArrayList<>(scored);
        byBm25.sort((x, y) -> Double.compare(y.bm25Score, x.bm25Score));
        List<GuideChunk> byVec = new ArrayList<>(scored);
        byVec.sort((x, y) -> Double.compare(y.vectorScore, x.vectorScore));

        Map<String, Integer> rBm25 = new HashMap<>();
        Map<String, Integer> rVec = new HashMap<>();
        for (int i = 0; i < byBm25.size(); i++) rBm25.put(byBm25.get(i).id, i + 1);
        for (int i = 0; i < byVec.size(); i++) rVec.put(byVec.get(i).id, i + 1);

        int kRrf = 60;
        for (GuideChunk c : scored) {
            c.rrfScore = Math.round((1.0 / (kRrf + rBm25.get(c.id)) + 1.0 / (kRrf + rVec.get(c.id))) * 1000000.0) / 1000000.0;
        }

        if ("bm25".equals(mode)) {
            scored.sort((x, y) -> Double.compare(y.bm25Score, x.bm25Score));
        } else if ("vector".equals(mode)) {
            scored.sort((x, y) -> Double.compare(y.vectorScore, x.vectorScore));
        } else {
            scored.sort((x, y) -> Double.compare(y.rrfScore, x.rrfScore));
        }
        return scored.subList(0, Math.min(topK, scored.size()));
    }
}
