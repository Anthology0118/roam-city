package com.roamcity.ai.utils;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.data.model.Spot;

import java.util.Locale;

/**
 * Offline Android TextToSpeech wrapper for landmark guided audio tours.
 */
public class AudioGuideHelper {
    public interface Listener {
        void onStateChanged(boolean speaking, String statusMsg);
    }

    private TextToSpeech tts;
    private boolean ready = false;
    private boolean speaking = false;
    private String pendingText;
    private float pendingRate = 1.0f;
    private final Listener listener;

    public AudioGuideHelper(Context ctx, Listener listener) {
        this.listener = listener;
        tts = new TextToSpeech(ctx.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(Locale.CHINA);
                ready = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {
                        speaking = true;
                        if (listener != null) listener.onStateChanged(true, "正在离线语音讲解中...");
                    }
                    @Override public void onDone(String utteranceId) {
                        speaking = false;
                        if (listener != null) listener.onStateChanged(false, "讲解已完成，可点击重听");
                    }
                    @Override public void onError(String utteranceId) {
                        speaking = false;
                        if (listener != null) listener.onStateChanged(false, "语音引擎播报结束");
                    }
                });
                if (pendingText != null) {
                    String t = pendingText;
                    pendingText = null;
                    speak(t, pendingRate);
                }
            }
        });
    }

    public boolean isSpeaking() {
        return speaking;
    }

    public void speak(String text, float rate) {
        if (tts == null) return;
        if (!ready) {
            pendingText = text;
            pendingRate = rate;
            if (listener != null) listener.onStateChanged(false, "正在唤醒离线语音合成...");
            return;
        }
        tts.setSpeechRate(rate);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "roam_spot_guide");
        speaking = true;
        if (listener != null) listener.onStateChanged(true, "正在离线语音讲解中 (" + rate + "x)...");
    }

    public void stop() {
        speaking = false;
        if (tts != null) tts.stop();
        if (listener != null) listener.onStateChanged(false, "语音导览已暂停");
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }

    public static String buildSpotScript(Spot s) {
        if (s == null) return "";
        int elev = GearRecommender.estimateElevation(s.lat, s.lng, s.name);
        String priceInfo = s.price == 0 ? "目前对游客免费预约开放。" : ("官方参考票价为 " + s.price + " 元。");
        String elevTip = elev >= 2400 ? "当地海拔约 " + elev + " 米，属于高原景区，请注意防风保暖并避免剧烈奔跑。"
                : "建议预留约 " + s.duration_hours + " 小时慢慢游览。";
        return "欢迎来到" + s.city + "的" + s.name + "，这是一处评分高达 " + s.rating + " 分的" + s.category + "地标。"
                + (s.description != null ? s.description : "") + " " + priceInfo + " " + elevTip;
    }
}
